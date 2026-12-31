package io.github.ythibos.edi.web.publish;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.publish.CheckedTerms;
import io.github.ythibos.edi.application.publish.CheckedTerms.CheckedProject;
import io.github.ythibos.edi.domain.project.ProjectName;

class CheckedTermsTextTest {

    private final CheckedTermsText text = new CheckedTermsText();

    @Test
    void countsTheTermsOfEachProjectAndSaysWhichProjectsPushesAreRefused() {
        assertThat(text.text(new CheckedTerms(List.of(
                new CheckedProject(new ProjectName("harness"), 12, null),
                new CheckedProject(new ProjectName("tool"), 1, null),
                new CheckedProject(new ProjectName("service"), 0, "The deny-list crew is missing."))))).isEqualTo("""
                Deny-list terms each project's pushes are checked against:
                  harness  12 terms
                  tool     1 term
                  service  every push refused: The deny-list crew is missing.
                """);
    }

    @Test
    void saysSoWhenNoProjectIsRegistered() {
        assertThat(text.text(new CheckedTerms(List.of()))).isEqualTo("No project is registered, so no push is checked against a deny-list.\n");
    }
}
