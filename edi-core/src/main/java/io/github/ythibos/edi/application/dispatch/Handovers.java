package io.github.ythibos.edi.application.dispatch;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersCopies;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.application.brief.BriefFacts;
import io.github.ythibos.edi.application.delivery.RunsOfRecord;
import io.github.ythibos.edi.domain.landing.BranchCommit;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.RunOfRecord;
import io.github.ythibos.edi.domain.worker.Worker;

@Component
public class Handovers {

    private static final List<String> CARRYING_ON = List.of(
            "## Carrying on",
            "",
            "Run `edi inbox` first, then read the brief.",
            "Compare the commits and the uncommitted changes with the plan before you change anything.",
            "Carry on from the first step that is not done: keep the committed work, and finish or deliberately undo the uncommitted changes.",
            "Report `working` with the step you take over at.");

    private final Git git;
    private final WorkersCopies copies;
    private final ResumeNotes resumeNotes;
    private final RunsOfRecord runsOfRecord;
    private final ResearchBeforeImplementation research;
    private final TransactionTemplate transaction;

    public Handovers(Git git, WorkersCopies copies, ResumeNotes resumeNotes, RunsOfRecord runsOfRecord, ResearchBeforeImplementation research,
            TransactionTemplate transaction) {
        this.git = git;
        this.copies = copies;
        this.resumeNotes = resumeNotes;
        this.runsOfRecord = runsOfRecord;
        this.research = research;
        this.transaction = transaction;
    }

    public String handoverFor(BriefFacts fresh, Worker earlier, Path brief, String because) {
        TaskId task = fresh.task().id();
        return Stream.of(opening(fresh, earlier, because), theBranch(fresh), theRunOfRecord(task), thePlan(task, brief), whereItStood(earlier), CARRYING_ON)
                .flatMap(List::stream)
                .collect(Collectors.joining("\n", "", "\n"));
    }

    private static List<String> opening(BriefFacts fresh, Worker earlier, String because) {
        return List.of("# Handover of " + fresh.task().id(), "",
                fresh.worker() + " takes over from " + earlier.id() + " in the same isolated copy, because " + because + ".",
                "Nothing of that conversation carries over: this handover, the brief and the copy are what you start from.", "");
    }

    private List<String> theBranch(BriefFacts fresh) {
        WorkersCopy copy = fresh.copy();
        String baseRef = "origin/" + fresh.base();
        List<String> lines = new ArrayList<>(List.of("## The branch", "",
                "Your copy " + fresh.worktree() + " is on " + fresh.dispatch().branch() + " at " + resumeNotes.headOf(copy) + ".", ""));
        lines.addAll(listed("Commits beyond " + baseRef + ", oldest first:", "No commits beyond " + baseRef + " yet.", commitsBeyond(copy, baseRef)));
        lines.addAll(listed("Uncommitted changes:", "No uncommitted changes.", uncommittedIn(copy)));
        return lines;
    }

    private static List<String> listed(String heading, String whenNone, List<String> items) {
        if (items.isEmpty()) {
            return List.of(whenNone, "");
        }
        List<String> lines = new ArrayList<>(List.of(heading, ""));
        items.forEach(item -> lines.add("- " + item));
        lines.add("");
        return lines;
    }

    private List<String> commitsBeyond(WorkersCopy copy, String baseRef) {
        try {
            return git.commitsBeyond(copy.projectClone(), baseRef, copies.headOf(copy)).stream().map(Handovers::commitLine).toList();
        } catch (ProgramFailure unreadable) {
            return List.of("They could not be read; run `git log " + baseRef + "..HEAD`.");
        }
    }

    private static String commitLine(BranchCommit commit) {
        return commit.shortId() + " " + commit.subject();
    }

    private List<String> uncommittedIn(WorkersCopy copy) {
        try {
            return copies.uncommittedWorkIn(copy, copies.headOf(copy)).paths();
        } catch (ProgramFailure unreadable) {
            return List.of("They could not be read; run `git status`.");
        }
    }

    private List<String> theRunOfRecord(TaskId task) {
        Optional<RunOfRecord> run = transaction.execute(_ -> runsOfRecord.latestOf(task));
        return List.of("## " + run.map(RunOfRecord::headingInTheHandover).orElse("The pipeline"), "",
                run.map(RunOfRecord::inTheHandover).orElse("No pipeline run is recorded for the task yet."), "");
    }

    private List<String> thePlan(TaskId task, Path brief) {
        List<String> lines = new ArrayList<>(List.of("## The plan", "", "The brief: " + brief + "."));
        research.planReportFor(task).ifPresent(report -> lines.add("The scout's plan, which the brief carries verbatim: " + report + "."));
        lines.add("");
        return lines;
    }

    private List<String> whereItStood(Worker earlier) {
        return List.of("## Where " + earlier.id() + " stood", "",
                "Its last status, in its own words:", "", "```text", ResumeNotes.statusOf(earlier), "```", "",
                "Answered since the task started: " + resumeNotes.answeredFor(earlier.id().task()) + ".", "");
    }
}
