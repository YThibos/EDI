package io.github.ythibos.edi.domain.speech;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.Arrays;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.domain.reply.HeadingFrame;
import io.github.ythibos.edi.domain.reply.Reply;

class SpokenReplyTest {

    @Test
    void readsProseAsWritten() {
        assertThat(spoken("The lamp is lit. The bell rang twice!")).isEqualTo("The lamp is lit. The bell rang twice!");
    }

    @Test
    void endsEachLineWithoutAMarkAsASentence() {
        assertThat(spoken("Open with you\nThe lamp is lit\nThree things:\nThe bell, the horn,\nand the wall.")).isEqualTo("Open with you. The lamp is lit. Three things: The bell, the horn, and the wall.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"java", "sh", "yaml", ""})
    void namesABlockOfCodeOrCommandsAsOnScreen(String language) {
        assertThat(spoken("Run this:\n```" + language + "\nedi task show lamp-1 --json\n```\nThen wait.")).isEqualTo("Run this: The code is on screen. Then wait.");
    }

    @Test
    void namesABlockOfConfigurationAsCode() {
        assertThat(spoken("```json\n{\"lamp\": 1}\n```")).isEqualTo("The code is on screen.");
    }

    @Test
    void namesADiffAsOnScreen() {
        assertThat(spoken("```diff\n-the old lamp\n+the new lamp\n```")).isEqualTo("The diff is on screen.");
        assertThat(spoken("```\n@@ -1,2 +1,2 @@\n-the old lamp\n+the new lamp\n```")).isEqualTo("The diff is on screen.");
    }

    @Test
    void namesATableAsOnScreen() {
        assertThat(spoken("""
                The checks:
                | Check | Result |
                |:---|---:|
                | lamp | lit |
                | bell | rung |
                All passed.""")).isEqualTo("The checks: The table is on screen. All passed.");
    }

    @Test
    void readsALineWithABarAsProseWhenNoTableFollows() {
        assertThat(spoken("Choose lamp | bell.\n- the lamp")).isEqualTo("Choose lamp bell. the lamp.");
    }

    @Test
    void mergesBlocksOfOneKindThatFollowOneAnother() {
        assertThat(spoken("```sh\nedi up\n```\n\n```sh\nedi down\n```\n```\n+---+\n```\n```java\nlamp();\n```")).isEqualTo("The code is on screen.");
    }

    @Test
    void readsARepeatedLineOfProseEachTime() {
        assertThat(spoken("The bell rang.\nThe bell rang.")).isEqualTo("The bell rang. The bell rang.");
    }

    @Test
    void namesBlocksOfOneKindAgainWhenProseStandsBetweenThem() {
        assertThat(spoken("```sh\nedi up\n```\nThen:\n```sh\nedi down\n```")).isEqualTo("The code is on screen. Then: The code is on screen.");
    }

    @Test
    void namesEachKindOfBlockThatFollowsAnother() {
        assertThat(spoken("```sh\nedi up\n```\n| a | b |\n|---|---|\n| 1 | 2 |")).isEqualTo("The code is on screen. The table is on screen.");
    }

    @Test
    void closesAFenceOnlyWithAsLongAFenceOfItsOwnMark() {
        assertThat(spoken("````markdown\n```sh\nedi up\n```\n````\nDone.")).isEqualTo("The code is on screen. Done.");
    }

    @Test
    void readsALineThatOpensWithInlineCodeInTripleBackticksAsProse() {
        assertThat(spoken("```edi up``` brings the lamp up.\nThe bell rang.")).isEqualTo("edi up brings the lamp up. The bell rang.");
    }

    @Test
    void readsABoxedTopicHeadingAsItsTitleWithoutFrameOrNumber() {
        assertThat(spoken(fenced(boxed("1. THE LANTERN BUILD")) + "\nThe build is green.")).isEqualTo("The lantern build. The build is green.");
    }

    @Test
    void readsATitleThatWrapsOverTwoRowsAsOne() {
        assertThat(spoken(fenced(boxed("12. THE LANTERN BUILD AND THE", "    BELL TOWER")))).isEqualTo("The lantern build and the bell tower.");
    }

    @Test
    void readsEveryHeadingOfABlockAndAHeadingOutsideOne() {
        assertThat(spoken(fenced(boxed("1. THE LAMP") + "\n" + boxed("2. THE BELL")) + "\n" + boxed("THE HORN?"))).isEqualTo("The lamp. The bell. The horn?");
    }

    @Test
    void readsALinkAsItsText() {
        assertThat(spoken("Draft: [Lantern keeps its clock](https://example.org/lantern/pull/12) and ![the lamp](lamp.png).")).isEqualTo("Draft: Lantern keeps its clock and the lamp.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://example.org/docs/run", "<https://example.org/docs/run>", "http://example.org"})
    void readsABareAddressAsTheLinkOnScreen(String address) {
        assertThat(spoken("See " + address + " for the details.")).isEqualTo("See the link on screen for the details.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"lantern-core/src/test/java/lantern/LanternClockTest.java", "lantern-core/src/.../Clock.java", "~/lantern/notes", "/var/lantern",
            "./lamp.sh", "../bell", "docs/lamp.md", "C:\\Lantern\\notes.txt", ".github/workflows/ci.yml", "lantern-core/.gitignore",
            "~/.lantern/settings.json"})
    void readsAPathAsThePathOnScreen(String path) {
        assertThat(spoken("Fixed in " + path + ", as planned.")).isEqualTo("Fixed in the path on screen, as planned.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"lamp and/or bell", "on 23/12/2026", "branch feature/LAMP-1"})
    void keepsAWordWithOneSlashThatIsNoPath(String words) {
        assertThat(spoken("It holds " + words + ".")).isEqualTo("It holds " + words + ".");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "LanternClockTest|LanternClockTest",
            "LAMP-120|LAMP-120",
            "feature/LAMP-1|the name on screen",
            "edi heading|edi heading",
            "600|600",
            "0.9|0.9",
            "lamp/notes.md|the path on screen",
            "https://example.org/lamp|the link on screen",
            "edi task show lamp-1 --json|the name on screen",
            "LAMP_TELEMETRY=1|the name on screen",
            "Lamp.light()|the name on screen"})
    void readsInlineCodeAsItsWordWhenItIsAPlainWord(String code, String read) {
        assertThat(spoken("It is `" + code + "` now.")).isEqualTo("It is " + read + " now.");
    }

    @Test
    void keepsTheSpaceBeforeADotfile() {
        assertThat(spoken("Add it to .gitignore and set .env, then run it .")).isEqualTo("Add it to .gitignore and set .env, then run it.");
    }

    @Test
    void dropsEmphasisAndKeepsTheWords() {
        assertThat(spoken("The **lantern** is *lit*, the __bell__ _rang_ and the ~~horn~~ snake_case stays.")).isEqualTo("The lantern is lit, the bell rang and the horn snake case stays.");
    }

    @Test
    void dropsListMarksAndKeepsTheWords() {
        assertThat(spoken("- the lamp\n* the bell\n+ the horn\n1. the wall\n2) the door\n- [x] the gate\n  - [ ] the yard")).isEqualTo("the lamp. the bell. the horn. the wall. the door. the gate. the yard.");
    }

    @Test
    void dropsQuoteAndHeadingMarksAndKeepsTheWords() {
        assertThat(spoken("## The lamp\n> The bell rang.\n> > - The horn too.")).isEqualTo("The lamp. The bell rang. The horn too.");
    }

    @Test
    void dropsRules() {
        assertThat(spoken("The lamp.\n\n---\n***\n___\n\nThe bell.")).isEqualTo("The lamp. The bell.");
    }

    @Test
    void dropsEmoticonsAndEmoji() {
        assertThat(spoken("Done :) the lamp is lit ;-) 🎉 and the bell ✅ rang :D <3 ^_^ 👍🏽\nThanks <3 :) so cute :3")).isEqualTo("Done the lamp is lit and the bell rang. Thanks so cute.");
    }

    @Test
    void keepsANumberThatOnlyLooksLikeAnEmoticon() {
        assertThat(spoken("""
                It finished in <3 seconds.
                Overhead stays <3% now.
                Keep retries (n <3) low.
                p99 stays <3.5 ms now.
                Keep it under <3,000 rows.
                Set retries =3 now.
                Done in <3:30 min.
                Keep the drift <3°C now.
                The lamp is lit <3"""))
                .isEqualTo("It finished in 3 seconds. Overhead stays 3% now. Keep retries (n 3) low. p99 stays 3.5 ms now. Keep it under 3,000 rows. "
                        + "Set retries 3 now. Done in 3:30 min. Keep the drift 3 C now. The lamp is lit.");
    }

    @Test
    void dropsAsciiArt() {
        assertThat(spoken("The lamp.\n```\n  /\\_/\\\n ( o.o )\n  > ^ <\n```\n¯\\_(°_°)_/¯\n```\n┌──────┐\n│ lamp │\n└──────┘\n```\nThe bell.")).isEqualTo("The lamp. The bell.");
    }

    @Test
    void dropsAsciiArtWithAShortCaption() {
        assertThat(spoken("The lamp.\n```\n  /\\_/\\\n ( o.o ) lamp\n  > ^ <\n```\nThe bell.")).isEqualTo("The lamp. The bell.");
    }

    @Test
    void dropsAsciiArtWithAShortCaptionInAPlainTextBlock() {
        assertThat(spoken("The lamp.\n```text\n  /\\_/\\\n ( o.o ) lamp\n  > ^ <\n```\nThe bell.")).isEqualTo("The lamp. The bell.");
    }

    @Test
    void namesAnUnlabelledBlockOfNestedConfigurationAsCode() {
        assertThat(spoken("```\n{\n  \"lamp\": {\n    \"lit\": true\n  }\n}\n```")).isEqualTo("The code is on screen.");
    }

    @Test
    void namesABlockInANamedLanguageAsCodeHoweverManyMarksItHolds() {
        assertThat(spoken("```js\nlamp.on('lit', () => {\n  bell.ring();\n});\n```")).isEqualTo("The code is on screen.");
    }

    @Test
    void namesAnUnlabelledDiffOfMarksAsTheDiff() {
        assertThat(spoken("```\n@@ -1,2 +1,2 @@\n-{\n+[\n```")).isEqualTo("The diff is on screen.");
    }

    @Test
    void namesADirectoryTreeAsCode() {
        assertThat(spoken("```\nlantern\n├── src\n│   └── main\n└── pom.xml\n```")).isEqualTo("The code is on screen.");
    }

    @Test
    void namesBorderedOutputWithRowsOfWordsAsCode() {
        assertThat(spoken("""
                ```
                ┌─────────────────┐
                │ lamp   lit      │
                │ bell   rung     │
                │ horn   waiting  │
                └─────────────────┘
                ```""")).isEqualTo("The code is on screen.");
    }

    @Test
    void keepsAReplyWithinTheLongestSpokenWhole() {
        String words = "The lamp is lit. ".repeat(35) + "Done.";

        assertThat(words).hasSize(LongestSpoken.BY_DEFAULT.characters());
        assertThat(spoken(words)).isEqualTo(words);
    }

    @Test
    void endsALongReplyAtTheLastSentenceEndWithinTheLongestSpokenAndSaysTheRestIsOnScreen() {
        String reply = "The lamp is lit. ".repeat(40);

        assertThat(spoken(reply)).isEqualTo("The lamp is lit. ".repeat(35) + "The rest is on screen.");
    }

    @Test
    void endsAtTheLongestSpokenItWasGiven() {
        assertThat(SpokenReply.of(new Reply("The lamp is lit. The bell rang? The horn too! The wall stands."), new LongestSpoken(46)).words())
                .isEqualTo("The lamp is lit. The bell rang? The horn too! The rest is on screen.");
    }

    @Test
    void speaksAReplyOfTenThousandCharactersWholeWhenTheLongestSpokenIsAtItsHighest() {
        String reply = "The lamp is lit. ".repeat(588) + "Yes.";

        assertThat(reply).hasSize(10_000);
        assertThat(SpokenReply.of(new Reply(reply), new LongestSpoken(10_000)).words()).isEqualTo(reply);
    }

    @Test
    void endsAReplyOfTenThousandAndOneCharactersWhenTheLongestSpokenIsAtItsHighest() {
        String reply = "The lamp is lit. ".repeat(588) + "Done.";

        assertThat(reply).hasSize(10_001);
        assertThat(SpokenReply.of(new Reply(reply), new LongestSpoken(10_000)).words()).isEqualTo("The lamp is lit. ".repeat(588) + "The rest is on screen.");
    }

    @Test
    void endsASentenceLongerThanTheLongestSpokenAtItsLastWholeWord() {
        assertThat(SpokenReply.of(new Reply("The lamp, the bell, the horn and the wall all stand."), new LongestSpoken(22)).words())
                .isEqualTo("The lamp, the bell. The rest is on screen.");
    }

    @Test
    void refusesALongestSpokenOfNothing() {
        assertThatIllegalArgumentException().isThrownBy(() -> new LongestSpoken(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  \n\t\n"})
    void speaksAnEmptyReplyAsNothing(String text) {
        assertThat(SpokenReply.of(new Reply(text), LongestSpoken.BY_DEFAULT).isSilent()).isTrue();
    }

    @Test
    void speaksAReplyOfToolCallsOnlyAsNothing() {
        assertThat(SpokenReply.of(new Reply(null), LongestSpoken.BY_DEFAULT).isSilent()).isTrue();
    }

    @Test
    void speaksAReplyOfDrawingsOnlyAsNothing() {
        assertThat(SpokenReply.of(new Reply("```\n+---+\n|   |\n+---+\n```\n---"), LongestSpoken.BY_DEFAULT).isSilent()).isTrue();
    }

    @Test
    void readsAShortAnswer() {
        assertThat(spoken("""
                Done. I set the worker going on `LAMP-120`; it should report back within the hour. :)

                ```sh
                edi task show lamp-120 --json | jq .state
                ```

                See https://example.org/docs/run for the details.
                """)).isEqualTo("Done. I set the worker going on LAMP-120; it should report back within the hour. The code is on screen. See the link on screen for the details.");
    }

    @Test
    void readsAReplyWithAHeadingATableADiffAndAPath() {
        assertThat(spoken(fenced(boxed("1. THE LANTERN BUILD")) + """

                The **lantern** build is green again; the flaky test in `LanternClockTest` was a time-zone slip, fixed in `lantern-core/src/test/java/lantern/LanternClockTest.java`.

                | Check | Result |
                |---|---|
                | unit | passed |
                | native | passed |

                ```diff
                @@ -1,2 +1,2 @@
                -old line
                +new line
                ```

                - Draft: [LAMP-999 Lantern keeps its clock](https://example.org/lantern/pull/12)
                - Nothing waits on you.
                """)).isEqualTo("The lantern build. The lantern build is green again; the flaky test in LanternClockTest was a time-zone slip, fixed in the path on screen."
                        + " The table is on screen. The diff is on screen. Draft: LAMP-999 Lantern keeps its clock. Nothing waits on you.");
    }

    @Test
    void readsAReplyOnSeveralTopicsWithWhatIsOpenUnderEach() {
        assertThat(spoken(fenced(boxed("1. THE BELL TOWER")) + """

                The bell rings on the hour again.

                **Open with you**
                - [Choose the bell's tone](https://example.org/lantern/issues/31)

                """ + fenced(boxed("2. THE HORN")) + """

                The horn waits for its reed; I asked for one at noon.

                """ + fenced(boxed("3. THE WALL")) + """

                Painted, both coats.
                """)).isEqualTo("The bell tower. The bell rings on the hour again. Open with you. Choose the bell's tone."
                        + " The horn. The horn waits for its reed; I asked for one at noon. The wall. Painted, both coats.");
    }

    @Test
    void readsTheOutcomeOfALongReplyAndLeavesTheRestOnScreen() {
        String reply = "The lantern is lit and stays lit through the night.\n\n" + "- The keeper checked the wick, the oil and the glass at dusk.\n".repeat(12);

        assertThat(spoken(reply)).startsWith("The lantern is lit and stays lit through the night. The keeper checked the wick")
                .endsWith("at dusk. The rest is on screen.")
                .hasSizeLessThanOrEqualTo(LongestSpoken.BY_DEFAULT.characters() + " The rest is on screen.".length());
    }

    private static String spoken(String reply) {
        return SpokenReply.of(new Reply(reply), LongestSpoken.BY_DEFAULT).words();
    }

    private static String fenced(String text) {
        return "```\n" + text + "```\n";
    }

    private static String boxed(String... rows) {
        return Arrays.stream(rows)
                .map(row -> HeadingFrame.SIDE + "  " + row + " ".repeat(HeadingFrame.INNER_COLUMNS - 4 - row.length()) + "  " + HeadingFrame.SIDE)
                .collect(Collectors.joining("\n", HeadingFrame.TOP + "\n", "\n" + HeadingFrame.BOTTOM + "\n"));
    }
}
