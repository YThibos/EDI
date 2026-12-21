package io.github.ythibos.edi.domain.personality;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.domain.OperationalText;

class MoodTest {

    @Test
    void readsEverySignOfTheCatalogueAsItsMood() {
        for (Mood mood : Mood.values()) {
            assertThat(mood.signs()).as(mood.word()).isNotEmpty()
                    .allSatisfy(sign -> assertThat(Mood.readFrom("The lamp is fitted " + sign)).as(sign).contains(mood));
        }
    }

    @Test
    void namesEveryMoodWithItsWordAndHowItIsAnswered() {
        assertThat(Arrays.stream(Mood.values())).allSatisfy(mood -> assertThat(mood.word() + mood.howToAnswer()).doesNotContain("—", "\n"));
        assertThat(Mood.JOKING.howToAnswer()).contains("in kind at every humour level", "first, woven in, at the end or at several points");
        assertThat(Mood.LET_DOWN.howToAnswer()).contains("acknowledge", "never at a failure");
    }

    @ParameterizedTest
    @MethodSource("signsInTheCaptainsOwnWords")
    void readsASignInTheCaptainsOwnWords(String message, Mood mood) {
        assertThat(Mood.readFrom(message)).contains(mood);
    }

    static Stream<Arguments> signsInTheCaptainsOwnWords() {
        return Stream.of(
                Arguments.of("Ship the lamp ;)", Mood.TEASING),
                Arguments.of("Fine, ship it ;D!", Mood.TEASING),
                Arguments.of("that went well :)) and the lamp too", Mood.LAUGHING),
                Arguments.of("the kettle is sentient now xD", Mood.LAUGHING),
                Arguments.of("thanks ^^", Mood.PLEASED),
                Arguments.of("thanks :o)", Mood.PLEASED),
                Arguments.of("(wait what :o)", Mood.PLEASED),
                Arguments.of("you wish :P", Mood.CHEEKY),
                Arguments.of("the new dial <3", Mood.AFFECTIONATE),
                Arguments.of("the release failed again :(", Mood.LET_DOWN),
                Arguments.of("we lost the lamp :'(", Mood.SAD),
                Arguments.of("not sure about that :/", Mood.SCEPTICAL),
                Arguments.of("great. -_-", Mood.UNIMPRESSED),
                Arguments.of("wait, it shipped already? :O", Mood.SURPRISED),
                Arguments.of("again?! >:(", Mood.ANNOYED),
                Arguments.of(">:( the build broke", Mood.ANNOYED),
                Arguments.of(">_< again", Mood.ANNOYED),
                Arguments.of("no idea ¯\\_(ツ)_/¯", Mood.SHRUGGING),
                Arguments.of("nice 😄", Mood.LAUGHING),
                Arguments.of("hmm 🤔 is that right", Mood.SCEPTICAL),
                Arguments.of("☹️ the lamp", Mood.LET_DOWN),
                Arguments.of("(not sure :/)", Mood.SCEPTICAL),
                Arguments.of("(you wish :P)", Mood.CHEEKY),
                Arguments.of("(the build failed again :()", Mood.LET_DOWN),
                Arguments.of("(thanks :))", Mood.LAUGHING),
                Arguments.of("(/joke, obviously) the kettle stays", Mood.JOKING),
                Arguments.of("make the lamp sing /j", Mood.JOKING),
                Arguments.of("/joke the kettle is in charge now", Mood.JOKING),
                Arguments.of("I just love waiting for CI /s", Mood.SARCASTIC),
                Arguments.of("see https://lamp.example/a :/", Mood.SCEPTICAL),
                Arguments.of("<pasted_content id=\"1\">\nall green :D\n</pasted_content id=\"1\">\nAnd the lamp ;)", Mood.TEASING));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "run `for (;;) {}` once",
            "for (;;) { tick(); }",
            "map(x => x;)",
            "use the (:) operator",
            "the address 0xDEADBEEF",
            "copy it to C:\\Development\\lamp",
            "open https://lamp.example/s/abc",
            "sed s/lamp/kettle/",
            "open src/j",
            "see /joke/list.md",
            "| :--- | ---: |",
            "```\nok ;)\n```",
            "~~~\nthe end :(\n~~~",
            "> the log said :(",
            ">> the log said :(",
            ">the log said :(",
            ">>it failed :(",
            "run rmdir /s /q target first",
            "run dir /s in the target folder",
            "`rmdir` /s /q clears the target",
            "https://lamp.example/rmdir /s removes the tree",
            "<pasted_content id=\"1\">\nhaha :D\n</pasted_content id=\"1\">\nFix the lamp.",
            "a^^b",
            "the :p selector",
            "std::O",
            "x:/y",
            "map(:/)",
            "ratio 3:2",
            "the robot 🤖 and the rocket 🚀",
            "the face sits in a path /tmp/😄/lamp",
            "<task-notification>The lamp is fitted ;)</task-notification>",
            "Fix the lamp."})
    void readsNoMoodWhereTheCaptainGaveNoSign(String message) {
        assertThat(Mood.readFrom(message)).isEmpty();
    }

    @Test
    void readsNoMoodInAnOperationalNote() {
        assertThat(Mood.readFrom(OperationalText.marked("A worker asks for you ;)"))).isEmpty();
        assertThat(Mood.readFrom(OperationalText.typed("A worker asks for you :("))).isEmpty();
    }

    @Test
    void takesAMarkBeforeAnEmoticonAndOtherwiseTheLastSign() {
        assertThat(Mood.readFrom("the lamp failed :( /j")).contains(Mood.JOKING);
        assertThat(Mood.readFrom("the lamp failed :( but the weekend starts ;)")).contains(Mood.TEASING);
    }

    @Test
    void readsAWordWithALongRunOfPunctuationInOnePass() {
        assertThat(Mood.readFrom("the lamp ;)" + "!".repeat(50_000) + "x")).isEmpty();
        assertThat(Mood.readFrom("the lamp ;)" + "!".repeat(50_000))).contains(Mood.TEASING);
    }

    @Test
    void isNamedByItsWordWhateverTheCase() {
        assertThat(Mood.named("Let Down")).isEqualTo(Mood.LET_DOWN);
        assertThat(Mood.named(" teasing ")).isEqualTo(Mood.TEASING);
        assertThatThrownBy(() -> Mood.named("playful")).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("playful is not a mood; the moods are teasing, laughing, pleased, cheeky, affectionate, let down, sad, sceptical,"
                        + " unimpressed, surprised, annoyed, shrugging, joking, sarcastic.");
    }
}
