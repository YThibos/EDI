package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.DeliveryNotes;

class AsksOfTheCaptainTest {

    private static final String PROVEN = "\n## Proven before the merge\n\n- The berth is refused twice with 409 - BerthIntegrationTest - green in the request's CI run\n";
    private static final WalkThroughLimit THREE = new WalkThroughLimit(3);

    @ParameterizedTest
    @ValueSource(strings = {"", "\n## Proven before the merge\n", "\n## Proven before the merge\n\nNothing.\n"})
    void refusesALookInANoteThatListsNothingProven(String proven) {
        assertThat(gapsOf(looks(1) + proven, 0, THREE)).singleElement().asString()
                .startsWith("the note asks for the captain's eyes and lists nothing under `## Proven before the merge`, so list there what you proved");
    }

    @Test
    void asksForNoProofWhereNothingNeedsTheCaptainsEyes() {
        assertThat(gapsOf("## After the merge\n\nNothing.\n", 5, THREE)).isEmpty();
        assertThat(gapsOf(words(2), 5, THREE)).isEmpty();
    }

    @Test
    void countsTheOpenLooksOfTheOtherSlicesInTheWalkThroughOfTheTicket() {
        assertThat(gapsOf(looks(2) + PROVEN, 1, THREE)).isEmpty();
        assertThat(gapsOf(looks(2) + PROVEN, 2, THREE)).containsExactly("the ticket's walk-through would hold 4 looks, 2 of them open from its other slices"
                + " (`step:hang-lamp:1`, `step:hang-lamp:2`), and it holds 3 at most, so join the looks at one screen into one step and prove before the done"
                + " what a test can answer; when each of them still needs the captain's eyes, ask with `edi status needs-decision` for a higher"
                + " `walkThrough.mostStops`");
    }

    @Test
    void holdsTenLooksUnlessAnotherLimitIsSet() {
        assertThat(gapsOf(looks(10) + PROVEN, 0, WalkThroughLimit.STANDARD)).isEmpty();
        assertThat(gapsOf(looks(11) + PROVEN, 0, WalkThroughLimit.STANDARD)).singleElement().asString()
                .startsWith("the ticket's walk-through would hold 11 looks, and it holds 10 at most");
        assertThat(gapsOf(looks(11) + PROVEN, 0, new WalkThroughLimit(11))).isEmpty();
        assertThatThrownBy(() -> new WalkThroughLimit(0)).hasMessage("walkThrough.mostStops is 0, while a ticket's walk-through holds one stop or more.");
    }

    @Test
    void refusesAThirdAskForTheCaptainsWord() {
        assertThat(gapsOf(words(3), 0, THREE)).singleElement().asString()
                .startsWith("the note asks for the captain's word 3 times, and a merge asks for it 2 times at most, so join into one step");
    }

    private static List<String> gapsOf(String note, int openBeside, WalkThroughLimit limit) {
        List<StepAfterLanding> open = IntStream.rangeClosed(1, openBeside)
                .mapToObj(number -> new StepAfterLanding(new TaskId("hang-lamp"), number, new WrittenStep(StepKind.LOOK, "looks", "See the lamp.", List.of())))
                .toList();
        return new AsksOfTheCaptain(DeliveryNotes.read(note), open, limit).gaps();
    }

    private static String looks(int count) {
        return steps(count, "Look (looks): See lamp %d light up at the quay.");
    }

    private static String words(int count) {
        return steps(count, "Word (server): Restart gateway %d on the test server.");
    }

    private static String steps(int count, String step) {
        return "## After the merge\n\n" + IntStream.rangeClosed(1, count).mapToObj(number -> number + ". " + step.formatted(number) + "\n").collect(Collectors.joining());
    }
}
