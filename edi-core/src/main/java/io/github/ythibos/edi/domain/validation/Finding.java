package io.github.ythibos.edi.domain.validation;

import java.util.Objects;
import java.util.Optional;

public record Finding(FindingSeverity severity, String file, Integer line, String description, FindingAction action, String rulesCommit) {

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
    }

    public static Finding raised(FindingSeverity severity, String file, Integer line, String description, FindingAction action) {
        return new Finding(severity, file, line, description, action, null);
    }

    public static Finding ofAFailedCheck(CommandEvidence failed) {
        return raised(FindingSeverity.ERROR, null, null, failed.command().check().words() + " " + failedHow(failed) + "; its output is in "
                + failed.log(), FindingAction.FIX);
    }

    public static Finding ofAStageThatCouldNotRun(StageName stage, String why) {
        return raised(FindingSeverity.ERROR, null, null, stage.word() + " could not run: " + why, FindingAction.NOTE);
    }

    public Optional<String> place() {
        return Optional.ofNullable(file).map(path -> line == null ? path : path + ":" + line);
    }

    public boolean callsForAction() {
        return action != FindingAction.NOTE;
    }

    private static String failedHow(CommandEvidence failed) {
        return failed.isRecorded() ? "exited " + failed.exit() : "did not finish";
    }
}
