package io.github.ythibos.edi.web.text;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class SliceNumbersTest {

    @Test
    void namesOneSliceByItsNumber() {
        assertThat(SliceNumbers.slices(List.of(4))).isEqualTo("slice 4");
    }

    @Test
    void namesTwoNeighboursSeparately() {
        assertThat(SliceNumbers.slices(List.of(4, 5))).isEqualTo("slices 4 and 5");
    }

    @Test
    void foldsARunOfThreeOrMoreIntoARange() {
        assertThat(SliceNumbers.slices(List.of(4, 5, 6))).isEqualTo("slices 4 to 6");
    }

    @Test
    void joinsRangesAndSingleSlicesWithCommasAndAnAnd() {
        assertThat(SliceNumbers.slices(List.of(1, 2, 3, 5, 8, 9, 10, 11))).isEqualTo("slices 1 to 3, 5 and 8 to 11");
    }
}
