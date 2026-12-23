package io.github.ythibos.edi.domain.statusline;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ContextUseTest {

    @Test
    void isHighOnlyAboveEightyPercent() {
        assertThat(new ContextUse(80).isHigh()).isFalse();
        assertThat(new ContextUse(81).isHigh()).isTrue();
    }
}
