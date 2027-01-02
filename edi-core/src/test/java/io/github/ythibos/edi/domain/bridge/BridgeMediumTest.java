package io.github.ythibos.edi.domain.bridge;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BridgeMediumTest {

    @ParameterizedTest
    @CsvSource({
            "STILL, bridge/still.webp, image/webp",
            "STILL, bridge/still.JPG, image/jpeg",
            "LOOP, bridge/idle.mp4, video/mp4",
            "ARRIVAL, bridge/arrival.webm, video/webm" })
    void knowsTheContentTypeOfAFileItTakes(BridgeMedium medium, String file, String contentType) {
        assertThat(medium.contentTypeOf(file)).hasValue(contentType);
    }

    @ParameterizedTest
    @CsvSource({ "STILL, bridge/still.mp4", "STILL, bridge/still.svg", "LOOP, bridge/idle.png", "ARRIVAL, state/core.token", "ARRIVAL, mp4/arrival" })
    void takesNoOtherFile(BridgeMedium medium, String file) {
        assertThat(medium.contentTypeOf(file)).isEmpty();
    }

    @Test
    void isNamedByItsOneWord() {
        assertThat(BridgeMedium.named("arrival")).hasValue(BridgeMedium.ARRIVAL);
        assertThat(BridgeMedium.named("departure")).isEmpty();
    }
}
