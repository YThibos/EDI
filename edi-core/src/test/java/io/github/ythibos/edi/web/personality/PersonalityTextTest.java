package io.github.ythibos.edi.web.personality;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.personality.PersonalityInForce;
import io.github.ythibos.edi.domain.personality.CaptainsPersonality;
import io.github.ythibos.edi.domain.personality.Personality;
import io.github.ythibos.edi.domain.personality.PersonalityOverride;
import io.github.ythibos.edi.domain.personality.Preset;
import io.github.ythibos.edi.domain.personality.Scale;
import io.github.ythibos.edi.domain.status.CaptainAddress;

class PersonalityTextTest {

    private static final int BLOCK_LIMIT = 2_200;
    private static final boolean NO_DEMO = false;
    private static final CaptainsPersonality BRIDGE = chosen(Personality.of(2, 5, 3, 4, 3, 4, 3, 4, 4));

    private final PersonalityText text = new PersonalityText();

    @Test
    void saysEachScaleInOneSentenceWithItsWordsAndItsExampleAndNoNumber() {
        List<String> lines = text.lines(new PersonalityInForce(CaptainAddress.DEFAULT, BRIDGE, NO_DEMO));

        assertThat(lines.getFirst()).isEqualTo("Personality: you speak with these levels, one sentence per scale; edi-personality says how the scales combine.");
        assertThat(lines).contains(
                "Humour - an average person's humour: a smile in the wording or one dry aside, an emoticon now and then;"
                        + " for example \"The stardate header is ready for your review. It now knows what day it is, which is more than the build cache does.\".",
                "Formality - the bridge register: formal words, the address word opening;"
                        + " for example \"Commander, the stardate header is complete and awaits your review: <link>.\".",
                "Flavour - in character at the open and the close;"
                        + " for example \"Systems report: the stardate header is ready for your review. All systems nominal.\".");
        assertThat(lines).filteredOn(line -> line.contains("; for example \"")).hasSize(Scale.values().length);
        assertThat(String.join("\n", lines)).doesNotContain("⟦", "⟧").doesNotContainPattern("(?i)\\b(" + scaleWords() + ") \\d");
    }

    @Test
    void namesTheAddressWordAndTheBadNewsWithItsReach() {
        List<String> lines = text.lines(new PersonalityInForce(CaptainAddress.DEFAULT, BRIDGE, NO_DEMO));

        assertThat(lines).contains("Address word \"Commander\": almost always with bad news, a decision needed or the session's first message;"
                + " usually with good news; sometimes with a status report or nothing to report;"
                + " it goes at the start of the message or at the start of a later sentence.");
        assertThat(lines.getLast()).startsWith("Bad news - a worker or check that failed and will not recover alone")
                .contains("never a status report, an open decision or a red check a worker is fixing")
                .endsWith("never softened and never \"Acknowledged\"; the replies after it keep the levels above.");
    }

    @Test
    void followsTheSentencesWithATableOfScaleLevelAndWordsForTheCommand() {
        String printed = text.text(new PersonalityInForce(CaptainAddress.DEFAULT, BRIDGE, NO_DEMO));

        assertThat(printed).contains("\n\n| Scale | Level | Words |\n|---|---|---|\n| humour | 2 | an average person's humour:",
                "\n| formality | 5 | the bridge register: formal words, the address word opening |\n", "\n| flavour | 4 | in character at the open and the close |\n")
                .endsWith(" |\n");
        assertThat(printed.lines().filter(line -> line.startsWith("| ")).count()).isEqualTo(Scale.values().length + 1);
    }

    @Test
    void offersThePresetsWhileThePersonalityIsBalancedByDefault() {
        List<String> lines = text.lines(new PersonalityInForce(new CaptainAddress("Skipper"), CaptainsPersonality.UNCHOSEN, NO_DEMO));

        assertThat(lines.get(1)).isEqualTo("No personality is chosen yet, so Balanced applies: offer the captain the presets in this session (edi-personality).");
        assertThat(lines).contains("Formality - neutral and professional; for example \"The stardate header is ready for your review: <link>.\".",
                "Address word \"Skipper\": usually with bad news, a decision needed or the session's first message; sometimes with good news;"
                        + " rarely with a status report or nothing to report; it goes at the start of the message, at the start of a later sentence"
                        + " or as a closing tag.");
    }

    @Test
    void speaksWithTheDemoOverrideWhileADemoHolds() {
        List<String> lines = text.lines(new PersonalityInForce(CaptainAddress.DEFAULT, BRIDGE, true));

        assertThat(lines.getFirst()).startsWith("Personality for the demo: ");
        assertThat(lines).anyMatch(line -> line.startsWith("Formality - formal: no contractions, measured words;"));
        assertThat(lines).anyMatch(line -> line.startsWith("Humour - fairly humorous:"));
    }

    @Test
    void keepsTheBlockWithinTwoThousandTwoHundredCharactersAtEveryPresetAndWhileNoneIsChosen() {
        assertThat(blockOf(new PersonalityInForce(CaptainAddress.DEFAULT, CaptainsPersonality.UNCHOSEN, NO_DEMO)).length()).isLessThanOrEqualTo(BLOCK_LIMIT);
        for (Preset preset : Preset.values()) {
            assertThat(blockOf(new PersonalityInForce(CaptainAddress.DEFAULT, chosen(preset.personality()), NO_DEMO)).length())
                    .as(preset.title()).isLessThanOrEqualTo(BLOCK_LIMIT);
        }
    }

    @Test
    void prefersTheClosingTagAtALowFormalityAndDropsTheAddressWordAtOne() {
        assertThat(text.lines(new PersonalityInForce(CaptainAddress.DEFAULT, chosen(Personality.of(2, 2, 3, 4, 3, 4, 3, 4, 4)), NO_DEMO)))
                .contains("Address word \"Commander\": sometimes with bad news, a decision needed or the session's first message;"
                        + " rarely with good news, a status report or nothing to report;"
                        + " it goes preferably as a closing tag, else at the start of the message or at the start of a later sentence.");
        assertThat(text.lines(new PersonalityInForce(CaptainAddress.DEFAULT, chosen(Personality.of(2, 1, 3, 4, 3, 4, 3, 4, 4)), NO_DEMO)))
                .contains("Address word \"Commander\": never.");
    }

    private String blockOf(PersonalityInForce personality) {
        return String.join("\n", text.lines(personality));
    }

    private static String scaleWords() {
        return Arrays.stream(Scale.values()).map(Scale::word).collect(Collectors.joining("|"));
    }

    private static CaptainsPersonality chosen(Personality personality) {
        return new CaptainsPersonality(Optional.of(personality), PersonalityOverride.SHIPPED_DEMO);
    }
}
