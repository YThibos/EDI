package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.testing.DeliveryNotes;
import io.github.ythibos.edi.testing.StepExamples;

class StepNeedRulesTest {

    private static final Pattern EXAMPLE = Pattern.compile("\"((?:Look|Word|Check)[^\"]*)\"|`` ((?:Look|Word|Check).*?) ``|`((?:Look|Word) \\([^`]*)`");

    @ParameterizedTest
    @MethodSource("passing")
    void passesEveryPassingExample(String step) {
        assertThat(gapsOf(step)).isEmpty();
    }

    @Test
    void refusesEveryRefusedExampleForItsOwnReasonAlone() {
        assertThat(StepExamples.refusedSteps()).flatExtracting(StepNeedRulesTest::gapsOf).extracting(StepGap::breaks).containsExactly(
                "asks for an update of EDI, which is never a step",
                "asks the captain's eyes for a fixed answer",
                "gives `to be sure` as its reason, which is none of those of a `Look`",
                "asks for a choice, which is a decision and never a step",
                "names later work, which asks nothing now",
                "is a check without a command and the answer that passes");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Restart the gateway on the test server.", "Do: Restart the gateway on the test server.", "Test: Restart the gateway on the test server.",
            "Look: Restart the gateway on the test server.", "word (server) : Restart the gateway on the test server."})
    void refusesAStepThatDoesNotSayWhomItNeedsAndOffersEachForm(String step) {
        assertThat(gapsOf(step)).singleElement().extracting(StepGap::inWords).isEqualTo("step 1 after the merge does not say whom it needs,"
                + " so write `Look (signed in): Restart the gateway on the test server.` when it needs the captain's eyes, for `signed in`, `looks`, `reads`"
                + " or `own device`; `Word (server): Restart the gateway on the test server.` when it needs the captain's authority, for `server`,"
                + " `credential`, `database`, `release`, `root`, `deletion` or `another team`; or `` Check: `<command>` -> <the answer that passes> ``"
                + " when a command can answer it");
    }

    @ParameterizedTest
    @CsvSource({"Look,signed in", "Look,looks", "Look,reads", "Look,own device", "Word,server", "Word,credential", "Word,database", "Word,release", "Word,root",
            "Word,deletion", "Word,another team"})
    void takesEveryReasonOfItsOwnKindAlone(String opener, String reason) {
        String other = "Look".equals(opener) ? "Word" : "Look";

        assertThat(gapsOf(opener + " (" + reason + "): Open the harbour page of the pilots.")).isEmpty();
        assertThat(gapsOf(other + " (" + reason + "): Open the harbour page of the pilots.")).extracting(StepGap::breaks)
                .containsExactly("gives `" + reason + "` as its reason, which is none of those of a `" + other + "`");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Run `edi up` on the desktop so the core loads the store.", "Run `ops/install.sh` on the laptop once more.",
            "Update the installed build on both machines.", "Reinstall EDI on the laptop tonight."})
    void refusesAnUpdateOfEdi(String act) {
        assertThat(gapsOf("Word (server): " + act)).extracting(StepGap::breaks).containsExactly("asks for an update of EDI, which is never a step");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Push the story file to the tracker.", "Let the stories sync to the tracker again."})
    void refusesAPushOfAStory(String act) {
        assertThat(gapsOf("Word (server): " + act)).extracting(StepGap::breaks)
                .containsExactly("asks for a story to be pushed, which happens on its own when the merge is recorded");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Choose between the two notices for the pier.", "Say whether the berth notice stays on the page.", "Settle the name of the new berth page."})
    void refusesAChoice(String act) {
        assertThat(gapsOf("Look (reads): " + act)).extracting(StepGap::breaks).containsExactly("asks for a choice, which is a decision and never a step");
    }

    @ParameterizedTest
    @ValueSource(strings = {"See the page answer 404 for an unknown ship.", "See that the export is the same byte for byte.", "Run the test suite on the laptop once.",
            "Run `npm test` in the console directory once.", "See that the migration of the berths ran."})
    void refusesAFixedAnswerUnderALookAlone(String act) {
        assertThat(gapsOf("Look (looks): " + act)).extracting(StepGap::breaks).containsExactly("asks the captain's eyes for a fixed answer");
        assertThat(gapsOf("Word (server): " + act)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Look (looks): Choose a ship in the list and see its berth light up.",
            "Look (looks): See the 404 page in the harbour's own colours.",
            "Look (looks): Open the list of 500 ships and see that it scrolls smoothly.",
            "Look (looks): Open [the page of the next slice](https://example.org/409) in the browser once.",
            "Look (signed in): See EDI's updated berth page beside the ship's name.",
            "Word (server): Ask that the harbour's gateway is up and running again."})
    void takesWordsThatOnlyResembleARefusedCase(String step) {
        assertThat(gapsOf(step)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Check: `edi health`", "Check: `edi health` ->", "Check: edi health -> it runs", "Check: `edi health -> it runs`"})
    void refusesACheckWithoutItsCommandOrItsAnswer(String step) {
        assertThat(gapsOf(step)).extracting(StepGap::breaks).containsExactly("is a check without a command and the answer that passes");
    }

    @Test
    void readsARefusedCaseInAStepsChecklistToo() {
        assertThat(gapsOf("Look (looks): Open the harbour page of the pilots:\n   - it answers `409` twice;\n   - the next slice may start."))
                .extracting(StepGap::breaks).containsExactly("asks the captain's eyes for a fixed answer", "names later work, which asks nothing now");
    }

    @Test
    void givesOnlyRewritesThatPassThemselves() {
        List<String> examples = Stream.of("Look (looks): See docs/store.md above.", "Restart the gateway on the test server.",
                "Look (to be sure): Open the harbour page of the pilots.", "Check: the page shows it")
                .flatMap(step -> gapsOf(step).stream()).flatMap(gap -> examplesIn(gap.rewrite())).toList();

        assertThat(examples).hasSizeGreaterThanOrEqualTo(8).allSatisfy(example -> assertThat(gapsOf(example)).as(example).isEmpty());
    }

    @Test
    void keepsTheReasonOfAStepApartFromItsTextAndInItsWording() {
        DeliveryNote note = noteWith("Look (own device): Hold the page at arm's length outside.");

        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::kind, WrittenStep::reason, WrittenStep::text, WrittenStep::wording).containsExactly(
                tuple(StepKind.LOOK, "own device", "Hold the page at arm's length outside.", "Look (own device): Hold the page at arm's length outside."));
    }

    private static List<String> passing() {
        return StepExamples.PASSING;
    }

    private static Stream<String> examplesIn(String rewrite) {
        return EXAMPLE.matcher(rewrite).results()
                .map(found -> Stream.of(1, 2, 3).map(found::group).filter(Objects::nonNull).findFirst().orElseThrow());
    }

    private static List<StepGap> gapsOf(String step) {
        return StepTextRules.gapsIn(noteWith(step), List.of());
    }

    private static DeliveryNote noteWith(String step) {
        return DeliveryNotes.read("## After the merge\n\n1. " + step + "\n");
    }
}
