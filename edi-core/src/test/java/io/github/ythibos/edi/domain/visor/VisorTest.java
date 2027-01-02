package io.github.ythibos.edi.domain.visor;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class VisorTest {

    @ParameterizedTest
    @CsvSource({
            "0, false, IDLE",
            "0, true, WORKING",
            "1, false, QUESTION",
            "1, true, QUESTION",
            "4, true, QUESTION" })
    void showsTheQuestionOverTheWorkAndTheWorkOverTheIdle(int waitingOnTheCaptain, boolean workUnderWay, Visor shown) {
        assertThat(Visor.showing(waitingOnTheCaptain, workUnderWay)).isEqualTo(shown);
    }

    @ParameterizedTest
    @CsvSource({ "IDLE, idle", "QUESTION, question", "WORKING, working", "SPEAKING, speaking" })
    void isWrittenAsOneLowerCaseWord(Visor visor, String word) {
        assertThat(visor.word()).isEqualTo(word);
    }

    @ParameterizedTest
    @CsvSource({ "IDLE, true", "WORKING, true", "QUESTION, false", "SPEAKING, false" })
    void givesWayToAnExpressionUnlessItAsksOrSpeaks(Visor visor, boolean givesWay) {
        assertThat(visor.givesWayToAnExpression()).isEqualTo(givesWay);
    }
}
