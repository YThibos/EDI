package io.github.ythibos.edi.domain.validation;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.ReleaseLabels;
import io.github.ythibos.edi.domain.rule.Rule;

public record Finding(
        FindingSeverity severity,
        String file,
        Integer line,
        String description,
        FindingAction action,
        String rulesCommit,
        FindingKey raisedAgainAfter,
        FindingAnswer answer) {

    public Finding {
        Objects.requireNonNull(severity, "A finding has a severity.");
        Objects.requireNonNull(action, "A finding names its action: fix, ask-captain or note.");
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("A finding describes what it found.");
        }
        description = description.strip();
        file = file == null || file.isBlank() ? null : file.strip();
        if (line != null && (file == null || line < 1)) {
            throw new IllegalArgumentException("A finding's line is a line of its file, numbered from 1: " + line);
        }
        rulesCommit = rulesCommit == null || rulesCommit.isBlank() ? null : rulesCommit.strip();
        if (raisedAgainAfter != null && action != FindingAction.ASK_CAPTAIN) {
            throw new IllegalArgumentException("A finding raised again after its dismissal is the captain's to decide.");
        }
    }

    public static Finding raised(FindingSeverity severity, String file, Integer line, String description, FindingAction action) {
        return new Finding(severity, file, line, description, action, null, null, null);
    }

    public static Finding ofAFailedCheck(CommandEvidence failed) {
        return raised(FindingSeverity.ERROR, null, null, failed.command().check().words() + " " + failedHow(failed) + "; its output is in "
                + failed.log(), FindingAction.FIX);
    }

    public static Finding ofAStageThatCouldNotRun(StageName stage, String why) {
        return raised(FindingSeverity.ERROR, null, null, stage.word() + " could not run: " + why, FindingAction.NOTE);
    }

    public static Finding ofARefusal(StageName stage, String why) {
        return raised(FindingSeverity.ERROR, null, null, stage.word() + " was refused: " + why, FindingAction.NOTE);
    }

    public static Finding ofATargetAhead(String targetRef, String targetCommit) {
        return raised(FindingSeverity.ERROR, null, null, targetRef + " moved to " + targetCommit + ", which the head does not hold: merge it into the"
                + " branch with a merge commit, never a rebase, and validate again.", FindingAction.FIX);
    }

    public static Finding ofFailingChecks(MergeRequestAddress request, String head) {
        return raised(FindingSeverity.ERROR, null, null, "The checks of " + request + " fail at " + head + ": read their failed log with edi forge"
                + " failed-log, fix them with a commit on top, never by rewriting history, and validate again.", FindingAction.FIX);
    }

    public static Finding ofAConflictWithTheTarget(MergeRequestAddress request, String targetRef, String targetCommit) {
        return raised(FindingSeverity.ERROR, null, null, request + " conflicts with " + targetRef + " at " + targetCommit + ": merge it into the"
                + " branch with a merge commit, never a rebase, and validate again.", FindingAction.FIX);
    }

    public static Finding ofASkippedPipeline(MergeRequestAddress request, String head) {
        return raised(FindingSeverity.ERROR, null, null, "The pipeline of " + request + " was skipped at " + head + ", and the project does not count a"
                + " skipped pipeline as passed: add a commit on top that runs it, and validate again.", FindingAction.FIX);
    }

    public static Finding ofAMissingReleaseLabel(MergeRequestAddress request, ReleaseLabels missing) {
        return raised(FindingSeverity.ERROR, null, null, request + " carries none of the labels " + missing.inWords() + ", which its release needs one of:"
                + " validate again, which sets the one the delivery note names, or " + missing.byDefault() + ".", FindingAction.FIX);
    }

    public static Finding ofAWaitThatRanOut(StageName stage, Duration longestWait, String awaited) {
        return raised(FindingSeverity.ERROR, null, null, stage.word() + " waited longer than " + longestWait.toMinutes() + " minutes for " + awaited
                + ": see with edi forge request what holds it, settle that, and validate again.", FindingAction.FIX);
    }

    public static Finding ofARequestPutBackToDraft(MergeRequestAddress request) {
        return raised(FindingSeverity.INFO, null, null, request + " was put back to draft on the forge after it was ready for review, so it stays a draft"
                + " until a person marks it ready.", FindingAction.NOTE);
    }

    public Finding judgedAgainst(String rules) {
        return new Finding(severity, file, line, description, action, rules, raisedAgainAfter, answer);
    }

    public Finding raisedAgainAfter(FindingKey dismissal) {
        return new Finding(severity, file, line, description, FindingAction.ASK_CAPTAIN, rulesCommit, dismissal, answer);
    }

    public Finding answeredWith(FindingAnswer given, int number) {
        if (!callsForAction()) {
            throw new Refusal(Rule.VALIDATION_ANSWER, "Finding " + number + " is a note, which needs no answer.");
        }
        if (answer != null) {
            throw new Refusal(Rule.VALIDATION_ANSWER, "Finding " + number + " is answered already: " + answer.words() + ".");
        }
        if (given.isADismissal() && action == FindingAction.ASK_CAPTAIN) {
            throw new Refusal(Rule.VALIDATION_ANSWER, "Finding " + number + " is the captain's to decide, never yours to dismiss: raise it with"
                    + " edi status needs-decision.");
        }
        return new Finding(severity, file, line, description, action, rulesCommit, raisedAgainAfter, given);
    }

    public Optional<String> place() {
        return Optional.ofNullable(file).map(path -> line == null ? path : path + ":" + line);
    }

    public boolean callsForAction() {
        return action != FindingAction.NOTE;
    }

    public boolean awaitsItsFix() {
        return action == FindingAction.FIX && answer == null;
    }

    private static String failedHow(CommandEvidence failed) {
        return failed.isRecorded() ? "exited " + failed.exit() : "did not finish";
    }
}
