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

    private static final List<String> NEVER_A_STEP = List.of("run `edi update` on the laptop", "start `edi up` on the desktop", "run `./ops/install.sh` on the server",
            "update EDI on both machines", "reinstall the installed build", "push the story to the tracker", "push the story file", "sync the stories of the harbour",
            "start the next slice", "plan the next slice");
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
                + " or `own device`; write `Word (server): Restart the gateway on the test server.` when it needs the captain's authority, for `server`,"
                + " `credential`, `database`, `release`, `root`, `deletion` or `another team`; or write `` Check: `<command>` -> <the answer that passes> ``"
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
    @ValueSource(strings = {
            "Run `edi up` on the desktop so the core loads the store.",
            "Run `ops/install.sh` on the laptop once more.",
            "Update the installed build on both machines.",
            "Reinstall EDI on the laptop tonight.",
            "Run `git pull && edi update` on the desktop.",
            "Start `edi update` on each machine.",
            "Open a terminal and enter `edi update` there."})
    void refusesAnUpdateOfEdi(String act) {
        assertThat(gapsOf("Word (server): " + act)).extracting(StepGap::breaks).containsExactly("asks for an update of EDI, which is never a step");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Push the story file to the tracker.",
            "Open the tracker and push the story to it.",
            "Synchronise all the stories with the tracker."})
    void refusesAPushOfAStory(String act) {
        assertThat(gapsOf("Word (server): " + act)).extracting(StepGap::breaks)
                .containsExactly("asks for a story to be pushed, which happens on its own when the merge is recorded");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Settle the name of the new berth page.", "Decide which of the two berth pages stays.", "Decide the wording of the berth notice."})
    void refusesAChoice(String act) {
        assertThat(gapsOf("Look (reads): " + act)).extracting(StepGap::breaks).containsExactly("asks for a choice, which is a decision and never a step");
    }

    @ParameterizedTest
    @ValueSource(strings = {"See the page answer 404 for an unknown ship.", "See that a second berth is refused with a `409`.", "See the 500 error on a closed harbour.",
            "Open an unknown ship and see a 404.", "Ask for a second berth and see that it gives a `409`.", "See that the page refuses a second berth with `409`.",
            "See the 503 answers of the closed harbour.",
            "See the page answer 404 Not Found for an unknown ship.", "See that a second berth is refused with a `409 Conflict`.",
            "See 401 without a login.", "See that a signed-out pilot gets 403.", "Post a berth twice and get a 409 back.", "See HTTP 500 no longer appear on the berth page.",
            "Ask for a second berth and see the `409`.",
            "Open an unknown ship and see the 404.",
            "See the `409` when the berth is taken.",
            "See that the harbour answers the second ship with 409 and names the first.", "See that a closed berth returns 410 once.", "See that the export is the same byte for byte.", "Run the test suite on the laptop once.",
            "Run `npm test` in the console directory once.", "See that the migration of the berths ran."})
    void refusesAFixedAnswerUnderALookAlone(String act) {
        assertThat(gapsOf("Look (looks): " + act)).extracting(StepGap::breaks).containsExactly("asks the captain's eyes for a fixed answer");
        assertThat(gapsOf("Word (server): " + act)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Look (reads): Read what the notice says after `edi update`.",
            "Look (looks): See what `edi status` says after `edi update`.",
            "Look (reads): Read the page that explains what happens when you run `edi update`.",
            "Look (reads): Read the help page on what happens when you update EDI.",
            "Look (looks): Open the session page to push a story and see that its title wraps.",
            "Look (own device): On your phone open the dialogue to push a story and see that its title wraps.",
            "Word (root): Extend the rights of the worker user to run `edi update`.",
            "Word (root): Let the server account run `edi update` without a password.",
            "Word (root): Let `./ops/install.sh` run without a password.",
            "Look (looks): Choose a ship in the list and see its berth light up.",
            "Look (looks): See the 404 page in the harbour's own colours.",
            "Look (looks): Open the list of 500 ships and see that it scrolls smoothly.",
            "Look (looks): Open [the page of the next slice](https://example.org/409) in the browser once.",
            "Look (looks): Open the harbour page at 500 px wide and see that nothing overlaps.",
            "Look (looks): Zoom the page to 400% and see that the menu stays readable.",
            "Look (looks): See the panel fold within 500 ms.",
            "Look (looks): See the answer slide in at 500 px wide.",
            "Look (looks): See the sync badge sit beside the story's title.",
            "Look (looks): See the plan's row name the next slice in bold.",
            "Look (looks): Press the push button beside the story and see it light up.",
            "Look (looks): See the plan page mark which slice can start.",
            "Look (looks): Open the queue and see that a task can start with one click.",
            "Look (looks): See the plan say what the next slice builds.",
            "Look (looks): See the page of EDI-502 in the queue once.",
            "Look (looks): Open the list of 500 moored ships and see that it scrolls smoothly.",
            "Look (looks): Open the harbour with 500 moored ships and scroll to its end.",
            "Look (looks): Open berth 410 and see its ship stand beside the name.",
            "Look (looks): Open the queue, and see that a task can start with one click.",
            "Look (looks): See that the lamp is lit, and a task can start with one click.",
            "Look (looks): Open the plan, the next slice stands in bold.",
            "Look (looks): See the plan, which says what the next slice builds.",
            "Word (root): Give the worker user the right to the data folder so that the service can start.",
            "Word (root): Give the worker user the right to run `edi update` on the server.",
            "Word (credential): Give the harbour a token to push each story to the tracker.",
            "Word (database): Approve the change of the berth table before the work can start.",
            "Word (another team): Tell the pilots how `edi up` opens the page.",
            "Word (another team): Tell the pilots how to run `edi update` on their own.",
            "Look (signed in): Sign in as harbour master and confirm that a task on the queue can start with one click.",
            "Look (reads): Read the notice that asks to run `edi update` on the laptop.",
            "Look (looks): See the notice tell the pilot to run `edi update` once.",
            "Look (looks): Start the tour of the plan and see the next slice light up.",
            "Look (looks): Open the list with 500 or more ships and see that it scrolls smoothly.",
            "Look (looks): Open the page with 500 on its counter and see that the digits fit.",
            "Look (looks): See the 404 Not Found page in the harbour's own colours.",
            "Look (looks): See the 500 newest ships load without a jump.",
            "Look (looks): Press Start on a task and see its row move up.",
            "Look (looks): See the button that starts the next slice glow.",
            "Look (reads): Read the new text on how to update EDI in the guide.",
            "Word (credential): Give the harbour's account the right to push to the tracker.",
            "Word (database): Delete the 500 test ships from the test database.",
            "Word (another team): Ask the pilots whether the work on the pier can start on Monday.",
            "Word (server): Restart the sync service so the stories show their state.",
            "Look (reads): Open the page on updating EDI in the guide and judge its wording.",
            "Look (reads): Find the line about updating EDI in the guide.",
            "Look (looks): Open the dialogue to push a story and see that its title wraps.",
            "Look (signed in): Open the queue where each task can now start by hand.",
            "Word (another team): Ask the pilots when the work on the pier can start.",
            "Word (root): Let the worker user run `edi update` without a password.",
            "Word (root): Add a sudoers line for the worker user to run `edi update`.",
            "Look (reads): Read the notice the page shows after `edi update`.",
            "Look (looks): See the notice that `edi status` prints after an `edi update`.",
            "Word (root): Let `edi update` run without a password.",
            "Word (root): Make sure `edi update` needs no password for the worker user.",
            "Look (reads): Open the install guide: `edi update` must stand out as the second command.",
            "Look (reads): Read the help on how to write a story and push it to the tracker.",
            "Look (looks): See the story page offer to change the text and push it to the tracker.",
            "Word (another team): Tell the pilots how to write a story and push it to the tracker.",
            "Look (looks): Open the queue: the next task can start with one click.",
            "Look (signed in): Sign in and open the queue, HRB-12 can now start with one click.",
            "Look (looks): Open the queue, S4 can start from its own row.",
            "Look (looks): Open the plan, the next slice can start with one click.",
            "Look (signed in): Choose a ship in the list and confirm that its berth lights up.",
            "Look (looks): Choose a ship in the list and watch the map follow it.",
            "Look (looks): Choose a ship in the list: its berth must light up.",
            "Look (looks): Choose between the two views of the harbour and watch the map follow.",
            "Look (looks): See the map follow each of these acts:\n   - choose a ship with two berths;\n   - choose a berth without a ship.",
            "Look (reads): Say whether the berth notice reads well in French.",
            "Look (reads): Say whether the French text is correct.",
            "Look (own device): Say whether the title fits on one line.",
            "Look (looks): Say whether the map is easy to follow.",
            "Look (looks): Choose between the day and night view, the map must follow at once.",
            "Look (looks): Choose what the map shows and the legend must follow.",
            "Look (looks): Choose how the ships are sorted and the list must follow.",
            "Look (looks): Say whether the menu stays in place while you scroll.",
            "Look (looks): Say whether the map looks as it should.",
            "Look (looks): Say whether every label stands where it should be.",
            "Look (reads): Say whether the French text says what it should say.",
            "Look (looks): Choose between the day and night view and the map follows at once.",
            "Look (looks): Choose between the day and night view to see the map follow.",
            "Look (looks): See the map follow each of these acts:\n   - choose between the day and night view\n   - settle a ship in its berth",
            "Look (reads): Choose between the two notices for the pier.",
            "Look (looks): Press sync on a story and see it light up.",
            "Look (looks): See the last push of each story beside its name.",
            "Look (looks): See the badge say that the story is pushed.",
            "Look (reads): Read the help of `edi update` and see that it is clear.",
            "Look (looks): See the `edi update` line in the header.",
            "Word (server): Give the sync service the right to read the folder that holds each story.",
            "Look (looks): See the sync badge of the story turn green.",
            "Look (looks): See the picture of 500 by 400 pixels stay sharp.",
            "Look (reads): Read the help that explains how `edi up` opens the page.",
            "Look (reads): Read the notice that names the command `edi update` once.",
            "Look (reads): Read the notice that names `edi update` as the way forward.",
            "Look (looks): See the updated EDI logo in the header of the page.",
            "Look (signed in): See EDI's updated berth page beside the ship's name.",
            "Word (server): Ask that the harbour's gateway is up and running again."})
    void takesWordsThatOnlyResembleARefusedCase(String step) {
        assertThat(gapsOf(step)).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("everyActAsked")
    void refusesEveryActThatIsNeverAStepWhereItOpensASentenceOrAnAct(String act) {
        assertThat(gapsOf("Word (server): " + act)).singleElement().extracting(StepGap::breaks).asString().containsAnyOf("an update of EDI", "a story to be pushed", "later work");
    }

    @ParameterizedTest
    @MethodSource("everyActBehindAnotherOpening")
    void letsAnActThroughThatOpensNeitherASentenceNorAnActSinceTheOpeningsAreTheGate(String act) {
        assertThat(gapsOf("Word (server): " + act)).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("everyActShownOrGranted")
    void takesEveryActThatIsNeverAStepWhereItIsOnlyShownExplainedOrGranted(String act) {
        assertThat(gapsOf("Word (root): " + act)).isEmpty();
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
    void offersNoLookForAFixedAnswerAndNoFormForWhatIsNeverAStep() {
        assertThat(gapsOf("Test: Ask for a second berth and see the 409 answer.")).singleElement().extracting(StepGap::rewrite).asString()
                .startsWith("prove it with a test before the done and list it under `## Proven before the merge`; write `Word (server): ").doesNotContain("Look (");
        assertThat(gapsOf("Do: Run `edi update` on the laptop once.")).extracting(StepGap::breaks)
                .containsExactly("asks for an update of EDI, which is never a step");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "The work may start on the tide table.",
            "The work on the berth notice may start.",
            "Work on the tide table can begin.",
            "Leave the tide table for the next slice.",
            "The next slice will add the tide table.",
            "See the berth page. The next slice may start.",
            "The next task may start on the tide table.",
            "S4 may now start on the tide table.",
            "S4's work may start on the tide table.",
            "After this merge, S4 can start.",
            "Read the plan: S4 may now start on the tide table.",
            "HRB-14 may start after this merge."})
    void refusesLaterWork(String act) {
        assertThat(gapsOf("Look (reads): " + act)).extracting(StepGap::breaks).containsExactly("names later work, which asks nothing now");
    }

    @Test
    void givesOnlyRewritesThatPassThemselves() {
        List<String> examples = Stream.of("Look (looks): See docs/store.md above.", "Restart the gateway on the test server.",
                "Look (to be sure): Open the harbour page of the pilots.", "Check: the page shows it", "Test: Ask for a second berth and see the 409 answer.",
                "Look (to be sure): Ask for a second berth and see the 409 answer.", "Do: Push the story to the tracker.", "Decide the wording of the notice.")
                .flatMap(step -> gapsOf(step).stream()).flatMap(gap -> examplesIn(gap.rewrite())).toList();

        assertThat(examples).hasSizeGreaterThanOrEqualTo(8).allSatisfy(example -> assertThat(gapsOf(example)).as(example).isEmpty());
    }

    @Test
    void keepsTheReasonOfAStepApartFromItsTextAndInItsWording() {
        DeliveryNote note = noteWith("Look (own device): Hold the page at arm's length outside.");

        assertThat(note.stepsAfterLanding()).extracting(WrittenStep::kind, WrittenStep::reason, WrittenStep::text, WrittenStep::wording).containsExactly(
                tuple(StepKind.LOOK, "own device", "Hold the page at arm's length outside.", "Look (own device): Hold the page at arm's length outside."));
    }

    private static Stream<String> everyActAsked() {
        return eachWith("%s.", "After the merge, %s.", "After the merge %s.", "Remember to %s.", "Please %s.", "Open the berth page and %s.", "Read the notes, then %s.",
                "Read the notes, and then %s.", "See the berth page. Then %s.", "On the laptop, %s and restart the gateway.");
    }

    private static Stream<String> everyActBehindAnotherOpening() {
        return eachWith("Open a terminal to %s.", "Ask the pilots to %s.", "Log in on the desktop to %s.", "Find a moment to %s.");
    }

    private static Stream<String> everyActShownOrGranted() {
        return eachWith("Open the dialogue to %s and see that its title wraps.", "Find the button to %s in the header.", "Read the help on how to %s.",
                "Tell the pilots how to %s.", "See the page offer to %s.", "See the notice tell the pilot to %s.", "Ask the pilots whether to %s.",
                "Permit the worker user to %s.", "Authorise the worker user to %s.", "Allow the worker user to %s.", "Give the worker user the right to %s.",
                "Let the worker user %s.");
    }

    private static Stream<String> eachWith(String... frames) {
        return Stream.of(frames).flatMap(frame -> NEVER_A_STEP.stream().map(frame::formatted));
    }

    private static List<String> passing() {
        return StepExamples.PASSING;
    }

    private static Stream<String> examplesIn(String rewrite) {
        return EXAMPLE.matcher(rewrite).results()
                .map(found -> Stream.of(1, 2, 3).map(found::group).filter(Objects::nonNull).findFirst().orElseThrow());
    }

    private static List<StepGap> gapsOf(String step) {
        return StepTextRules.gapsIn(noteWith(step), List.of(), List.of());
    }

    private static DeliveryNote noteWith(String step) {
        return DeliveryNotes.read("## After the merge\n\n1. " + step + "\n");
    }
}
