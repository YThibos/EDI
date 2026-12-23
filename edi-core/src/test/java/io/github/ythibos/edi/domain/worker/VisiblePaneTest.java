package io.github.ythibos.edi.domain.worker;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class VisiblePaneTest {

    @Test
    void showsItsLastTwelveLinesOfTextAndNotTheEmptyOnesBelowThem() {
        List<String> written = IntStream.rangeClosed(1, 20).mapToObj(number -> "\u001b[31mline " + number + "\u001b[0m").toList();
        VisiblePane pane = new VisiblePane(IntStream.range(0, 23).mapToObj(row -> row < 20 ? written.get(row) : "\u001b[39m  ").toList());

        assertThat(pane.lastLines()).isEqualTo(written.subList(8, 20));
    }

    @Test
    void showsAShortPaneWholeAndAnEmptyOneAsNothing() {
        assertThat(new VisiblePane(List.of("Lit.", "", "Done.", "")).lastLines()).containsExactly("Lit.", "", "Done.");
        assertThat(new VisiblePane(List.of("", " ")).lastLines()).isEmpty();
    }
}
