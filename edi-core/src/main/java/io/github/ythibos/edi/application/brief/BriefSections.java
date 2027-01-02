package io.github.ythibos.edi.application.brief;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.delivery.AdditionsStatement;
import io.github.ythibos.edi.domain.delivery.AskedAct;
import io.github.ythibos.edi.domain.delivery.AsksOfTheCaptain;
import io.github.ythibos.edi.domain.delivery.CriteriaAccount;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.delivery.ReleaseLabels;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepFact;
import io.github.ythibos.edi.domain.delivery.StepKind;
import io.github.ythibos.edi.domain.delivery.StopsLeftOut;
import io.github.ythibos.edi.domain.mechanical.ExpectedChange;
import io.github.ythibos.edi.domain.project.DeliveryMode;
import io.github.ythibos.edi.domain.project.NativeImageInput;
import io.github.ythibos.edi.domain.project.ShipBriefRule;
import io.github.ythibos.edi.domain.task.TaskKind;

final class BriefSections {

    private static final String AI_FILES = "(`CLAUDE.md`, `AGENTS.md`, `.claude/`, skills)";
    private static final String PLAIN_WORDING = "Text bound for the project or its tracker, such as a commit, a merge request's title and body,"
            + " a story file or a decision record, never says \"captain\" or \"commander\" in any case, never uses the word \"brief\" or"
            + " \"briefs\", which names a worker's instructions, and never carries an internal decision or question code such as D103 or Q10 A:"
            + " write \"developer\" instead, say what the change does instead of naming a brief, and say a question and its answer in plain"
            + " words; the publish check refuses all three.";

    private static final String NOTHING_BEYOND_THE_ITEM = "- Nothing a person would see or use beyond the item, such as a command, an option, a"
            + " setting, a page, a wording or a default, is built before you ask it with `needs-decision` and it is answered: build the item"
            + " meanwhile without stopping, leave out an addition still unanswered at your done, and make every technical choice yourself.";

    private static final String WHAT_WAS_ADDED = "`## " + AdditionsStatement.HEADING + "` the single line `" + AdditionsStatement.NOTHING_ADDED_LINE
            + "` or one line `" + AdditionsStatement.ADDITION_FORM + "` per addition, naming the answered decision that allowed it";

    private static final String STEPS_SAY_WHOM_THEY_NEED = "Each step opens with whom it needs, since EDI refuses the done otherwise: `Look (<reason>):` is for the"
            + " captain's eyes, reason " + StepKind.LOOK.reasonsInWords() + "; `Word (<reason>):` is for the captain's authority, reason " + StepKind.WORD.reasonsInWords()
            + ", with `- " + AskedAct.WHERE + " <the place the act changes>` and `- " + AskedAct.UNDO + " <how to take it back>` indented under it, which he reads before he"
            + " says do it; and `Check:` is EDI's, and holds a command in a code span, ` -> `, and the answer that passes.";

    private static final String A_STEP_MAY_NAME_A_FACT = " A `Word` or a `Check` may end, before its checklist, with the one fact that shows it done, as in `` " + StepFact.MARKER
            + " `merged https://forge.example.org/harbour/tides/pull/12`. ``, and EDI reads that fact itself at your done, at the merge and in every delivery round:"
            + " it refuses a step that is already met, and ticks one that is met later with the fact as its evidence. The fact is one of these: "
            + StepFact.FORMS + ". A `Look` names none, since only the captain's own tick closes it, and EDI refuses a done that names one on it.";

    private static final String STEPS_STAND_ON_THEIR_OWN = "Each step stands on its own: four words or more outside code"
            + " spans and links in a `Look` or a `Word`; no pointer such as \"above\", \"below\", \"earlier\", \"previous\", \"the following\", \"that directory\" or"
            + " \"this directory\"; a document as a link that opens, never a bare `.md`, `.html`, `.pdf`, `.png`, `.txt` or `.json` path, and a folder or"
            + " file the act works on as a code span; a link into the note only to a heading it has; a file as a link that opens, a relative path for a"
            + " file of the repository and an absolute path for a file of the task directory, while any other path on the machine stays a code span the"
            + " captain copies as an address; and no step twice.\n"
            + "An indented list under a step is that step's checklist, and what the captain should know but not do goes as bullets under `## "
            + DeliveryNote.GOOD_TO_KNOW_HEADING + "`, which are never ticked.\n"
            + "These pass: \"Look (signed in): Open a ship's page as harbour master and see its berth state beside the ship's name.\";"
            + " \"Look (looks): See the notice's message and its contact line sit under the title, in Dutch and in French.\";"
            + " \"Word (server): Make the folder for the tide files on the test server and name it in the application's settings.\","
            + " with \"- Where: the data disk of the test server\" and \"- Undo: remove the folder and its line in the settings\" indented under it;"
            + " \"Check: `edi health` -> it names the worker user and a running service\";"
            + " \"Word (another team): Ask the harbour team to accept the tide table's request. Met once: `merged https://forge.example.org/harbour/tides/pull/12`.\","
            + " with \"- Where: the harbour team's tide project\" and \"- Undo: ask them to revert the request\" indented under it."
            + " These are refused: \"Word (server): Run `edi update` on each machine that runs EDI.\" (an update is never a step);"
            + " \"Look (signed in): Ask for a second berth and see the `409` answer.\" (a fixed answer is proven by a test);"
            + " \"Look (to be sure): Open the harbour page and see that it works.\" (not one of the reasons);"
            + " \"Word (another team): Decide the wording of the berth notice.\" (a choice is a decision, raised before the done);"
            + " \"Look (signed in): The next slice may now start on the tide table.\" (later work is a note);"
            + " \"Check: the harbour page shows the new berth\" (no command and no answer).";

    private BriefSections() {
    }

    static String intent(BriefFacts facts) {
        String notes = facts.task().notes();
        return notes.isBlank() ? "The task records no intent beyond its title: " + facts.task().intake().title() : notes;
    }

    static String spec(BriefFacts facts) {
        String spec = facts.dispatch().spec();
        if (facts.followsAPlan()) {
            return spec.isBlank() ? facts.plan() : facts.plan() + "\n\n" + spec;
        }
        return spec.isBlank() ? "No build instructions beyond the intent." : spec;
    }

    static String projectRules(BriefFacts facts) {
        List<String> rules = new ArrayList<>();
        rules.add("Read the project's `AGENTS.md` or `CLAUDE.md`, and the skills it names, before you change anything.");
        rules.add(aiScaffoldingRule(facts));
        if (isReadByAProjectsTeam(facts)) {
            rules.add(PLAIN_WORDING);
        }
        facts.project().shipBriefRules().forEach(rule -> rules.add(shipBriefRule(rule)));
        if (isAShip(facts)) {
            rules.add("Below version 1.0.0 nothing legacy lingers: no deprecation shims and no \"previously\" prose.");
            rules.add("No `-SNAPSHOT` version in any `pom.xml` the branch touches.");
        }
        if (isMechanical(facts)) {
            rules.addAll(mechanicalRules(facts.dispatch().expectedChange()));
        }
        String bullets = rules.stream().map(rule -> "- " + rule).collect(Collectors.joining("\n"));
        return facts.project().craftRules() ? bullets + "\n\n" + craftRulesBlock(facts) : bullets;
    }

    static String additions(BriefFacts facts) {
        return isAShip(facts) ? NOTHING_BEYOND_THE_ITEM : "";
    }

    static String largeBuilds(BriefFacts facts) {
        return facts.project().largeBuilds()
                ? "- Redirect a long build's output to a file and search the file, and kill only a process id you captured."
                : "";
    }

    static String delivery(BriefFacts facts) {
        if (!isAShip(facts)) {
            return "This is a scout: its deliverable is knowledge, so change no tracked file unless the spec asks for it.\n"
                    + "Write the report to `" + facts.reportPath() + "`; a report never authorises implementation.\n"
                    + researchBoard(facts);
        }
        String localChecks = localChecks(facts);
        return localChecks.isEmpty() ? shipDelivery(facts) : localChecks + "\n\n" + shipDelivery(facts);
    }

    static String definitionOfDone(BriefFacts facts) {
        String done = isAShip(facts) ? shipDone(facts) : scoutDone(facts);
        String timed = facts.asksForTheTimeWorked() ? done + "\n" + workedLine(facts) : done;
        if (isMechanical(facts)) {
            return timed + "\nEDI accepts the done only when the project's verify command, which EDI runs itself, passes and the change touches only the named files;"
                    + " otherwise it hands the task to an implementation worker.";
        }
        return timed;
    }

    private static boolean isAShip(BriefFacts facts) {
        return facts.task().intake().kind() == TaskKind.SHIP;
    }

    private static boolean isMechanical(BriefFacts facts) {
        return facts.dispatch().expectedChange() != null;
    }

    private static String researchBoard(BriefFacts facts) {
        return "A research board lives in the task directory and reaches the captain through `edi board arm <board.html> --task " + facts.task().id()
                + " --link <url> --questions <n>`, where the count leaves out its decision card.\n"
                + "A decision the board asks is a card you pass with `--card <card.json>`, never one you only draw: the card as `edi decision raise --help`"
                + " describes it, plus `question`, the `data-lavish-question` of its form, whose answer data is `{question, answer}` with the option's letter.\n"
                + "EDI raises the card on your task and binds it before the captain sees the board, so his choice there is his word for it.\n"
                + "Check the board's interactive parts in the Lavish review page at its link, where the board is sandboxed and cannot read its own frames,"
                + " not only by opening the file, where it can.";
    }

    private static String localChecks(BriefFacts facts) {
        if (ciCarriesTheFullBuild(facts)) {
            return fullBuildLeftToCi(facts);
        }
        return facts.project().buildsANativeImage() ? nativeBuildRule(facts) : "";
    }

    private static boolean ciCarriesTheFullBuild(BriefFacts facts) {
        return facts.delivery() == DeliveryMode.DRAFT_REVIEW && facts.project().ciRuns();
    }

    private static String fullBuildLeftToCi(BriefFacts facts) {
        return "Leave the full build to CI: locally, run the tests the change touches and the change's own end-to-end checks, and "
                + fullBuildsNotRunLocally(facts) + ".\n"
                + verificationLeftToEdi(facts)
                + "Validate early: run `edi validate` as soon as those checks pass, so CI starts on the merge request EDI publishes; its run on your"
                + " last commit is the full-build evidence.\n"
                + "Run a wider local build only to diagnose a CI failure.\n"
                + "Write the delivery note before you validate, since EDI puts it in the merge request's description: it names the targeted checks"
                + " run locally, and never says a step passed that was not run.";
    }

    private static String fullBuildsNotRunLocally(BriefFacts facts) {
        return facts.project().buildsANativeImage()
                ? "neither " + jvmVerificationOf(facts) + " nor `" + facts.project().nativeBuild() + "`"
                : "not " + jvmVerificationOf(facts);
    }

    private static String verificationLeftToEdi(BriefFacts facts) {
        return isMechanical(facts)
                ? "EDI runs " + jvmVerificationOf(facts) + " itself when it checks the done of this mechanical task, so you do not run it.\n"
                : "";
    }

    private static String nativeBuildRule(BriefFacts facts) {
        return "Run the local native build `" + facts.project().nativeBuild() + "` only when the change can reach the native image: it touches "
                + whatReachesTheNativeImage() + ".\n"
                + "Otherwise " + jvmEvidenceOf(facts) + " the local evidence: " + whereTheSkippedNativeBuildIsExplained(facts);
    }

    private static String whatReachesTheNativeImage() {
        List<String> inputs = Arrays.stream(NativeImageInput.values()).map(NativeImageInput::words).toList();
        return String.join(", ", inputs.subList(0, inputs.size() - 1)) + " or " + inputs.getLast();
    }

    private static String jvmEvidenceOf(BriefFacts facts) {
        return jvmVerificationOf(facts) + (facts.project().verify() == null ? " are" : " is");
    }

    private static String jvmVerificationOf(BriefFacts facts) {
        return facts.project().verify() == null ? "the JVM build and its tests" : "`" + facts.project().verify() + "`";
    }

    private static String whereTheSkippedNativeBuildIsExplained(BriefFacts facts) {
        return switch (facts.delivery()) {
            case DRAFT_REVIEW -> "the merge request body says the native build was not needed and why.";
            case LOCAL_BRANCH, LOCAL_APPLY, REPORT -> "`" + facts.reportPath() + "` says the native build was not needed and why.";
        };
    }

    private static String shipDelivery(BriefFacts facts) {
        return switch (facts.delivery()) {
            case DRAFT_REVIEW -> validatedByEdi(facts);
            case LOCAL_BRANCH -> "Commit on `" + facts.dispatch().branch() + "` and push nothing, because the project has no remote.\n"
                    + "When you report done, EDI fetches the branch into the captain's checkout by a ref-only fetch.";
            case LOCAL_APPLY -> "Commit on `" + facts.dispatch().branch() + "` and push nothing: "
                    + "EDI applies the change to the captain's checkout without committing it there.";
            case REPORT -> "This work is delivered by its report: commit nothing, push nothing, and leave the isolated copy as `origin/" + facts.base()
                    + "` holds it.\n"
                    + "Write each change you made and the check that verified it to `" + facts.reportPath() + "`.";
        };
    }

    private static boolean isReadByAProjectsTeam(BriefFacts facts) {
        return !facts.project().project().name().isEdiItself();
    }

    private static String aiScaffoldingRule(BriefFacts facts) {
        return switch (facts.project().aiScaffolding()) {
            case COMMITTED -> "AI and agent files " + AI_FILES + " are committed like any other file.";
            case LOCAL_ONLY -> "Never create or commit an AI or agent file " + AI_FILES + "; keep any such file out of every commit.";
            case ASK -> "Ask with `needs-decision` before you create or commit an AI or agent file " + AI_FILES + ".";
        };
    }

    private static String shipBriefRule(ShipBriefRule rule) {
        return switch (rule) {
            case DECISION_LOG_ADR -> "Record each architecture or design decision this change makes or changes in the project's decision log, following the log's own rules; "
                    + "a rule, preference or answer you were given is not a decision record.";
            case NO_EXPLANATORY_COMMENTS -> "Code carries no explanatory comments; the decision log carries the why.";
        };
    }

    private static List<String> mechanicalRules(ExpectedChange change) {
        return List.of(
                "This is a mechanical task: make exactly the change the spec states, and nothing else.",
                "Touch only these files: " + change.files().stream().map(file -> "`" + file + "`").collect(Collectors.joining(", ")) + ".",
                "Never edit a decision record, a migration, security configuration, or a test or its expected values.");
    }

    private static String craftRulesBlock(BriefFacts facts) {
        return "The craftsmanship rules below are acceptance criteria for this change:\n\n```text\n" + facts.craftRules().strip() + "\n```";
    }

    private static String validatedByEdi(BriefFacts facts) {
        return "Commit on `" + facts.dispatch().branch() + "`, then validate and deliver through EDI's own validation from the isolated copy:\n\n"
                + "```sh\nedi validate\n```\n\n"
                + catchingUpWithTheBase(facts) + "\n"
                + "EDI validates the head you committed against the intent it wrote from the Captain's intent and Spec sections above"
                + craftRulesFollowing(facts) + ", which it rewrites when the task is noted: a reviewer reads the change, Verify runs the project's checks,"
                + " and EDI then pushes that head and opens the merge request as a draft, with a title and description it composes from the task's record"
                + " and your delivery note.\n"
                + "Never push the branch or open, edit or mark the merge request yourself: EDI publishes only a head it validated,"
                + " and marks the request ready for review once " + whenEdiMarksItReady(facts) + ".\n" + releaseLabelOf(facts) + screenshotsOf(facts)
                + "Each finding that needs you arrives as one inbox message that says how to answer it: fix a fix finding with a commit on top and answer"
                + " it with `edi validation answer <stage> --fixed <numbers>`, or dismiss one you judge wrong with `--dismiss <numbers> --why \"<reason>\"`;"
                + " raise an ask-captain finding with `edi status needs-decision --key <its key>` and stop; then run `edi validate` again.\n"
                + "A message also tells you when the target moved, when a check fails on the request and when the validation passed;"
                + " `edi validation status " + facts.task().id() + "` shows where it stands.";
    }

    private static String catchingUpWithTheBase(BriefFacts facts) {
        String base = "origin/" + facts.base();
        return "Before each validation, fetch, and when the branch is behind `" + base + "` run `git merge --no-ff -m \"" + facts.dispatch().branch().workKey()
                + " Merge " + base + " into " + facts.dispatch().branch() + "\" " + base + "`; never rebase.";
    }

    private static String craftRulesFollowing(BriefFacts facts) {
        return facts.project().craftRules() ? ", followed by the craftsmanship rules block, verbatim" : "";
    }

    private static String whenEdiMarksItReady(BriefFacts facts) {
        return facts.project().ciRuns() ? "its checks pass at the head EDI published" : "its validation passes";
    }

    private static String releaseLabelOf(BriefFacts facts) {
        return facts.project().labelsForItsRelease().map(BriefSections::choosingAmong).orElse("");
    }

    private static String choosingAmong(ReleaseLabels labels) {
        return "The project releases by label, so the request carries one of " + labels.inWords() + ": name the one this change needs on a line `"
                + ReleaseLabels.LINE_IN_THE_NOTE + " <label>` of its own in your delivery note, or EDI sets " + labels.byDefault() + ".\n";
    }

    private static String screenshotsOf(BriefFacts facts) {
        return Optional.ofNullable(facts.project().forge()).map(BriefSections::showingTheChangeOn).orElse("");
    }

    private static String showingTheChangeOn(RegisteredForge forge) {
        return "When a person can see the change, such as a page or a message, look at it in the headless browser `EDI_BROWSER` names, with invented data only,"
                + " and once EDI has published the request put screenshots of it there as a comment, with `" + commentingWithAPictureOn(forge.kind()) + "`,"
                + " but only while `" + namingTheAccountOn(forge.repository()) + "` names `" + forge.account() + "`, the project's account: under any other, keep them in"
                + " the task directory, switch no account and say so in the delivery note, as you say there what was not looked at where no browser starts.\n";
    }

    private static String commentingWithAPictureOn(ForgeKind forge) {
        return switch (forge) {
            case GITHUB -> "gh pr comment <url> --attach <file>";
            case GITLAB -> "glab mr note create <number> --resolvable=false --attach <file> < /dev/null";
        };
    }

    private static String namingTheAccountOn(ForgeRepository repository) {
        return switch (repository.kind()) {
            case GITHUB -> "gh auth status --active --hostname " + repository.host();
            case GITLAB -> "glab api user --hostname " + repository.host();
        };
    }

    private static String shipDone(BriefFacts facts) {
        return switch (facts.delivery()) {
            case DRAFT_REVIEW -> "Your last validation passed at your last commit and EDI marked its merge request ready for review, and `" + facts.reportPath()
                    + "` holds a short delivery note.\n"
                    + "In that note, put the steps that remain after the merge under `## " + DeliveryNote.AFTER_THE_MERGE_HEADING
                    + "`, one numbered step per line, or the single line `" + DeliveryNote.NO_STEPS_LINE + "` when there is none, and under "
                    + WHAT_WAS_ADDED + "; EDI refuses a done without either section, and lists each `Look` and `Word` to the captain when the merge is recorded."
                    + accountOfTheCriteria(facts) + "\n"
                    + STEPS_SAY_WHOM_THEY_NEED + A_STEP_MAY_NAME_A_FACT + whatADoneIsRefusedFor(facts) + STEPS_STAND_ON_THEIR_OWN + "\n"
                    + walkThroughToRewrite(facts) + openStepsBeside(facts)
                    + "Put any order the merge must keep under `## Merge order`; the sitrep page shows it with the review.\n"
                    + "Then run `edi status done -- <the merge request's full URL>`.\n"
                    + "EDI accepts it only when the merge request from `" + facts.dispatch().branch() + "` to `" + facts.base()
                    + "` is open, as a draft or ready for review, or merged, at your last commit, while no validation of it runs, "
                    + "and the branch adds no `-SNAPSHOT` version.";
            case LOCAL_BRANCH, LOCAL_APPLY -> "Your last commit is on `" + facts.dispatch().branch() + "`, the project's tests pass, and `"
                    + facts.reportPath() + "` holds a short delivery note that puts under " + WHAT_WAS_ADDED + ", or EDI refuses the done." + accountOfTheCriteria(facts) + "\n"
                    + "Then run `edi status done -- <the head commit>`.";
            case REPORT -> "`" + facts.reportPath() + "` records each change and the check that verified it, and under " + WHAT_WAS_ADDED + "." + accountOfTheCriteria(facts) + "\n"
                    + "Then run `edi status done -- <a one-line summary>`.\n"
                    + "EDI accepts it only when the report exists and the copy holds no commit or change beyond `origin/" + facts.base()
                    + "`, and then retires the task.";
        };
    }

    private static String accountOfTheCriteria(BriefFacts facts) {
        if (facts.criteria().isEmpty()) {
            return "";
        }
        return " The item numbers its acceptance criteria 1 to " + facts.criteria().numbers().getLast() + ", so the note also puts under `## " + CriteriaAccount.HEADING
                + "` one line for each: `" + CriteriaAccount.SHOWN_FORM + "`, or `" + CriteriaAccount.NOT_MET_FORM + "`; EDI refuses a done that leaves a number"
                + " out, and puts each criterion not met to the captain as a question with the delivery.";
    }

    private static String whatADoneIsRefusedFor(BriefFacts facts) {
        return " Prove what you can before the done; a note with a `Look` lists what was proven, and how, under `## " + DeliveryNote.PROVEN_HEADING + "`."
                + " A done is refused for an update, a choice, a story push, later work, a fixed answer under `Look`, more than "
                + facts.walkThrough().stops() + " looks for the ticket, more than " + AsksOfTheCaptain.MOST_WORDS + " asks for the captain's word, and an ask without its `"
                + AskedAct.WHERE + "` and its `" + AskedAct.UNDO + "`.\n";
    }

    private static String walkThroughToRewrite(BriefFacts facts) {
        if (facts.openStops().isEmpty()) {
            return "";
        }
        return "The captain walks `" + facts.dispatch().branch().workKey() + "` once, and your `Look` steps replace the stops still open of its walk-through at the"
                + " merge, so write it for the ticket as your change leaves it: repeat word for word, as a `Look`, each stop that still needs his eyes, and name each one"
                + " you leave out under `## " + StopsLeftOut.HEADING + "` as `` " + StopsLeftOut.FORM + " ``, or EDI refuses the done:\n" + listed(facts.openStops());
    }

    private static String openStepsBeside(BriefFacts facts) {
        if (facts.openStepsBeside().isEmpty()) {
            return "";
        }
        return "These steps of other tasks on `" + facts.dispatch().branch().workKey()
                + "` or in its plan are already open, and EDI refuses a step equal to one of them, so never repeat one:\n"
                + listed(facts.openStepsBeside());
    }

    private static String listed(List<StepAfterLanding> steps) {
        return steps.stream().map(step -> "- `" + step.call() + "` " + step.wording() + "\n").collect(Collectors.joining());
    }

    private static String scoutDone(BriefFacts facts) {
        return "The report at `" + facts.reportPath() + "` is self-contained: one sentence per line, United Kingdom English, plain dashes,"
                + " and evidence as commands and file references.\n"
                + "Then run `edi status done -- <a one-line summary>`.";
    }

    private static String workedLine(BriefFacts facts) {
        return "Before you report done, end `" + facts.reportPath() + "` with the line `worked: <start> -> <end> = <H>h<MM>m`, the local times"
                + " you started and finished written as `YYYY-MM-DDTHH:MM`.";
    }
}
