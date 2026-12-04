package io.github.ythibos.edi.domain.validation;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public record RequestDescription(Optional<AcceptanceCriteria> acceptanceCriteria, Validation verified, Optional<String> deliveryNote) {

    private static final String SECTION_BREAK = "\n\n";

    public RequestDescription {
        Objects.requireNonNull(acceptanceCriteria, "A description holds the acceptance criteria, or says it holds none.");
        Objects.requireNonNull(verified, "A description holds the evidence of the validation it publishes.");
        deliveryNote = deliveryNote.map(String::strip).filter(note -> !note.isEmpty());
    }

    public String text() {
        List<String> sections = new ArrayList<>();
        acceptanceCriteria.ifPresent(criteria -> sections.add(section("Acceptance criteria", criteria.text())));
        sections.add(section("Verification", verification()));
        deliveryNote.ifPresent(note -> sections.add(section("Delivery note", note)));
        return String.join(SECTION_BREAK, sections);
    }

    private static String section(String heading, String body) {
        return "## " + heading + SECTION_BREAK + body;
    }

    private String verification() {
        List<String> lines = new ArrayList<>();
        lines.add("Verify ran these checks on " + verified.head() + ":");
        lines.add("");
        verified.verify().evidence().forEach(evidence -> lines.add("- " + evidence.command().check().words() + ", `"
                + evidence.command().commandLine() + "`: " + resultOf(evidence)));
        return String.join("\n", lines);
    }

    private static String resultOf(CommandEvidence evidence) {
        if (evidence.passed()) {
            return "passed in " + evidence.durationInWords();
        }
        return evidence.isRecorded() ? "exited " + evidence.exit() + " after " + evidence.durationInWords() : "did not finish";
    }
}
