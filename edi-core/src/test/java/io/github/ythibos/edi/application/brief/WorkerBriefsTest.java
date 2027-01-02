package io.github.ythibos.edi.application.brief;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.NumberedCriteria;
import io.github.ythibos.edi.domain.delivery.ReleaseLabels;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepFact;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.testing.BriefFixtures;
import io.github.ythibos.edi.testing.StepExamples;

class WorkerBriefsTest {

    private static final String NOTHING_BEYOND_THE_ITEM = "- Nothing a person would see or use beyond the item, such as a command, an option, a"
            + " setting, a page, a wording or a default, is built before you ask it with `needs-decision` and it is answered: build the item"
            + " meanwhile without stopping, leave out an addition still unanswered at your done, and make every technical choice yourself.\n";
    private static final String WHAT_WAS_ADDED = "`## Added beyond the item` the single line `Nothing.` or one line `- D<n>: <what a person sees or uses>`"
            + " per addition, naming the answered decision that allowed it";
    private static final int LINES_OF_THE_LARGEST_SHIP_BRIEF = 119;
    private static final String PLAN = "Follow the plan that research task `plan-lamp` settled; its report follows verbatim.\n\n1. Fit the brass lamp.";

    private final WorkerBriefs briefs = new WorkerBriefs();

    @Test
    void namesTheModelAndTheRuleThatChoseItWithTheSizeItMatched() {
        assertThat(briefs.briefFor(BriefFixtures.shipFollowing(null, "", false)))
                .contains("- Delivery: draft-review\n- Model: claude-sonnet-5-5 at high, chosen by the override for harness on implementation of size S\n");
    }

    @Test
    void putsThePlanOfAPlannedShipBeforeItsOwnBuildInstructions() {
        String brief = briefs.briefFor(BriefFixtures.shipFollowing(PLAN, "Keep the old bracket.", false));

        assertThat(brief).contains("## Spec\n\n" + PLAN + "\n\nKeep the old bracket.\n\n## Project rules");
        assertThat(briefs.briefFor(BriefFixtures.shipFollowing(PLAN, "", false))).contains("## Spec\n\n" + PLAN + "\n\n## Project rules");
    }

    @Test
    void givesThePipelineThePlanAndBuildInstructionsOfAPlannedShipAfterTheCaptainsIntent() {
        String intent = briefs.pipelineIntentFor(BriefFixtures.shipFollowing(PLAN, "Keep the old bracket.", false)).text();

        assertThat(intent).startsWith("## Captain's intent\n\nFit the lamp in the hall.\n\n## Spec\n\n" + PLAN + "\n\nKeep the old bracket.\n\n");
    }

    @Test
    void asksForTheWorkedLineOnlyWhileTheMachineProfileRequiresIt() {
        String worked = "end `/home/developer/.edi/data/tasks/fit-lamp/report.md` with the line `worked: <start> -> <end> = <H>h<MM>m`";

        assertThat(briefs.briefFor(BriefFixtures.shipFollowing(null, "", true))).contains("Before you report done, " + worked);
        assertThat(briefs.briefFor(BriefFixtures.shipFollowing(null, "", false))).doesNotContain("worked:");
    }

    @Test
    void tellsTheWorkerOfAnotherProjectToWriteDeveloperAndLeaveTheInternalCodesOut() {
        String rule = "- Text bound for the project or its tracker, such as a commit, a merge request's title and body, a story file or a decision record,"
                + " never says \"captain\" or \"commander\" in any case, never uses the word \"brief\" or \"briefs\", which names a worker's instructions,"
                + " and never carries an internal decision or question code such as D103 or Q10 A: write \"developer\" instead, say what the change"
                + " does instead of naming a brief, and say a question and its answer in plain words; the publish check refuses all three.\n";

        assertThat(briefs.briefFor(BriefFixtures.shipFollowing(null, "", false))).contains(rule);
        assertThat(briefs.briefFor(BriefFixtures.scout())).contains(rule);
        assertThat(briefs.briefFor(BriefFixtures.shipOnEdiItself())).doesNotContain("Text bound for the project or its tracker");
    }

    @Test
    void leavesTheFullBuildAndTheNativeBuildToCiWhereTheProjectsCiRuns() {
        String brief = briefs.briefFor(BriefFixtures.shipWhereCi(true));

        assertThat(brief).contains("## Validation and delivery\n\n"
                + "Leave the full build to CI: locally, run the tests the change touches and the change's own end-to-end checks, and neither"
                + " `./mvnw -B verify` nor `./mvnw -B -Pnative,quick-build verify`.\n"
                + "Validate early: run `edi validate` as soon as those checks pass, so CI starts on the merge request EDI publishes; its run on your"
                + " last commit is the full-build evidence.\n"
                + "Run a wider local build only to diagnose a CI failure.\n"
                + "Write the delivery note before you validate, since EDI puts it in the merge request's description: it names the targeted checks"
                + " run locally, and never says a step passed that was not run.\n\n"
                + "Commit on `feature/HRN-3`")
                .doesNotContain("Run the local native build", "local evidence", "local verification");
    }

    @Test
    void leavesTheFullBuildToCiWhereTheProjectsCiRunsAndItBuildsNoNativeImage() {
        String brief = briefs.briefFor(BriefFixtures.shipWithoutANativeImageWhereCi(true));

        assertThat(brief).contains("## Validation and delivery\n\n"
                + "Leave the full build to CI: locally, run the tests the change touches and the change's own end-to-end checks, and not"
                + " `./mvnw -B verify`.\n"
                + "Validate early:")
                .contains("Run a wider local build only to diagnose a CI failure.\n")
                .doesNotContain("native", "local verification");
    }

    @Test
    void tellsAMechanicalWorkerThatEdiRunsTheVerifyCommandItselfWhereTheProjectsCiRuns() {
        String brief = briefs.briefFor(BriefFixtures.largestShip("Rename the lamp.", "Rename Lamp to Lantern."));

        assertThat(brief).contains("and neither `./mvnw -B verify` nor `./mvnw -B -Pnative,quick-build verify`.\n"
                + "EDI runs `./mvnw -B verify` itself when it checks the done of this mechanical task, so you do not run it.\n"
                + "Validate early:")
                .contains("EDI accepts the done only when the project's verify command, which EDI runs itself, passes and the change touches only the"
                        + " named files;");
        assertThat(briefs.briefFor(BriefFixtures.shipWhereCi(true))).doesNotContain("EDI runs", "mechanical task");
    }

    @Test
    void asksForTheLocalNativeBuildOnlyWhenTheChangeCanReachTheNativeImageWhereTheProjectsCiDoesNotRun() {
        String brief = briefs.briefFor(BriefFixtures.shipWhereCi(false));

        assertThat(brief).contains("## Validation and delivery\n\n"
                + "Run the local native build `./mvnw -B -Pnative,quick-build verify` only when the change can reach the native image: it touches"
                + " reflection or serialisation-bound types, resources the image reads, Spring configuration, native-image configuration, dependencies"
                + " or build files.\n"
                + "Otherwise `./mvnw -B verify` is the local evidence: the merge request body says the native build was not needed and why.\n\n"
                + "Commit on `feature/HRN-3`")
                .doesNotContain("Leave the full build to CI", "left to CI", "Run a wider local build");
    }

    @Test
    void asksForTheLocalVerificationAloneWhereTheProjectsCiDoesNotRunAndItBuildsNoNativeImage() {
        String brief = briefs.briefFor(BriefFixtures.shipWithoutANativeImageWhereCi(false));

        assertThat(brief).contains("## Validation and delivery\n\nCommit on `feature/HRN-3`")
                .doesNotContain("native", "Leave the full build to CI", "Run a wider local build");
    }

    @Test
    void tellsTheWorkerToCatchUpWithTheBaseByAMergeCommitBeforeEachValidation() {
        String brief = briefs.briefFor(BriefFixtures.shipWhereCi(true));

        assertThat(brief).contains("```\n\nBefore each validation, fetch, and when the branch is behind `origin/main` run"
                + " `git merge --no-ff -m \"HRN-3 Merge origin/main into feature/HRN-3\" origin/main`; never rebase.\n");
    }

    @Test
    void givesEdiValidateAndItsInboxMessagesAsTheWayToValidateAndDeliver() {
        String brief = briefs.briefFor(BriefFixtures.shipWithoutANativeImageWhereCi(true));

        assertThat(brief).contains("## Validation and delivery\n\n", "then validate and deliver through EDI's own validation from the isolated copy:\n\n"
                        + "```sh\nedi validate\n```\n\nBefore each validation, fetch, and when the branch is behind `origin/main` run"
                        + " `git merge --no-ff -m \"HRN-3 Merge origin/main into feature/HRN-3\" origin/main`; never rebase.\n",
                "Never push the branch or open, edit or mark the merge request yourself",
                "Run `edi push`, with which EDI checks the committed branch and pushes it, only when EDI asks you to because a validation did not publish.\n",
                "marks the request ready for review once its checks pass at the head EDI published.\n",
                "answer it with `edi validation answer <stage> --fixed <numbers>`, or dismiss one you judge wrong with `--dismiss <numbers> --why",
                "raise an ask-captain finding with `edi status needs-decision --key <its key>` and stop; then run `edi validate` again.\n",
                "when the validation passed; `edi validation status fit-lamp` shows where it stands.",
                "Validate early: run `edi validate` as soon as those checks pass",
                "Write the delivery note before you validate, since EDI puts it in the merge request's description")
                .doesNotContain("--intent", "Answer each gate", "mark it ready for review once", "Push early",
                        "The merge request body names the CI run");
        assertThat(briefs.briefFor(BriefFixtures.shipWithoutANativeImageWhereCi(false))).contains("marks the request ready for review once its validation passes.\n");
    }

    @Test
    void tellsTheWorkerOfAProjectThatReleasesByLabelWhereToNameTheLabelAndWhichIsTheDefault() {
        ReleaseLabels labels = new ReleaseLabels(List.of("release::patch", "release::minor"), "release::patch");

        assertThat(briefs.briefFor(BriefFixtures.shipReleasedBy(labels))).contains("carries one of release::patch, release::minor: name the one"
                + " this change needs on a line `Release label: <label>` of its own in your delivery note, or EDI sets release::patch.\n");
        assertThat(briefs.briefFor(BriefFixtures.shipWhereCi(true))).doesNotContain("Release label:");
    }

    @Test
    void namesTheForgeReadsThroughEdiOnlyWhereTheProjectRegistersAForge() {
        String reads = "You hold no login to the forge: read an issue with `edi forge issue <number>`, a merge or pull request with `edi forge request"
                + " <number>`, and the failed steps' log of your own request with `edi forge failed-log`; `git fetch` brings the origin as EDI last fetched it.\n";

        assertThat(BriefFixtures.everyKindOfBrief()).isNotEmpty().allSatisfy(facts -> assertThat(briefs.briefFor(facts).contains(reads))
                .isEqualTo(facts.project().forge() != null));
    }

    @Test
    void asksAShipWithARequestToKeepScreenshotsOfAVisibleChangeAndNoWorkerToPostOne() {
        String asked = "When a person can see the change, such as a page or a message, look at it in the headless browser `EDI_BROWSER` names, with"
                + " invented data only, keep screenshots of it in the task directory and name their files in the delivery note, as you say there what was not"
                + " looked at where no browser starts.\n";

        assertThat(List.of(BriefFixtures.shipWhereCi(true), BriefFixtures.shipOnGitLab())).allSatisfy(facts -> assertThat(briefs.briefFor(facts))
                .contains(asked).doesNotContain("gh pr comment", "glab mr note", "--attach"));
        assertThat(briefs.briefFor(BriefFixtures.shipBuildingANativeImage(DeliveryMode.LOCAL_BRANCH))).doesNotContain("screenshots");
        assertThat(briefs.briefFor(BriefFixtures.scout())).doesNotContain("screenshots");
    }

    @Test
    void takesTheValidationsPassAndTheReadyMarkAsTheEvidenceOfDone() {
        assertThat(briefs.briefFor(BriefFixtures.shipWithoutANativeImageWhereCi(true)))
                .contains("## Definition of done\n\nYour last validation passed at your last commit and EDI marked its merge request ready for review, and"
                        + " `/home/developer/.edi/data/tasks/fit-lamp/report.md` holds a short delivery note.\n",
                        "is open, as a draft or ready for review, or merged, at your last commit, while no validation of it runs, and the branch adds no")
                .doesNotContain("CI is green");
    }

    @Test
    void asksADraftReviewShipForItsAfterTheMergeSectionAndWhatItAddedBeyondTheItemInOneSentence() {
        assertThat(briefs.briefFor(BriefFixtures.shipWhereCi(true))).contains("In that note, put the steps that remain after the merge under `## After the merge`,"
                + " one numbered step per line, or the single line `Nothing.` when there is none, and under " + WHAT_WAS_ADDED + "; EDI refuses a done"
                + " without either section, and lists each `Look` and `Word` to the captain when the merge is recorded.\n");
    }

    @Test
    void asksEveryOtherShipForWhatItAddedBeyondTheItemInTheSentenceThatNamesItsNote() {
        String report = "`/home/developer/.edi/data/tasks/fit-lamp/report.md`";

        assertThat(briefs.briefFor(BriefFixtures.shipBuildingANativeImage(DeliveryMode.LOCAL_BRANCH)))
                .contains("the project's tests pass, and " + report + " holds a short delivery note that puts under " + WHAT_WAS_ADDED
                        + ", or EDI refuses the done.\n");
        assertThat(briefs.briefFor(BriefFixtures.shipBuildingANativeImage(DeliveryMode.REPORT)))
                .contains("## Definition of done\n\n" + report + " records each change and the check that verified it, and under " + WHAT_WAS_ADDED + ".\n");
    }

    @Test
    void asksEveryShipWhoseItemNumbersItsCriteriaForALineOnEachWithoutALineMoreInTheBrief() {
        NumberedCriteria three = new NumberedCriteria(List.of("It lights.", "It dims.", "It is brass."));
        String asked = " The item numbers its acceptance criteria 1 to 3, so the note also puts under `## Acceptance criteria` one line for each: `<number>. <the test"
                + " or the command that shows it>`, or `<number>. Not met: <why>`; EDI refuses a done that leaves a number out, and puts each criterion not met to"
                + " the captain as a question with the delivery.\n";

        for (BriefFacts ship : List.of(BriefFixtures.shipWhereCi(true), BriefFixtures.shipBuildingANativeImage(DeliveryMode.LOCAL_BRANCH),
                BriefFixtures.shipBuildingANativeImage(DeliveryMode.REPORT))) {
            String brief = briefs.briefFor(ship.askingToAccountFor(three));

            assertThat(brief).contains(asked);
            assertThat(brief.lines().count()).isEqualTo(briefs.briefFor(ship).lines().count());
            assertThat(briefs.briefFor(ship)).doesNotContain("## Acceptance criteria");
        }
    }

    @Test
    void givesEveryShipTheRuleOnAdditionsAsOneBulletUnderItsHardRulesAndAScoutNone() {
        assertThat(BriefFixtures.everyKindOfBrief().filter(WorkerBriefsTest::isAShip).map(briefs::briefFor))
                .hasSize(3)
                .allSatisfy(brief -> assertThat(brief).contains("never force-push, and never merge into one.\n" + NOTHING_BEYOND_THE_ITEM));
        assertThat(briefs.briefFor(BriefFixtures.scout())).doesNotContain("beyond the item");
    }

    @Test
    void keepsTheFixedTextOfTheLargestShipBriefWithinTheLimitOf120() {
        String brief = briefs.briefFor(BriefFixtures.largestShip("Fit the lamp.", "Fit it in the hall."));

        assertThat(brief.lines().count()).isEqualTo(LINES_OF_THE_LARGEST_SHIP_BRIEF).isLessThanOrEqualTo(120);
        assertThatThrownBy(() -> briefs.requireWithinItsLength(BriefFixtures.largestShip("Fit the lamp.", buildInstructions(121 - brief.lines().count() + 1))))
                .isInstanceOf(Refusal.class).hasMessageContaining("would run to 121 lines, over the 120 a brief holds");
    }

    @Test
    void statesWhomAStepAfterTheMergeNeedsWhatADoneIsRefusedForAndTheExamplesOfTheRule() {
        assertThat(briefs.briefFor(BriefFixtures.shipWhereCi(true))).contains(
                "Each step opens with whom it needs, since EDI refuses the done otherwise: `Look (<reason>):` is for the captain's eyes, reason `signed in`,"
                        + " `looks`, `reads` or `own device`; `Word (<reason>):` is for the captain's authority, reason `server`, `credential`, `database`,"
                        + " `release`, `root`, `deletion` or `another team`, with `- Where: <the place the act changes>` and `- Undo: <how to take it back>` indented under"
                        + " it, which he reads before he says do it; and `Check:` is EDI's, and holds a command in a code span, ` -> `, and the answer"
                        + " that passes. A `Word` or a `Check` may end, before its checklist, with the one fact that shows it done, as in `` Met once:"
                        + " `merged https://forge.example.org/harbour/tides/pull/12`. ``, and EDI reads that fact itself at your done, at the merge and in every"
                        + " delivery round: it refuses a step that is already met, and ticks one that is met later with the fact as its evidence. The fact is one"
                        + " of these: " + StepFact.FORMS + ". A `Look` names none, since only the captain's own tick closes it, and EDI refuses a done that names one on it. Prove what you can before the done; a note with a `Look` lists what was proven, and how, under `## Proven before the merge`. A done is refused for an update, a choice, a story"
                        + " push, later work, a fixed answer under `Look`, more than 10 looks for the ticket, more than 2 asks for the captain's word, and an ask without its `Where:` and its `Undo:`.\n",
                "Each step stands on its own: four words or more outside code spans and links in a `Look` or a `Word`;",
                "no pointer such as \"above\", \"below\", \"earlier\", \"previous\", \"the following\", \"that directory\" or \"this directory\";",
                "An indented list under a step is that step's checklist, and what the captain should know but not do goes as bullets under"
                        + " `## Good to know after the merge`, which are never ticked.\n")
                .contains(StepExamples.asWritten());
    }

    @Test
    void listsTheOpenStepsOfOtherTasksOnItsWorkKeyOrInItsPlanSoTheWorkerDoesNotRepeatThem() {
        List<StepAfterLanding> open = List.of(new StepAfterLanding(new TaskId("hang-lamp"), 2, WrittenStep.unmarked("Restart the gateway.")),
                new StepAfterLanding(new TaskId("paint-lamp"), 1, new WrittenStep(StepKind.TEST, "Open the board page.", List.of("the round", "the card"))));

        assertThat(briefs.briefFor(BriefFixtures.shipWithOpenStepsBeside(open))).contains("These steps of other tasks"
                + " on `HRN-3` or in its plan are already open, and EDI refuses a step equal to one of them, so never repeat one:\n"
                + "- `step:hang-lamp:2` Restart the gateway.\n"
                + "- `step:paint-lamp:1` Test: Open the board page. (the round; the card)\n"
                + "Put any order the merge must keep under `## Merge order`");
        assertThat(briefs.briefFor(BriefFixtures.shipWhereCi(true))).doesNotContain("These steps of other tasks");
    }

    @Test
    void handsTheWalkThroughOfTheTicketToItsNextSliceToRewrite() {
        List<StepAfterLanding> stops = List.of(new StepAfterLanding(new TaskId("hang-lamp"), 2, new WrittenStep(StepKind.LOOK, "looks", "See the hook hold the lamp.", List.of())));

        assertThat(briefs.briefFor(BriefFixtures.shipWithTheWalkThroughToRewrite(stops))).contains("The captain walks `HRN-3` once, and your `Look` steps replace the stops"
                + " still open of its walk-through at the merge,", "name each one you leave out under `## Stops left out` as `` - `step:<task>:<number>`: <why> ``,"
                + " or EDI refuses the done:\n- `step:hang-lamp:2` Look (looks): See the hook hold the lamp.\nPut any order the merge must keep");
        assertThat(briefs.briefFor(BriefFixtures.shipWhereCi(true))).doesNotContain("The captain walks");
    }

    @Test
    void leavesTheOpenStepsBesideItOutOfTheBriefsLength() {
        List<StepAfterLanding> open = IntStream.rangeClosed(1, 200)
                .mapToObj(number -> new StepAfterLanding(new TaskId("hang-lamp"), number, WrittenStep.unmarked("Restart gateway " + number + ".")))
                .toList();

        assertThatCode(() -> briefs.requireWithinItsLength(BriefFixtures.shipWithOpenStepsBeside(open))).doesNotThrowAnyException();
    }

    @Test
    void asksForTheReasonTheNativeBuildWasSkippedInTheReportWhenNoMergeRequestCarriesIt() {
        String brief = briefs.briefFor(BriefFixtures.shipBuildingANativeImage(DeliveryMode.REPORT));

        assertThat(brief).contains("Otherwise `./mvnw -B verify` is the local evidence:"
                + " `/home/developer/.edi/data/tasks/fit-lamp/report.md` says the native build was not needed and why.\n\n"
                + "This work is delivered by its report")
                .doesNotContain("merge request body", "Leave the full build to CI");
    }

    @Test
    void tellsAScoutToPassItsBoardsDecisionCardWhenItArmsTheBoard() {
        String brief = briefs.briefFor(BriefFixtures.scout());

        assertThat(brief).contains("`edi board arm <board.html> --task fit-lamp --link <url> --questions <n>`",
                "A decision the board asks is a card you pass with `--card <card.json>`",
                "EDI raises the card on your task and binds it before the captain sees the board",
                "Check the board's interactive parts in the Lavish review page at its link, where the board is sandboxed and cannot read its own frames,"
                        + " not only by opening the file, where it can.");
        assertThat(briefs.briefFor(BriefFixtures.shipFollowing(null, "", false))).doesNotContain("edi board arm");
    }

    @Test
    void refusesABriefPastItsBudgetNamingItsLongestSection() {
        int specLinesWithinTheBudget = specLinesThatFillTheBudget();

        assertThatCode(() -> briefs.requireWithinItsLength(BriefFixtures.shipFollowing(null, buildInstructions(specLinesWithinTheBudget), false)))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> briefs.requireWithinItsLength(BriefFixtures.shipFollowing(null, buildInstructions(specLinesWithinTheBudget + 1), false)))
                .isInstanceOf(Refusal.class)
                .hasMessage("Counting the captain's intent as one line and leaving out any research plan and the steps already open, the brief would run to 121"
                        + " lines, over the 120 a brief holds; its longest section is Validation and delivery, at 21"
                        + " lines: shorten it, or point the worker to a file in the task directory.");
    }

    @Test
    void leavesTheResearchPlanItCarriesOutOfTheBriefsLength() {
        String longPlan = PLAN + "\n" + "2. Polish the brass.\n".repeat(200);

        assertThatCode(() -> briefs.requireWithinItsLength(BriefFixtures.shipFollowing(longPlan, "Keep the old bracket.", false))).doesNotThrowAnyException();
        assertThatThrownBy(() -> briefs.requireWithinItsLength(BriefFixtures.shipFollowing(longPlan, buildInstructions(200), false)))
                .isInstanceOf(Refusal.class).hasMessageContaining("its longest section is Spec, at 203 lines");
    }

    @Test
    void leavesTheCaptainsIntentOutOfTheBriefsLength() {
        String longIntent = "The captain's words, one per line.\n".repeat(400);

        assertThatCode(() -> briefs.requireWithinItsLength(BriefFixtures.largestShip(longIntent, "Rename Lamp to Lantern."))).doesNotThrowAnyException();
    }

    @Test
    void attributesLinesToTheTemplatesSectionsWhateverHeadingsTheSpecHolds() {
        String spec = "## Reporting\n\n" + buildInstructions(200);

        assertThatThrownBy(() -> briefs.requireWithinItsLength(BriefFixtures.shipFollowing(null, spec, false)))
                .isInstanceOf(Refusal.class).hasMessageContaining("its longest section is Spec, at 205 lines");
    }

    private static boolean isAShip(BriefFacts facts) {
        return facts.task().intake().kind() == TaskKind.SHIP;
    }

    private int specLinesThatFillTheBudget() {
        return 120 - (int) briefs.briefFor(BriefFixtures.shipFollowing(null, buildInstructions(1), false)).lines().count() + 1;
    }

    private static String buildInstructions(long lines) {
        return "Build instruction.\n".repeat((int) lines).strip();
    }
}
