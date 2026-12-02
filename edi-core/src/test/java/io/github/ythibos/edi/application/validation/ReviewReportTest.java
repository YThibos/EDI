package io.github.ythibos.edi.application.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.validation.Finding;
import io.github.ythibos.edi.domain.validation.FindingAction;
import io.github.ythibos.edi.domain.validation.FindingSeverity;
import tools.jackson.databind.json.JsonMapper;

class ReviewReportTest {

    private static final JsonMapper JSON = new JsonMapper();

    @Test
    void readsEachFindingWithItsPlaceWhereItHasOne() {
        assertThat(ReviewReport.findingsIn("""
                {"findings": [
                  {"severity": "error", "file": "src/Lamp.java", "line": 12, "description": "An explanatory comment.", "action": "fix"},
                  {"severity": "info", "description": "The intent leaves the colour open.", "action": "note"}
                ]}""", JSON)).containsExactly(
                Finding.raised(FindingSeverity.ERROR, "src/Lamp.java", 12, "An explanatory comment.", FindingAction.FIX),
                Finding.raised(FindingSeverity.INFO, null, null, "The intent leaves the colour open.", FindingAction.NOTE));
        assertThat(ReviewReport.findingsIn("{\"findings\": []}", JSON)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            not json                                                                                    | the report is not JSON
            []                                                                                          | the report is a JSON object with a findings array
            {"findings": [], "verdict": "pass"}                                                         | verdict is not a field of a report
            {"findings": {}}                                                                            | findings is an array of findings
            {"findings": ["dim"]}                                                                       | findings[0] is an object
            {"findings": [{"severity": "error", "description": "Dim.", "action": "fix", "fix": "x"}]}   | findings[0].fix is not a field of a finding
            {"findings": [{"description": "Dim.", "action": "fix"}]}                                    | findings[0].severity is required
            {"findings": [{"severity": "fatal", "description": "Dim.", "action": "fix"}]}               | findings[0].severity is error, warning or info, not fatal
            {"findings": [{"severity": "error", "description": " ", "action": "fix"}]}                  | findings[0].description is required
            {"findings": [{"severity": "error", "description": "Dim.", "action": "ignore"}]}            | findings[0].action is fix, ask-captain or note, not ignore
            {"findings": [{"severity": "error", "description": 7, "action": "fix"}]}                    | findings[0].description is text, not 7
            {"findings": [{"severity": "error", "file": "a", "line": 0, "description": "D", "action": "fix"}]}  | findings[0].line is a line number from 1, not 0
            {"findings": [{"severity": "error", "line": 3, "description": "D", "action": "fix"}]}       | findings[0].line is a line of the finding's file
            """)
    void refusesAReportNamingTheFieldItRefused(String report, String refusal) {
        assertThatThrownBy(() -> ReviewReport.findingsIn(report, JSON))
                .isInstanceOf(Refusal.class)
                .hasMessageStartingWith("The review report is refused: ")
                .hasMessageContaining(refusal)
                .extracting(refused -> ((Refusal) refused).rule()).isEqualTo(Rule.REVIEW_REPORT);
    }
}
