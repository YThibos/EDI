package io.github.ythibos.edi.adapter.speech;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.home.PersonalConfiguration;
import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.adapter.process.ProcessTable;
import io.github.ythibos.edi.adapter.process.Program;
import io.github.ythibos.edi.adapter.process.ProgramCall;
import io.github.ythibos.edi.adapter.process.RunningProgram;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.Speech;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.SpeechCondition;
import io.github.ythibos.edi.domain.speech.SpeechMachine;
import io.github.ythibos.edi.domain.speech.SpeechRestarts;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.speech.SpokenReply;

@Component
public class LocalSpeechProgram implements Speech {

    private static final Logger LOG = LoggerFactory.getLogger(LocalSpeechProgram.class);
    private static final String EXECUTABLE = "edi-speech";
    private static final Duration PATIENCE_FOR_ITS_FIRST_ANSWER = Duration.ofMinutes(2);
    private static final Duration GRACE_TO_END = Duration.ofSeconds(5);

    private final PersonalConfiguration personal;
    private final MachineProfile machine;
    private final ExternalPrograms programs;
    private final SpeechConnection connection;
    private final Clock clock;
    private final EdiHome home;
    private final ApplicationEventPublisher publisher;
    private final Path executable;
    private RunningProgram running;
    private Instant startedAt;
    private boolean answered;
    private boolean switchedOn;
    private SpeechRestarts restarts = SpeechRestarts.afresh();
    private HeldText held;
    private volatile SpeechState state;

    public LocalSpeechProgram(PersonalConfiguration personal, MachineProfile machine, ExternalPrograms programs, ProcessTable processes,
            SpeechConnection connection, Clock clock, EdiHome home, ApplicationEventPublisher publisher,
            @Value("${edi.speech.program:}") String executable) {
        this.personal = personal;
        this.machine = machine;
        this.programs = programs;
        this.connection = connection;
        this.clock = clock;
        this.home = home;
        this.publisher = publisher;
        this.executable = executable.isBlank() ? besideTheCore(processes) : Path.of(executable);
        this.state = SpeechState.off(clock.now());
    }

    @EventListener(ApplicationReadyEvent.class)
    public void coreStarted() {
        keepToTheSwitch();
    }

    @Scheduled(fixedDelayString = "${edi.speech.round:PT5S}", initialDelayString = "${edi.speech.round:PT5S}")
    public synchronized void keepToTheSwitch() {
        noticeAnEnd();
        try {
            if (personal.speech().on()) {
                keepSpeaking();
            } else {
                keepSilent();
            }
        } catch (RuntimeException unreadable) {
            enter(SpeechCondition.ERROR, "speech cannot follow its switch: " + unreadable.getMessage());
        }
    }

    @Override
    public synchronized void switched() {
        restarts = SpeechRestarts.afresh();
        keepToTheSwitch();
    }

    @Override
    public synchronized void speak(SpokenReply reply, Delivery delivery) {
        held = null;
        exchange(() -> connection.speak(reply.words(), delivery));
        if (isStillLoading()) {
            held = new HeldText(reply, delivery, clock.now());
        }
    }

    @Override
    public synchronized void stop() {
        held = null;
        exchange(connection::stop);
    }

    @Override
    public synchronized boolean isReading() {
        return state().condition() == SpeechCondition.SPEAKING || holdsAFreshText();
    }

    @Override
    public synchronized SpeechState state() {
        exchange(connection::state);
        return state;
    }

    @Override
    public SpeechState lastKnownState() {
        return state;
    }

    @EventListener(ContextClosedEvent.class)
    public synchronized void coreStopping() {
        if (running != null) {
            endTheProgram();
        }
    }

    private static Path besideTheCore(ProcessTable processes) {
        return processes.ownExecutable().map(core -> core.resolveSibling(EXECUTABLE)).orElse(Path.of(EXECUTABLE));
    }

    private void noticeAnEnd() {
        if (running != null) {
            running.exitCode().ifPresent(this::programEnded);
        }
    }

    private void programEnded(int exitCode) {
        running = null;
        answered = false;
        failed("the speech program ended unasked with exit code " + exitCode);
    }

    private void failed(String words) {
        restarts = restarts.failed();
        enter(SpeechCondition.ERROR, words + (restarts.haveGivenUp()
                ? ", the third failure in a row, so speech stays off until it is switched on again"
                : ", so it is started again within a minute"));
    }

    private void enter(SpeechCondition condition, String words) {
        SpeechState before = state;
        state = before.becoming(condition, words, clock.now());
        if (state != before) {
            tellOfTheChange();
        }
    }

    private void tellOfTheChange() {
        if (state.condition() == SpeechCondition.ERROR) {
            LOG.warn("Speech failed: {}; the speech program's log is {}", state.words(), home.speechLog());
        }
        publisher.publishEvent(new SpeechChanged(state.condition()));
    }

    private void keepSpeaking() {
        if (!switchedOn) {
            switchedOn = true;
            restarts = SpeechRestarts.afresh();
        }
        if (running == null) {
            startWhenAllowed();
        } else {
            ask(connection::state);
        }
    }

    private void startWhenAllowed() {
        Instant now = clock.now();
        if (restarts.allowAStartAt(now)) {
            restarts = restarts.startedAt(now);
            start(now);
        }
    }

    private void start(Instant now) {
        if (!Files.isExecutable(executable)) {
            failed("the speech program is not installed at " + executable);
            return;
        }
        try {
            SpeechMachine settings = machine.speechMachine();
            running = programs.startInTheBackground(callFor(settings), settings.priority(), home.speechLog());
            startedAt = now;
            enter(SpeechCondition.STARTING, "");
        } catch (RuntimeException unstartable) {
            failed("the speech program could not start: " + unstartable.getMessage());
        }
    }

    private ProgramCall callFor(SpeechMachine settings) {
        return ProgramCall.of(Program.SPEECH, executable.toString(), home.root(), List.of(
                "--home", home.root().toString(),
                "--device", settings.device().profileName(),
                "--threads", Integer.toString(settings.threads()),
                "--stale-after", settings.staleAfter().toString(),
                "--player", settings.player().profileName()));
    }

    private void ask(Supplier<ProgramAnswer> exchange) {
        try {
            observe(exchange.get());
        } catch (SpeechUnanswered unanswered) {
            notAnswered(unanswered);
        }
    }

    private void observe(ProgramAnswer answer) {
        boolean firstAnswer = !answered;
        answered = true;
        if (answer.saysATextWasSpoken()) {
            restarts = restarts.spokeAText();
        }
        enter(answer.condition(), answer.words());
        if (firstAnswer) {
            handOverTheHeldText();
        }
    }

    private void handOverTheHeldText() {
        HeldText text = held;
        held = null;
        if (text != null && isFresh(text)) {
            ask(() -> connection.speak(text.reply().words(), text.delivery()));
        }
    }

    private boolean holdsAFreshText() {
        return held != null && isFresh(held);
    }

    private boolean isFresh(HeldText text) {
        return text.isFreshAt(clock.now(), machine.speechMachine().staleAfter());
    }

    private void notAnswered(SpeechUnanswered unanswered) {
        if (answered) {
            enter(SpeechCondition.ERROR, unanswered.getMessage());
        } else if (!clock.now().isBefore(startedAt.plus(PATIENCE_FOR_ITS_FIRST_ANSWER))) {
            endTheProgram();
            failed("the speech program did not answer within " + PATIENCE_FOR_ITS_FIRST_ANSWER.toMinutes() + " minutes of its start");
        }
    }

    private void endTheProgram() {
        RunningProgram ending = running;
        running = null;
        answered = false;
        ending.end(GRACE_TO_END);
    }

    private void keepSilent() {
        held = null;
        if (running != null) {
            endTheProgram();
        }
        switchedOn = false;
        enter(SpeechCondition.OFF, "");
    }

    private void exchange(Supplier<ProgramAnswer> exchange) {
        noticeAnEnd();
        if (running != null) {
            ask(exchange);
        }
    }

    private boolean isStillLoading() {
        return running != null && !answered;
    }

    private record HeldText(SpokenReply reply, Delivery delivery, Instant since) {

        boolean isFreshAt(Instant now, Duration staleAfter) {
            return !now.isAfter(since.plus(staleAfter));
        }
    }
}
