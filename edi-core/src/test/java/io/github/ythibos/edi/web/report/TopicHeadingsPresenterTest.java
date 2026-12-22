package io.github.ythibos.edi.web.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.reply.TopicHeading;
import io.github.ythibos.edi.domain.reply.TopicHeadings;

class TopicHeadingsPresenterTest {

    private final TopicHeadingsPresenter presenter = new TopicHeadingsPresenter();

    @Test
    void boxesAShortTitleInCapitals() {
        assertThat(boxed(null, " The harbour lamp ")).isEqualTo("""
                ╔══════════════════════════════════════════════════════════════╗
                ║  THE HARBOUR LAMP                                            ║
                ╚══════════════════════════════════════════════════════════════╝
                """);
    }

    @Test
    void wrapsATitleTooLongForTheBoxUnderItsOwnFirstWord() {
        assertThat(boxed(4, "The harbour lamp burns through the night and the keeper wants to know why")).isEqualTo("""
                ╔══════════════════════════════════════════════════════════════╗
                ║  4. THE HARBOUR LAMP BURNS THROUGH THE NIGHT AND THE KEEPER  ║
                ║     WANTS TO KNOW WHY                                        ║
                ╚══════════════════════════════════════════════════════════════╝
                """);
    }

    @Test
    void splitsAWordLongerThanTheBoxSoTheBoxHolds() {
        assertThat(boxed(12, "lamp " + "x".repeat(60))).isEqualTo("""
                ╔══════════════════════════════════════════════════════════════╗
                ║  12. LAMP                                                    ║
                ║      XXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXX  ║
                ║      XXXXXX                                                  ║
                ╚══════════════════════════════════════════════════════════════╝
                """);
    }

    @Test
    void replacesEveryGlyphThatCouldWidenTheBox() {
        assertThat(boxed(null, "Which\tlamp 💡, café or straße?")).contains("║  WHICH LAMP ?, CAFÉ OR STRASSE?                              ║\n");
    }

    @Test
    void numbersEveryTitleOfAListInOrderWithAnEmptyLineBetweenTheBoxes() {
        String drawn = presenter.text(TopicHeadings.numberedInOrder("The lamp\n\n  The bell\n"));

        assertThat(drawn).isEqualTo("""
                ╔══════════════════════════════════════════════════════════════╗
                ║  1. THE LAMP                                                 ║
                ╚══════════════════════════════════════════════════════════════╝

                ╔══════════════════════════════════════════════════════════════╗
                ║  2. THE BELL                                                 ║
                ╚══════════════════════════════════════════════════════════════╝
                """);
    }

    @Test
    void refusesAHeadingWithoutATitleAListWithoutTopicsAndANumberBelowOne() {
        assertThatIllegalArgumentException().isThrownBy(() -> new TopicHeading(null, " ")).withMessage("A heading names its topic.");
        assertThatIllegalArgumentException().isThrownBy(() -> TopicHeadings.numberedInOrder("\n \n"))
                .withMessage("The list names no topic; give one title per line.");
        assertThatIllegalArgumentException().isThrownBy(() -> new TopicHeading(0, "The lamp")).withMessage("A heading's number is 1 or more, not 0.");
    }

    @Test
    void drawsTheHeadingAReplyIsReadFor() {
        assertThat(new Reply("```\n" + boxed(1, "The lamp") + "```\n\nIt burns.").holdsARenderedHeading()).isTrue();
        assertThat(new Reply("╔════════════╗\n║  THE LAMP  ║\n╚════════════╝\n\nIt burns.").holdsARenderedHeading()).isFalse();
        assertThat(new Reply(null).holdsARenderedHeading()).isFalse();
    }

    private String boxed(Integer number, String title) {
        return presenter.text(TopicHeadings.of(new TopicHeading(number, title)));
    }
}
