package io.github.ythibos.edi.domain.exchange;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MessageNameTest {

    @Test
    void readsTheTimeItsFileNameCarries() {
        assertThat(new MessageName("20261222T202739Z-visor-received.md").namedTime()).isEqualTo(Instant.parse("2026-12-22T20:27:39Z"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"read.txt", "hall-lamp.md", "20261222T202739Z-.md", "20261222T202739Z-a.md\nevil.md", "../20261222T202739Z-a.md",
        "20261222T202739Z-a b.md"})
    void refusesAnythingButTheFileNameOfAMessage(String written) {
        assertThat(MessageName.ofFile(written)).isEmpty();
        assertThatThrownBy(() -> new MessageName(written)).isInstanceOf(IllegalArgumentException.class);
    }
}
