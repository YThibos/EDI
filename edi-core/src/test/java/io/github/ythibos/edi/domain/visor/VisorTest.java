package io.github.ythibos.edi.domain.visor;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class VisorTest {

    @ParameterizedTest
    @CsvSource({
            "0, 0, IDLE",
            "0, 1, WORKING",
            "0, 3, WORKING",
            "1, 0, QUESTION",
            "1, 1, QUESTION",
            "4, 2, QUESTION" })
    void showsTheQuestionOverTheWorkAndTheWorkOverTheIdle(int waitingOnTheCaptain, int workersAtWork, Visor shown) {
        assertThat(Visor.showing(waitingOnTheCaptain, workersAtWork)).isEqualTo(shown);
    }

    @ParameterizedTest
    @CsvSource({ "IDLE, idle", "QUESTION, question", "WORKING, working" })
    void isWrittenAsOneLowerCaseWord(Visor visor, String word) {
        assertThat(visor.word()).isEqualTo(word);
    }
}
