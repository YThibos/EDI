package io.github.ythibos.edi.domain.validation;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public record ReviewFindingsMessage(Validation validation) {

    public boolean isDue() {
        return !validation.review().findings().isEmpty();
    }

    public String text() {
        List<String> lines = new ArrayList<>();
        lines.add("My review of " + validation.id() + " at " + validation.head() + " raised " + findingsCounted() + ", judged against the"
                + " project's review rules at " + rulesCommit() + ".");
        lines.add("Fix each fix finding with a commit on top, never by rewriting history, and run edi validate again once they are fixed.");
        lines.add("Raise each ask-captain finding with edi status needs-decision --key and the key it names, the finding as its text: it is the"
                + " captain's to decide, never yours.");
        lines.add("A note needs no action.");
        for (int index = 0; index < findings().size(); index++) {
            lines.add(lineOf(index + 1, findings().get(index)));
        }
        return String.join("\n", lines);
    }

    private List<Finding> findings() {
        return validation.review().findings();
    }

    private String findingsCounted() {
        return findings().size() == 1 ? "1 finding" : findings().size() + " findings";
    }

    private String rulesCommit() {
        return findings().stream().map(Finding::rulesCommit).filter(Objects::nonNull).findFirst().orElse("no commit, as it keeps none");
    }

    private String lineOf(int number, Finding finding) {
        return number + ". [" + finding.severity().word() + ", " + finding.action().word() + decisionKeyOf(number, finding) + "] "
                + finding.place().map(place -> place + ": ").orElse("") + finding.description();
    }

    private String decisionKeyOf(int number, Finding finding) {
        return finding.action() == FindingAction.ASK_CAPTAIN ? ", key review-" + validation.id().value() + "-" + number : "";
    }
}
