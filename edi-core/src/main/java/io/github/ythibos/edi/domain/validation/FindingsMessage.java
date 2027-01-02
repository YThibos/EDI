package io.github.ythibos.edi.domain.validation;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public record FindingsMessage(Validation validation, StageName stage) {

    public boolean isDue() {
        return stage.isAnsweredByTheWorker() && findings().stream().anyMatch(keyed -> keyed.finding().callsForAction());
    }

    public String text() {
        List<String> lines = new ArrayList<>();
        lines.add(opening());
        lines.add("Fix each fix finding with a commit on top, never by rewriting history, then answer it with edi validation answer " + stage.word()
                + " --fixed and its numbers.");
        lines.add("A repair starts with the test that fails without it, or its commit message says why no test can show it.");
        lines.add("Name in the repair's commit message the other places that hold the same rule, and for each whether you changed or checked it.");
        lines.add("A fix finding you judge wrong you may dismiss with edi validation answer " + stage.word() + " --dismiss and its numbers, and"
                + " --why with your reason: the next review round reads it, and a finding it raises again goes to the captain.");
        lines.add("Raise each ask-captain finding with edi status needs-decision --key and the key it names, the finding as its text: it is the"
                + " captain's to decide, never yours.");
        lines.add("A note needs no action.");
        lines.add("Run edi validate again once every fix finding is answered.");
        findings().forEach(keyed -> lines.add(lineOf(keyed)));
        return String.join("\n", lines);
    }

    private List<KeyedFinding> findings() {
        return validation.stage(stage).map(raised -> raised.keyedFindingsOf(validation.id())).orElse(List.of());
    }

    private String opening() {
        String raised = " at " + validation.head() + " raised " + findingsCounted() + ", numbered as you answer them";
        if (stage == StageName.REVIEW) {
            return "My review of " + validation.id() + raised + ", judged against the project's review rules at " + rulesCommit() + ".";
        }
        return stage.word() + " of " + validation.id() + raised + ".";
    }

    private String findingsCounted() {
        return findings().size() == 1 ? "1 finding" : findings().size() + " findings";
    }

    private String rulesCommit() {
        return findings().stream().map(keyed -> keyed.finding().rulesCommit()).filter(Objects::nonNull).findFirst()
                .orElse("no commit, as it keeps none");
    }

    private static String lineOf(KeyedFinding keyed) {
        Finding finding = keyed.finding();
        return keyed.key().number() + ". [" + finding.severity().word() + ", " + finding.action().word() + decisionKeyOf(keyed)
                + raisedAgainOf(finding) + "] " + finding.place().map(place -> place + ": ").orElse("") + finding.description();
    }

    private static String decisionKeyOf(KeyedFinding keyed) {
        return keyed.finding().action() == FindingAction.ASK_CAPTAIN ? ", key " + keyed.key().text() : "";
    }

    private static String raisedAgainOf(Finding finding) {
        return finding.raisedAgainAfter() == null ? "" : ", raised again after you dismissed " + finding.raisedAgainAfter().text();
    }
}
