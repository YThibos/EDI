package io.github.ythibos.edi.speech;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SentencesTest {

    @Test
    void splitsATextAfterEachSentenceEnd() {
        assertThat(Sentences.in("The build is green. Is the review done? It is!"))
                .containsExactly("The build is green.", "Is the review done?", "It is!");
    }

    @Test
    void keepsAClosingQuoteOrBracketWithItsSentence() {
        assertThat(Sentences.in("It said \"done.\" Then it stopped (as asked.) Nothing else."))
                .containsExactly("It said \"done.\"", "Then it stopped (as asked.)", "Nothing else.");
    }

    @Test
    void keepsATextWithoutAnEndAsOneSentence() {
        assertThat(Sentences.in("  two workers are still running  ")).containsExactly("two workers are still running");
    }

    @Test
    void findsNoSentenceInBlankText() {
        assertThat(Sentences.in(" \n ")).isEmpty();
    }
}
