package io.github.ythibos.edi.application.fleet;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.delivery.NoteHeading;

class NoteHeadingsTest {

    @Test
    void readsEachHeadingAsTheTextItShowsWithoutItsMarkup() {
        String note = "# Evidence from [the _first_ run](https://ci.example.org/7)\n\n## The *quick* build ##\n\n## The `snake_case` lamp\n\n"
                + "## Changes to _config.yml\n\n## \\_raw\\_\n\n## Press <kbd>Ctrl</kbd> twice\n";

        assertThat(NoteHeadings.of(note)).containsExactly(
                new NoteHeading("Evidence from the first run", "evidence-from-the-first-run"),
                new NoteHeading("The quick build", "the-quick-build"),
                new NoteHeading("The snake_case lamp", "the-snake_case-lamp"),
                new NoteHeading("Changes to _config.yml", "changes-to-_configyml"),
                new NoteHeading("_raw_", "_raw_"),
                new NoteHeading("Press Ctrl twice", "press-ctrl-twice"));
    }

    @Test
    void anchorsEveryKindOfHeadingAndNumbersRepeatsInTheOrderOfTheNote() {
        String note = "# Evidence\n\nEvidence\n--------\n\n   ## Evidence\n\n> ## Evidence\n\n- ## Evidence\n\n```\n# not a heading\n```\n";

        assertThat(NoteHeadings.of(note)).extracting(NoteHeading::anchor)
                .containsExactly("evidence", "evidence-1", "evidence-2", "evidence-3", "evidence-4");
    }
}
