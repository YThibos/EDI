package io.github.ythibos.edi.application.validation;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.FindingAction;
import io.github.ythibos.edi.domain.validation.FindingKey;
import io.github.ythibos.edi.domain.validation.FindingSeverity;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

final class ReviewReport {

    private static final String FINDINGS = "findings";
    private static final String SEVERITY = "severity";
    private static final String FILE = "file";
    private static final String LINE = "line";
    private static final String DESCRIPTION = "description";
    private static final String ACTION = "action";
    private static final String RAISED_AGAIN = "raisedAgain";
    private static final Set<String> FIELDS_OF_A_FINDING = Set.of(SEVERITY, FILE, LINE, DESCRIPTION, ACTION, RAISED_AGAIN);

    private ReviewReport() {
    }

    static List<Finding> findingsIn(String report, JsonMapper json) {
        JsonNode findings = findingsArrayOf(parsed(report, json));
        List<Finding> read = new ArrayList<>();
        for (int index = 0; index < findings.size(); index++) {
            read.add(findingAt(findings.get(index), FINDINGS + "[" + index + "]"));
        }
        return List.copyOf(read);
    }

    private static JsonNode parsed(String report, JsonMapper json) {
        try {
            return json.readTree(report == null ? "" : report);
        } catch (JacksonException unreadable) {
            throw refused("the report is not JSON: " + unreadable.getOriginalMessage());
        }
    }

    private static JsonNode findingsArrayOf(JsonNode report) {
        if (report == null || !report.isObject()) {
            throw refused("the report is a JSON object with a findings array, such as {\"findings\": []}.");
        }
        report.propertyNames().stream().filter(field -> !field.equals(FINDINGS)).findFirst().ifPresent(field -> {
            throw refused(field + " is not a field of a report; a report holds findings alone.");
        });
        JsonNode findings = report.get(FINDINGS);
        if (findings == null || !findings.isArray()) {
            throw refused(FINDINGS + " is an array of findings, empty when the review found nothing.");
        }
        return findings;
    }

    private static Finding findingAt(JsonNode finding, String path) {
        if (!finding.isObject()) {
            throw refused(path + " is an object with a severity, a description and an action.");
        }
        requireKnownFields(finding, path);
        String file = optionalText(finding, FILE, path);
        Integer line = lineOf(finding, file, path);
        Finding raised = Finding.raised(severityOf(finding, path), file, line, descriptionOf(finding, path), actionOf(finding, path));
        return raisedAgainAfterOf(finding, path).map(raised::raisedAgainAfter).orElse(raised);
    }

    private static void requireKnownFields(JsonNode finding, String path) {
        finding.propertyNames().stream().filter(field -> !FIELDS_OF_A_FINDING.contains(field)).findFirst().ifPresent(field -> {
            throw refused(path + "." + field + " is not a field of a finding, which holds a severity, a file, a line, a description, an action and"
                    + " the dismissal it raises again.");
        });
    }

    private static FindingSeverity severityOf(JsonNode finding, String path) {
        String severity = requiredText(finding, SEVERITY, path);
        try {
            return FindingSeverity.named(severity);
        } catch (IllegalArgumentException unknown) {
            throw refused(path + "." + SEVERITY + " is error, warning or info, not " + severity + ".");
        }
    }

    private static String descriptionOf(JsonNode finding, String path) {
        return requiredText(finding, DESCRIPTION, path);
    }

    private static FindingAction actionOf(JsonNode finding, String path) {
        String action = requiredText(finding, ACTION, path);
        try {
            return FindingAction.named(action);
        } catch (IllegalArgumentException unknown) {
            throw refused(path + "." + ACTION + " is fix, ask-captain or note, not " + action + ".");
        }
    }

    private static Optional<FindingKey> raisedAgainAfterOf(JsonNode finding, String path) {
        String key = optionalText(finding, RAISED_AGAIN, path);
        if (key == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(FindingKey.parse(key));
        } catch (IllegalArgumentException malformed) {
            throw refused(path + "." + RAISED_AGAIN + " is the key of a dismissed finding, such as review-12-3, not " + key + ".");
        }
    }

    private static Integer lineOf(JsonNode finding, String file, String path) {
        JsonNode line = finding.get(LINE);
        if (line == null || line.isNull()) {
            return null;
        }
        if (!line.isIntegralNumber() || !line.canConvertToInt() || line.intValue() < 1) {
            throw refused(path + "." + LINE + " is a line number from 1, not " + line + ".");
        }
        if (file == null) {
            throw refused(path + "." + LINE + " is a line of the finding's file, so the finding names its file.");
        }
        return line.intValue();
    }

    private static String requiredText(JsonNode finding, String field, String path) {
        String text = optionalText(finding, field, path);
        if (text == null) {
            throw refused(path + "." + field + " is required.");
        }
        return text;
    }

    private static String optionalText(JsonNode finding, String field, String path) {
        JsonNode value = finding.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isString()) {
            throw refused(path + "." + field + " is text, not " + value + ".");
        }
        return value.asString().isBlank() ? null : value.asString();
    }

    private static Refusal refused(String why) {
        return new Refusal(Rule.REVIEW_REPORT, "The review report is refused: " + why);
    }
}
