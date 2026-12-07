package io.github.ythibos.edi.domain.board;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.decision.DecisionNumber;

class BoardTextTest {

    @Test
    void leavesOutTheNumbersOnlyTheMarkupCarries() {
        String html = """
                <!doctype html>
                <style>h1 { color: #D12; }</style>
                <h1 style="color:#D12">Lamps</h1>
                <img src="data:image/png;base64,iVBORw0+D7/AAAA" alt="">
                <script>const next = "D9";</script>
                <form data-lavish-question="D5"><p>Which lamp?</p></form>
                <!-- D4 is left over -->
                <template><p>D6</p></template>
                """;

        assertThat(numbersNamedIn(html)).isEmpty();
    }

    @Test
    void keepsTheNumbersTheCaptainReadsWhereverThePageShowsThem() {
        String html = """
                <h2>D12 overtaken?</h2>
                <p>D13 takes over option A.</p>
                <ul><li>D14</li></ul>
                <table><tr><td>D15</td></tr></table>
                <label for="close">Close <b>D3</b> as overtaken</label>
                """;

        assertThat(numbersNamedIn(html)).containsExactly("D12", "D13", "D14", "D15", "D3");
    }

    @Test
    void keepsTwoWordsEitherSideOfATagApart() {
        assertThat(numbersNamedIn("<span>Close</span><span>D3</span>")).containsExactly("D3");
    }

    @Test
    void keepsTheTextAfterALessThanSignThatStartsNoTag() {
        assertThat(numbersNamedIn("<p>cost < 5, close D3</p><li>D2 <- takes over D1</li><p>a <= b, D7 <=> D8</p>"))
                .containsExactly("D3", "D2", "D1", "D7", "D8");
    }

    @Test
    void readsCharacterReferencesAsTheCharactersTheCaptainSees() {
        assertThat(BoardText.visibleIn("<p>Fish &amp; chips&nbsp;&#40;D&#x31;2&#41; &lt;script&gt;</p>")).isEqualTo(" Fish & chips (D12) <script> ");
    }

    @Test
    void showsTheTextOfAPageThatWritesAScriptTagOutAsWords() {
        assertThat(numbersNamedIn("<p>&lt;script&gt;D9&lt;/script&gt;</p>")).containsExactly("D9");
    }

    private static List<String> numbersNamedIn(String html) {
        return DecisionNumber.namedIn(BoardText.visibleIn(html)).stream().map(DecisionNumber::toString).toList();
    }
}
