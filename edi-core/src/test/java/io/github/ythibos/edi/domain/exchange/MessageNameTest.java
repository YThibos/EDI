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
        assertThat(new MessageName("20261223T101112Z-bell-rope.md").namedTime()).isEqualTo(Instant.parse("2026-12-23T10:11:12Z"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"read.txt", "hall-lamp.md", "20261223T101112Z-.md", "20261223T101112Z-a.md\nevil.md", "../20261223T101112Z-a.md",
        "20261223T101112Z-a b.md", "20261322T193500Z-hall-lamp.md", "20261200T193500Z-hall-lamp.md", "20261222T253500Z-hall-lamp.md",
        "20260230T120000Z-x.md", "20261222T240000Z-x.md"})
    void refusesAnythingButTheFileNameOfAMessage(String written) {
        assertThat(MessageName.ofFile(written)).isEmpty();
        assertThatThrownBy(() -> new MessageName(written)).isInstanceOf(IllegalArgumentException.class);
    }
}
