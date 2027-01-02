package io.github.ythibos.edi.adapter.speech;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Writer;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.AsynchronousCloseException;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.ApplicationEventPublisher;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.home.PersonalConfiguration;
import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.adapter.process.ProcessTable;
import io.github.ythibos.edi.application.speech.FollowASpeechToItsEnd;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.speech.SpokenReply;
import io.github.ythibos.edi.testing.CapturedLogs;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.StandInScripts;
import io.github.ythibos.edi.testing.TestProcesses;

@Tag("adapter")
class LocalSpeechProgramTest {

    private static final Instant MORNING = Instant.parse("2026-12-28T09:00:00Z");
    private static final String LISTENS_UNTIL_THE_CORE_LETS_GO = """
            #!/bin/sh
            printf '%s\\n' "$*" >> "$2/started-with"
            nice > "$2/started-at-niceness"
            while read -r _; do :; done
            """;
    private static final String SPEAKING = "{\"state\":\"speaking\",\"words\":\"\",\"spoken\":0}";
    private static final String STATE_ASKED = "{\"command\":\"state\"}";
    private static final String LAMP_LIT = "The lamp is lit.";
    private static final String SETTLED_DELIVERY = "\"delivery\":{\"voice\":\"bf_emma\",\"speed\":0.9,\"melody\":1.7,\"pitch\":-2.0,\"effect\":1.5,"
            + "\"character\":\"room\"}";
    private static final String CRASHES = """
            #!/bin/sh
            printf '%s\\n' "$*" >> "$2/started-with"
            exit 3
            """;

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();

    @TempDir
    private Path root;

    private final ManualClock clock = new ManualClock(MORNING);
    private final ExternalPrograms programs = new ExternalPrograms();
    private final ProcessTable processTable = new ProcessTable();
    private final List<Object> published = new ArrayList<>();
    private EdiHome home;
    private SpeechConnection connection;
    private LocalSpeechProgram speech;

    @BeforeEach
    void createTheHome() throws IOException {
        home = new EdiHome(root);
        Files.createDirectories(root.resolve("config"));
        Files.createDirectories(root.resolve("state"));
        connection = new SpeechConnection(home);
    }

    @AfterEach
    void stopTheCore() {
        if (speech != null) {
            speech.coreStopping();
        }
        connection.close();
        processTable.close();
    }

    @Test
    void startsNothingWhileSpeechIsOff() throws IOException {
        speech = speechRunning(LISTENS_UNTIL_THE_CORE_LETS_GO);

        speech.keepToTheSwitch();

        assertThat(speech.state()).isEqualTo(SpeechState.off(MORNING));
        assertThat(aStandInRunning()).isEmpty();
    }

    @Test
    void startsTheProgramWithTheMachinesSettingsAtItsPriorityOnceSpeechIsOn() throws IOException, InterruptedException {
        Files.writeString(root.resolve("config/machine.yaml"), "speech:\n  device: cpu\n  threads: 2\n  priority: 7\n  staleAfter: PT20S\n  player: windows\n");
        speech = speechRunning(LISTENS_UNTIL_THE_CORE_LETS_GO);
        switchSpeech(true);

        speech.keepToTheSwitch();

        assertThat(speech.state().condition()).isEqualTo(SpeechCondition.STARTING);
        assertThat(standInRecord("started-with")).isEqualTo("--home " + root + " --device cpu --threads 2 --stale-after PT20S --player windows\n");
        assertThat(standInRecord("started-at-niceness").strip()).isEqualTo(Integer.toString(Math.min(19, ownNiceness() + 7)));
    }

    @Test
    void speaksStopsAndReportsThroughTheProgramsSocket() throws IOException, InterruptedException {
        speech = speechRunning(LISTENS_UNTIL_THE_CORE_LETS_GO);
        switchSpeech(true);
        speech.keepToTheSwitch();
        try (StandInSocket program = StandInSocket.answering(home.speechSocket(), SPEAKING)) {
            speech.speak(new SpokenReply("The build is green. Two workers wait."), Delivery.SETTLED);
            speech.stop();
            SpeechState state = speech.state();

            assertThat(program.requests()).containsExactly("{\"command\":\"speak\",\"text\":\"The build is green. Two workers wait.\"," + SETTLED_DELIVERY + "}",
                    "{\"command\":\"stop\"}", "{\"command\":\"state\"}");
            assertThat(state).isEqualTo(new SpeechState(SpeechCondition.SPEAKING, MORNING, ""));
        }
    }

    @Test
    void isReadingWhileTheProgramSpeaksAndNotOnceItIsIdle() throws IOException, InterruptedException {
        speech = speechRunning(LISTENS_UNTIL_THE_CORE_LETS_GO);
        switchSpeech(true);
        speech.keepToTheSwitch();
        try (StandInSocket _ = StandInSocket.answering(home.speechSocket(), SPEAKING)) {
            assertThat(speech.isReading()).isTrue();
        }
        try (StandInSocket _ = StandInSocket.answering(home.speechSocket(), "{\"state\":\"idle\",\"words\":\"\",\"spoken\":1}")) {
            assertThat(speech.isReading()).isFalse();
        }
    }

    @Test
    void isReadingWhileATextWaitsForTheProgramToLoadAndNotOnceItWaitedTooLong() throws IOException {
        Files.writeString(root.resolve("config/machine.yaml"), "speech:\n  staleAfter: PT20S\n");
        speakWhileTheProgramLoads();
        boolean whileItWaits = speech.isReading();

        clock.advance(Duration.ofSeconds(21));

        assertThat(whileItWaits).isTrue();
        assertThat(speech.isReading()).isFalse();
    }

    @Test
    void reportsATextDroppedForComingTooLateInTheProgramsWords() throws IOException, InterruptedException {
        speech = speechRunning(LISTENS_UNTIL_THE_CORE_LETS_GO);
        switchSpeech(true);
        speech.keepToTheSwitch();
        try (StandInSocket _ = StandInSocket.answering(home.speechSocket(),
                "{\"state\":\"dropped\",\"words\":\"the first audio was not ready within 10 s, so the text was dropped\",\"spoken\":0}")) {
            assertThat(speech.state()).isEqualTo(new SpeechState(SpeechCondition.DROPPED, MORNING,
                    "the first audio was not ready within 10 s, so the text was dropped"));
        }
    }

    @Test
    void endsTheProgramWhenSpeechIsSwitchedOffOrTheCoreStops() throws IOException, InterruptedException {
        speech = speechRunning(LISTENS_UNTIL_THE_CORE_LETS_GO);
        switchSpeech(true);
        speech.keepToTheSwitch();
        ProcessHandle standIn = theStandIn().orElseThrow();

        switchSpeech(false);
        speech.keepToTheSwitch();

        assertThat(TestProcesses.awaitExit(standIn)).isTrue();
        assertThat(speech.state().condition()).isEqualTo(SpeechCondition.OFF);

        switchSpeech(true);
        speech.keepToTheSwitch();
        ProcessHandle restarted = theStandIn().orElseThrow();
        speech.coreStopping();

        assertThat(TestProcesses.awaitExit(restarted)).isTrue();
    }

    @Test
    void restartsACrashedProgramAtMostOnceAMinuteAndStaysOffAfterThreeFailuresInARow() throws IOException, InterruptedException {
        speech = speechRunning(CRASHES);
        switchSpeech(true);

        crashOnce();
        assertThat(speech.state()).isEqualTo(new SpeechState(SpeechCondition.ERROR, MORNING,
                "the speech program ended unasked with exit code 3, so it is started again within a minute"));
        clock.advance(Duration.ofSeconds(59));
        speech.keepToTheSwitch();
        assertThat(startsSoFar()).isEqualTo(1);

        clock.advance(Duration.ofSeconds(1));
        crashOnce();
        clock.advance(Duration.ofMinutes(1));
        crashOnce();
        assertThat(speech.state().words())
                .isEqualTo("the speech program ended unasked with exit code 3, the third failure in a row, so speech stays off until it is switched on again");
        clock.advance(Duration.ofHours(1));
        speech.keepToTheSwitch();
        assertThat(startsSoFar()).isEqualTo(3);

        switchSpeech(false);
        speech.keepToTheSwitch();
        switchSpeech(true);
        crashOnce();
        assertThat(startsSoFar()).isEqualTo(4);
    }

    @Test
    void startsTheProgramAgainWhenSpeechIsSwitchedOnOnceMoreAfterItGaveUp() throws IOException, InterruptedException {
        speech = speechRunning(CRASHES);
        switchSpeech(true);
        crashOnce();
        clock.advance(Duration.ofMinutes(1));
        crashOnce();
        clock.advance(Duration.ofMinutes(1));
        crashOnce();
        StandInScripts.installed(root.resolve("bin/edi-speech"), LISTENS_UNTIL_THE_CORE_LETS_GO);
        clock.advance(Duration.ofHours(1));
        speech.keepToTheSwitch();
        SpeechCondition afterTheRound = speech.state().condition();

        speech.switched();

        assertThat(afterTheRound).isEqualTo(SpeechCondition.ERROR);
        assertThat(speech.state().condition()).isEqualTo(SpeechCondition.STARTING);
        ProcessHandle restarted = theStandIn().orElseThrow();
        speech.coreStopping();
        assertThat(TestProcesses.awaitExit(restarted)).isTrue();
    }

    @Test
    void handsATextSentWhileTheProgramLoadsOverAtItsFirstAnswer() throws IOException {
        speakWhileTheProgramLoads();

        assertThat(requestsOfTheFirstAnswer()).containsExactly(STATE_ASKED, "{\"command\":\"speak\",\"text\":\"The lamp is lit.\"," + SETTLED_DELIVERY + "}");
    }

    @Test
    void dropsATextThatWaitedLongerThanTheMachineAllowsForTheProgramsFirstAnswer() throws IOException {
        Files.writeString(root.resolve("config/machine.yaml"), "speech:\n  staleAfter: PT20S\n");
        speakWhileTheProgramLoads();

        clock.advance(Duration.ofSeconds(21));

        assertThat(requestsOfTheFirstAnswer()).containsExactly(STATE_ASKED);
    }

    @Test
    void dropsATextSentWhileTheProgramLoadsWhenTheCaptainTypesAMessage() throws IOException {
        speakWhileTheProgramLoads();

        speech.stop();

        assertThat(requestsOfTheFirstAnswer()).containsExactly(STATE_ASKED);
    }

    @Test
    void dropsATextSentWhileTheProgramLoadsWhenSpeechIsSwitchedOff() throws IOException {
        speakWhileTheProgramLoads();

        switchSpeech(false);
        speech.switched();
        switchSpeech(true);
        speech.switched();

        assertThat(requestsOfTheFirstAnswer()).containsExactly(STATE_ASKED);
    }

    @Test
    void startsTheFailureCountAgainWhenARoundSeesATextSpokenToItsEnd() throws IOException, InterruptedException {
        speech = speechRunning(CRASHES);
        switchSpeech(true);
        crashOnce();
        clock.advance(Duration.ofMinutes(1));
        crashOnce();
        StandInScripts.installed(root.resolve("bin/edi-speech"), LISTENS_UNTIL_THE_CORE_LETS_GO);
        clock.advance(Duration.ofMinutes(1));
        speech.keepToTheSwitch();
        ProcessHandle standIn = theStandIn().orElseThrow();
        try (StandInSocket _ = StandInSocket.answering(home.speechSocket(), SPEAKING)) {
            speech.keepToTheSwitch();
        }
        try (StandInSocket _ = StandInSocket.answering(home.speechSocket(), "{\"state\":\"idle\",\"words\":\"\",\"spoken\":1}")) {
            speech.keepToTheSwitch();
        }

        standIn.destroyForcibly();
        TestProcesses.awaitExit(standIn);
        speech.keepToTheSwitch();

        assertThat(speech.state().words()).startsWith("the speech program ended unasked").endsWith(", so it is started again within a minute");
    }

    @Test
    void givesUpOnAProgramThatDoesNotAnswerWithinTwoMinutesOfItsStart() throws IOException, InterruptedException {
        speech = speechRunning(LISTENS_UNTIL_THE_CORE_LETS_GO);
        switchSpeech(true);
        speech.keepToTheSwitch();
        ProcessHandle standIn = theStandIn().orElseThrow();

        clock.advance(Duration.ofMinutes(2));
        speech.keepToTheSwitch();

        assertThat(TestProcesses.awaitExit(standIn)).isTrue();
        assertThat(speech.state().words()).isEqualTo("the speech program did not answer within 2 minutes of its start, so it is started again within a minute");
    }

    @Test
    void saysSoWhenTheProgramIsNotInstalledAndNeverFailsItsCaller() throws IOException {
        speech = new LocalSpeechProgram(new PersonalConfiguration(home), new MachineProfile(home), programs, processTable, connection, clock, home,
                published::add, root.resolve("bin/edi-speech").toString());
        switchSpeech(true);

        speech.keepToTheSwitch();

        assertThat(speech.state().words()).isEqualTo("the speech program is not installed at " + root.resolve("bin/edi-speech")
                + ", so it is started again within a minute");
        assertThatNoException().isThrownBy(() -> speech.speak(new SpokenReply("Nobody hears this."), Delivery.SETTLED));
        assertThatNoException().isThrownBy(speech::stop);
    }

    @Test
    void recordsAFailureOnceWithItsCauseAndAnnouncesEachChangeOfState() throws IOException {
        speech = new LocalSpeechProgram(new PersonalConfiguration(home), new MachineProfile(home), programs, processTable, connection, clock, home,
                published::add, root.resolve("bin/edi-speech").toString());
        switchSpeech(true);

        try (CapturedLogs logs = CapturedLogs.ofTheLoggersUnder(LocalSpeechProgram.class.getName())) {
            speech.keepToTheSwitch();
            speech.keepToTheSwitch();
            speech.state();

            assertThat(logs.lines()).filteredOn(line -> line.contains(root.toString())).singleElement().asString()
                    .contains("Speech failed: the speech program is not installed at", "the speech program's log is " + home.speechLog());
        }
        assertThat(published).containsExactly(new SpeechChanged(SpeechCondition.ERROR));
    }

    @ParameterizedTest
    @CsvSource({ "idle, IDLE", "dropped, DROPPED", "failed, ERROR" })
    void followsASpeechToItsEndWithoutWaitingForTheNextRound(String answered, SpeechCondition ended) throws IOException, InterruptedException {
        BlockingQueue<SpeechCondition> changes = new LinkedBlockingQueue<>();
        speech = speechRunning(LISTENS_UNTIL_THE_CORE_LETS_GO, changed -> changes.add(((SpeechChanged) changed).condition()));
        switchSpeech(true);
        speech.keepToTheSwitch();
        try (StandInSocket program = StandInSocket.answering(home.speechSocket(), SPEAKING);
             FollowASpeechToItsEnd follower = new FollowASpeechToItsEnd(speech)) {
            speech.speak(new SpokenReply(LAMP_LIT), Delivery.SETTLED);
            follower.speechChanged(new SpeechChanged(SpeechCondition.SPEAKING));

            program.answersFromNowOn("{\"state\":\"" + answered + "\",\"words\":\"\",\"spoken\":0}");

            assertThat(List.of(changes.take(), changes.take())).containsExactly(SpeechCondition.STARTING, SpeechCondition.SPEAKING);
            assertThat(changes.poll(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)).isEqualTo(ended);
        }
    }

    @Test
    void tellsOfAChangeOnceTheNewStateHolds() throws IOException {
        List<SpeechCondition> heldWhenTold = new ArrayList<>();
        speech = speechRunning(LISTENS_UNTIL_THE_CORE_LETS_GO, _ -> heldWhenTold.add(speech.lastKnownState().condition()));
        switchSpeech(true);

        speech.keepToTheSwitch();

        assertThat(heldWhenTold).containsExactly(SpeechCondition.STARTING);
    }

    private LocalSpeechProgram speechRunning(String standIn) throws IOException {
        return speechRunning(standIn, published::add);
    }

    private LocalSpeechProgram speechRunning(String standIn, ApplicationEventPublisher publisher) throws IOException {
        Path program = StandInScripts.installed(root.resolve("bin/edi-speech"), standIn);
        return new LocalSpeechProgram(new PersonalConfiguration(home), new MachineProfile(home), programs, processTable, connection, clock, home,
                publisher, program.toString());
    }

    private void speakWhileTheProgramLoads() throws IOException {
        speech = speechRunning(LISTENS_UNTIL_THE_CORE_LETS_GO);
        switchSpeech(true);
        speech.keepToTheSwitch();
        speech.speak(new SpokenReply(LAMP_LIT), Delivery.SETTLED);
    }

    private List<String> requestsOfTheFirstAnswer() throws IOException {
        try (StandInSocket program = StandInSocket.answering(home.speechSocket(), SPEAKING)) {
            speech.keepToTheSwitch();
            return program.requests();
        }
    }

    private void switchSpeech(boolean on) throws IOException {
        Files.writeString(root.resolve("config/personal.yaml"), "speech:\n  enabled: " + on + "\n");
    }

    private Optional<ProcessHandle> theStandIn() throws InterruptedException {
        long patience = System.nanoTime() + Patience.FOR_REAL_WORK.toNanos();
        Optional<ProcessHandle> standIn = aStandInRunning();
        while (standIn.isEmpty() && System.nanoTime() < patience) {
            Thread.sleep(10);
            standIn = aStandInRunning();
        }
        return standIn;
    }

    private Optional<ProcessHandle> aStandInRunning() {
        Optional<ProcessHandle> standIn = ProcessHandle.current().children()
                .filter(child -> child.info().arguments().map(List::of).orElse(List.of()).contains(root.toString()))
                .findFirst();
        standIn.ifPresent(running -> processes.register(running.pid()));
        return standIn;
    }

    private void crashOnce() throws InterruptedException {
        speech.keepToTheSwitch();
        long patience = System.nanoTime() + Patience.FOR_REAL_WORK.toNanos();
        while (speech.state().condition() == SpeechCondition.STARTING && System.nanoTime() < patience) {
            Thread.sleep(10);
        }
    }

    private long startsSoFar() throws IOException, InterruptedException {
        return standInRecord("started-with").lines().count();
    }

    private String standInRecord(String name) throws IOException, InterruptedException {
        Path record = root.resolve(name);
        long patience = System.nanoTime() + Patience.FOR_REAL_WORK.toNanos();
        while (isEmptyOrMissing(record) && System.nanoTime() < patience) {
            Thread.sleep(10);
        }
        return Files.readString(record);
    }

    private static boolean isEmptyOrMissing(Path record) throws IOException {
        return !Files.exists(record) || Files.size(record) == 0;
    }

    private static int ownNiceness() throws IOException {
        String stat = Files.readString(Path.of("/proc/self/stat"));
        return Integer.parseInt(stat.substring(stat.lastIndexOf(')') + 2).split(" ")[16]);
    }

    private static final class StandInSocket implements AutoCloseable {

        private final Path socket;
        private final ServerSocketChannel server;
        private volatile String answer;
        private final BlockingQueue<String> requests = new LinkedBlockingQueue<>();

        private StandInSocket(Path socket, ServerSocketChannel server, String answer) {
            this.socket = socket;
            this.server = server;
            this.answer = answer;
            Thread.ofVirtual().start(this::serve);
        }

        static StandInSocket answering(Path socket, String answer) throws IOException {
            return new StandInSocket(socket, ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(socket)), answer);
        }

        void answersFromNowOn(String next) {
            answer = next;
        }

        List<String> requests() {
            return List.copyOf(requests);
        }

        @Override
        public void close() throws IOException {
            server.close();
            Files.deleteIfExists(socket);
        }

        private void serve() {
            try {
                while (true) {
                    try (SocketChannel connection = server.accept()) {
                        requests.add(new BufferedReader(Channels.newReader(connection, UTF_8)).readLine());
                        Writer answers = Channels.newWriter(connection, UTF_8);
                        answers.write(answer + "\n");
                        answers.flush();
                    }
                }
            } catch (AsynchronousCloseException closed) {
                Thread.interrupted();
            } catch (IOException broken) {
                throw new IllegalStateException(broken);
            }
        }
    }
}
