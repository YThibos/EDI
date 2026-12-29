package io.github.ythibos.edi.domain.exchange;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

class ReadListTest {

    private static final MessageName LAMP = new MessageName("20261222T193500Z-hall-lamp.md");
    private static final MessageName BELL = new MessageName("20261222T201500Z-bell-rope.md");

    @Test
    void confirmsTheNamesOfEveryCopyItIsReadFrom() {
        ReadList read = ReadList.of(Stream.of(LAMP + "\n", "  " + BELL + "  \n\n"));

        assertThat(read.confirms(LAMP)).isTrue();
        assertThat(read.confirms(BELL)).isTrue();
    }

    @Test
    void addsANameAsItsOwnLineWhateverTheFileEndsWith() {
        assertThat(ReadList.confirming("", LAMP)).isEqualTo(LAMP + "\n");
        assertThat(ReadList.confirming(BELL + "\n", LAMP)).isEqualTo(BELL + "\n" + LAMP + "\n");
        assertThat(ReadList.confirming(BELL.value(), LAMP)).isEqualTo(BELL + "\n" + LAMP + "\n");
    }
}
