package io.github.ythibos.edi.web.personality;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.personality.PersonalityInForce;
import io.github.ythibos.edi.domain.personality.CaptainsPersonality;
import io.github.ythibos.edi.domain.personality.Level;
import io.github.ythibos.edi.domain.personality.LevelDescription;
import io.github.ythibos.edi.domain.personality.Personality;
import io.github.ythibos.edi.domain.personality.PersonalityOverride;
import io.github.ythibos.edi.domain.personality.Preset;
import io.github.ythibos.edi.domain.personality.Scale;
import io.github.ythibos.edi.domain.status.CaptainAddress;

class PersonalityTextTest {

    private static final int LONGEST_COMBINATION_LIMIT = 2_800;
    private static final int PRESET_LIMIT = 2_200;
    private static final int UNCHOSEN_LIMIT = 2_300;
    private static final boolean NO_DEMO = false;
    private static final CaptainsPersonality BRIDGE = chosen(Personality.of(2, 5, 3, 4, 3, 4, 3, 4, 4));

    private final PersonalityText text = new PersonalityText();

    @Test
    void saysEachScaleInOneSentenceWithItsWordsAndItsExampleAndNoNumber() {
        List<String> lines = text.lines(new PersonalityInForce(CaptainAddress.DEFAULT, BRIDGE, NO_DEMO));

        assertThat(lines.getFirst()).isEqualTo("Personality: you speak at these levels; edi-personality says how they combine.");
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
        assertThat(lines.getLast()).isEqualTo("Bad news is a worker or check that failed and will not recover alone, a blocker that needs the captain,"
                + " lost or discarded work, a security finding, a usage limit or a missed deadline, never a status report, an open decision"
                + " or a red check a worker is fixing; its own sentences are said plainly, at humour (no jokes of my own; the captain's joke still"
                + " answered in kind, briefly), verbosity (plus the evidence), directness (firm: the recommendation first, the reason after),"
                + " enthusiasm (flat), flavour (a hint in the vocabulary), never softened and never \"Acknowledged\"; the replies after it keep the levels above.");
    }

    @Test
    void wordsTheBadNewsAtTheLevelsItsRailLandsOnForThePersonalityInForce() {
        String badNews = text.lines(new PersonalityInForce(CaptainAddress.DEFAULT, chosen(Personality.of(1, 3, 1, 3, 5, 3, 3, 3, 1)), NO_DEMO)).getLast();

        assertThat(badNews).contains("verbosity (the headline, the link and the decision), directness (blunt: the recommendation as an instruction),"
                + " enthusiasm (flat), flavour (a plain assistant),")
                .doesNotContainPattern("\\d");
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
    void addressesTheCaptainInTheExamplesByTheWordTheCaptainChose() {
        CaptainAddress skipper = new CaptainAddress("Skipper");

        assertThat(text.lines(new PersonalityInForce(skipper, BRIDGE, NO_DEMO)))
                .contains("Formality - the bridge register: formal words, the address word opening;"
                        + " for example \"Skipper, the stardate header is complete and awaits your review: <link>.\".");
        assertThat(text.lines(new PersonalityInForce(skipper, chosen(Personality.of(2, 2, 3, 4, 3, 4, 3, 4, 4)), NO_DEMO)))
                .contains("Formality - relaxed: contractions in full sentences, the address word rare and closing;"
                        + " for example \"The header's ready for your review: <link>, Skipper.\".")
                .noneMatch(line -> line.contains("Commander"));
    }

    @Test
    void speaksWithTheDemoOverrideWhileADemoHolds() {
        List<String> lines = text.lines(new PersonalityInForce(CaptainAddress.DEFAULT, BRIDGE, true));

        assertThat(lines.getFirst()).startsWith("Personality for the demo: ");
        assertThat(lines).anyMatch(line -> line.startsWith("Formality - formal: no contractions, measured words;"));
        assertThat(lines).anyMatch(line -> line.startsWith("Humour - fairly humorous:"));
    }

    @Test
    void keepsTheBlockWithinItsLimitAtTheLongestCombinationOfLevels() {
        assertThat(blockOf(longestCombination())).hasSizeGreaterThan(LONGEST_COMBINATION_LIMIT - 50).hasSizeLessThanOrEqualTo(LONGEST_COMBINATION_LIMIT);
    }

    @Test
    void keepsTheBlockWithinItsLimitAtEveryPreset() {
        for (Preset preset : Preset.values()) {
            assertThat(blockOf(speaking(preset.personality()))).as(preset.title()).hasSizeLessThanOrEqualTo(PRESET_LIMIT);
        }
    }

    @Test
    void keepsTheBlockWhileNoneIsChosenJustAboveThePresetLimitForItsOfferOfThePresets() {
        assertThat(blockOf(new PersonalityInForce(CaptainAddress.DEFAULT, CaptainsPersonality.UNCHOSEN, NO_DEMO)))
                .hasSizeGreaterThan(PRESET_LIMIT).hasSizeLessThanOrEqualTo(UNCHOSEN_LIMIT);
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

    private PersonalityInForce longestCombination() {
        Personality middle = Preset.BALANCED.personality();
        return speaking(new Personality(Arrays.stream(Scale.values()).collect(Collectors.toMap(scale -> scale, scale -> longestLevel(scale, middle)))));
    }

    private Level longestLevel(Scale scale, Personality around) {
        return scale.description().levels().stream()
                .map(LevelDescription::level)
                .max(Comparator.comparingInt(level -> blockOf(speaking(around.overriddenBy(new PersonalityOverride(Map.of(scale, level))))).length()))
                .orElseThrow();
    }

    private static PersonalityInForce speaking(Personality personality) {
        return new PersonalityInForce(CaptainAddress.DEFAULT, chosen(personality), NO_DEMO);
    }

    private static String scaleWords() {
        return Arrays.stream(Scale.values()).map(Scale::word).collect(Collectors.joining("|"));
    }

    private static CaptainsPersonality chosen(Personality personality) {
        return new CaptainsPersonality(Optional.of(personality), PersonalityOverride.SHIPPED_DEMO);
    }
}
