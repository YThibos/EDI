package io.github.ythibos.edi.application.primary;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.visor.ShowTheVisor;
import io.github.ythibos.edi.domain.personality.Mood;
import io.github.ythibos.edi.domain.primary.Prompt;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.RecordedSource;
import io.github.ythibos.edi.domain.visor.Expression;
import io.github.ythibos.edi.domain.visor.Visor;
import io.github.ythibos.edi.testing.CapturedLogs;
import io.github.ythibos.edi.testing.ObservedVisorFile;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class ShowTheMessageReadTest {

    private static final String TEASE = "That lamp is a marvel ;)";
    private static final String TIMER = "Check the build ;)";
    private static final PromptId PROMPT = new PromptId("p1");
    private static final String TRANSCRIPT = "/transcripts/primary.jsonl";

    @TempDir
    private Path directory;

    private TestHome home;
    private ObservedVisorFile file;
    private ShowTheVisor visor;
    private ShowTheMessageRead messages;

    @BeforeEach
    void openAHomeWithAPictureForEveryExpression() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory).withAPlaceholderForEveryExpression("");
        file = new ObservedVisorFile(home.home());
        visor = home.showTheVisorWriting(file);
        messages = home.showTheMessageReadOn(visor);
    }

    @AfterEach
    void closeTheVisor() {
        messages.close();
        visor.close();
    }

    @Test
    void readsAMessageKnownToBeTypedAtOnceAndThenAnswersItsMood() {
        messages.messageArrived(new Prompt(TEASE, RecordedSource.TYPED_BY_A_PERSON), PROMPT, TRANSCRIPT);
        home.clock().advance(Duration.ofSeconds(2));
        visor.show();

        assertThat(file.shownSoFar()).containsExactly(Expression.READING, Expression.SMIRK);
    }

    @Test
    void readsAMessageOnceItsEntryInTheTranscriptSaysAPersonTypedIt() throws InterruptedException {
        messages.messageArrived(new Prompt(TEASE, RecordedSource.NOT_YET_WRITTEN), PROMPT, TRANSCRIPT);
        home.runtime().transcriptHoldsTheEntryOfTheMessage(TEASE, RecordedSource.TYPED_BY_A_PERSON);

        file.await(Expression.READING);
    }

    @Test
    void readsNoMessageOfATimer() throws InterruptedException {
        home.runtime().transcriptHoldsTheEntryOfTheMessage(TIMER, RecordedSource.SCHEDULED_TASK);
        home.runtime().transcriptHoldsTheEntryOfTheMessage("Thank you :)", RecordedSource.TYPED_BY_A_PERSON);

        messages.messageArrived(new Prompt(TIMER, RecordedSource.NOT_YET_WRITTEN), PROMPT, TRANSCRIPT);
        messages.messageArrived(new Prompt("Thank you :)", RecordedSource.NOT_YET_WRITTEN), PROMPT, TRANSCRIPT);
        file.await(Expression.READING);
        home.clock().advance(Duration.ofSeconds(2));
        visor.show();

        file.await(Expression.SMILE);
        home.clock().advance(Duration.ofSeconds(10));
        visor.show();
        file.await(Visor.IDLE);
    }

    @Test
    void logsNeitherTheMessageNorTheMoodReadFromIt() {
        try (CapturedLogs logs = CapturedLogs.ofEveryLogger()) {
            messages.messageArrived(new Prompt(TEASE, RecordedSource.TYPED_BY_A_PERSON), PROMPT, TRANSCRIPT);

            assertThat(logs.lines()).noneMatch(line -> line.contains(TEASE) || line.contains(Mood.TEASING.word()));
        }
    }

    @Test
    void looksUpNoMessageWhenTheMachineShowsNoExpression() throws IOException {
        home.writing("config/machine.yaml", "visor:\n  expressions: false\n");

        messages.messageArrived(new Prompt(TEASE, RecordedSource.TYPED_BY_A_PERSON), PROMPT, TRANSCRIPT);

        assertThat(file.shownSoFar()).isEmpty();
    }
}
