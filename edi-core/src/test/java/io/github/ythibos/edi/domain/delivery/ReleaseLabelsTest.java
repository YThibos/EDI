package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.domain.Refusal;

class ReleaseLabelsTest {

    private static final ReleaseLabels LABELS = new ReleaseLabels(List.of("release::patch", "release::minor"), "release::patch");

    @ParameterizedTest
    @ValueSource(strings = {"Release label: release::minor", "- release label:  `release::minor` ", "The lamp.\n\n* Release label: release::minor\n"})
    void takesTheLabelTheNoteNamesOnALineOfItsOwn(String note) {
        assertThat(LABELS.chosenBy(note)).isEqualTo("release::minor");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "The lamp.", "Release label:  ", "The release label: release::minor is not on a line of its own.", "```\nRelease label: release::minor\n```"})
    void takesTheDefaultWhereTheNoteNamesNone(String note) {
        assertThat(LABELS.chosenBy(note)).isEqualTo("release::patch");
    }

    @Test
    void refusesALabelThatIsNoneOfTheProjects() {
        assertThatThrownBy(() -> LABELS.chosenBy("Release label: release::huge")).isInstanceOf(Refusal.class)
                .hasMessageContaining("release::huge, which is none of release::patch, release::minor");
    }

    @Test
    void refusesADefaultThatIsNoneOfTheLabelsAndALabelTheForgesToolsWouldSplit() {
        assertThatIllegalArgumentException().isThrownBy(() -> new ReleaseLabels(List.of("release::patch"), "release::minor"));
        assertThatIllegalArgumentException().isThrownBy(() -> new ReleaseLabels(List.of("release::patch"), null));
        assertThatIllegalArgumentException().isThrownBy(() -> new ReleaseLabels(List.of("patch,minor"), "patch,minor"));
        assertThatIllegalArgumentException().isThrownBy(() -> new ReleaseLabels(List.of(" "), " "));
    }
}
