package io.github.ythibos.edi.adapter.home;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.personality.CaptainsExample;
import io.github.ythibos.edi.domain.personality.CaptainsExamples;
import io.github.ythibos.edi.domain.personality.CaptainsPersonality;
import io.github.ythibos.edi.domain.personality.Level;
import io.github.ythibos.edi.domain.personality.Mood;
import io.github.ythibos.edi.domain.personality.Personality;
import io.github.ythibos.edi.domain.personality.PersonalityOverride;
import io.github.ythibos.edi.domain.personality.Preset;
import io.github.ythibos.edi.domain.personality.Scale;
import io.github.ythibos.edi.domain.primary.TurnKind;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.EffectCharacter;
import io.github.ythibos.edi.domain.speech.LongestSpoken;
import io.github.ythibos.edi.domain.speech.SpeechChange;
import io.github.ythibos.edi.domain.speech.SpeechSettings;
import io.github.ythibos.edi.domain.speech.SpeechVoice;
import io.github.ythibos.edi.domain.speech.SpokenKinds;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import io.github.ythibos.edi.testing.ExampleHome;

@Tag("adapter")
class PersonalConfigurationTest {

    private static final String PLAIN_SECTION = """
            edi-personality:
              humour: 1
              formality: 3
              verbosity: 2
              warmth: 2
              directness: 4
              initiative: 2
              depth: 3
              enthusiasm: 1
              flavour: 1
              demo:
                humour: 3
                formality: 4
                verbosity: 3
                flavour: 4
            """;

    private static final String TWO_EXAMPLES = """
              examples:
                - said: The lamp again? ;)
                  fit: "The lamp, again. It has a fan club."
                  traits:
                    - humour
                  mood: teasing
                  added: 2026-12-17
                - said: Kettle on?
                  fit: "Kettle on, and the brass polished."
                  traits:
                    - warmth
                    - initiative
                  added: 2026-12-18
            """;
    private static final CaptainsExample LAMP = new CaptainsExample("The lamp again? ;)", "The lamp, again. It has a fan club.", Set.of(Scale.HUMOUR),
            Optional.of(Mood.TEASING), LocalDate.of(2026, 12, 17));
    private static final CaptainsExample KETTLE = new CaptainsExample("Kettle on?", "Kettle on, and the brass polished.",
            Set.of(Scale.WARMTH, Scale.INITIATIVE), Optional.empty(), LocalDate.of(2026, 12, 18));

    @TempDir
    private Path home;

    @Test
    void readsTheAddressAndThePresenceOfTheExample() throws IOException {
        PersonalConfiguration example = configurationOf(ExampleHome.file("config/personal.yaml"));

        assertThat(example.address()).isEqualTo(CaptainAddress.DEFAULT);
        assertThat(example.personality()).isEqualTo(new CaptainsPersonality(Optional.of(Preset.BALANCED.personality()), PersonalityOverride.SHIPPED_DEMO));
        assertThat(example.presence()).isEqualTo(new PresenceSettings(Duration.ofMinutes(15), Duration.ofMinutes(30),
                List.of("Example at the office", "Example working from home")));
    }

    @Test
    void fallsBackToTheSettledPresenceWithoutAFile() {
        PersonalConfiguration absent = new PersonalConfiguration(new EdiHome(home));

        assertThat(absent.address()).isEqualTo(CaptainAddress.DEFAULT);
        assertThat(absent.personality()).isEqualTo(CaptainsPersonality.UNCHOSEN);
        assertThat(absent.presence()).isEqualTo(new PresenceSettings(PresenceSettings.AUTO_QUIET_AFTER, PresenceSettings.QUIET_BATCH,
                List.of()));
    }

    @Test
    void keepsSpeechOffUnlessTheConfigurationSwitchesItOn() throws IOException {
        assertThat(new PersonalConfiguration(new EdiHome(home)).speech().on()).isFalse();
        assertThat(configurationOf(ExampleHome.file("config/personal.yaml")).speech().on()).isFalse();
        assertThat(configurationOf("speech:\n  enabled: true\n").speech().on()).isTrue();
    }

    @Test
    void speaksTheRepliesToWhatTheCaptainTypedUnlessOtherKindsAreChosen() throws IOException {
        assertThat(configurationOf("speech:\n  enabled: true\n").speech().spoken()).isEqualTo(SpokenKinds.TYPED_ALONE);
        assertThat(configurationOf("speech:\n  speaks: [typed, worker-needs-you]\n").speech().spoken())
                .isEqualTo(new SpokenKinds(Set.of(TurnKind.TYPED, TurnKind.WORKER_NEEDS_YOU)));
        assertThat(configurationOf("speech:\n  speaks: upkeep\n").speech().spoken()).isEqualTo(new SpokenKinds(Set.of(TurnKind.UPKEEP)));
    }

    @Test
    void readsTheTwoChoicesOfTurnsAsTheTypedKindAloneAndAsEveryKind() throws IOException {
        assertThat(configurationOf("speech:\n  speaks: typed-turns\n").speech().spoken()).isEqualTo(SpokenKinds.TYPED_ALONE);
        assertThat(configurationOf("speech:\n  speaks: every-turn\n").speech().spoken()).isEqualTo(SpokenKinds.EVERY_KIND);
    }

    @Test
    void refusesAKindOfReplyThereIsNotAndAListThatNamesNone() throws IOException {
        assertThatThrownBy(() -> configurationOf("speech:\n  speaks: [typed, some-news]\n").speech())
                .isInstanceOf(InvalidConfiguration.class).hasMessageEndingWith("speech.speaks holds \"some-news\", which is no kind of reply; the kinds are"
                        + " typed, worker-needs-you, worker-done, other-news, follow-up, upkeep.");
        assertThatThrownBy(() -> configurationOf("speech:\n  speaks: []\n").speech())
                .isInstanceOf(InvalidConfiguration.class).hasMessageEndingWith("speech.speaks names no kind of reply; name one or more of typed,"
                        + " worker-needs-you, worker-done, other-news, follow-up, upkeep, or switch speech off with edi speech off.");
    }

    @Test
    void keepsTheKindsChosenWhenAnotherSettingOfSpeechChanges() throws IOException {
        PersonalConfiguration configuration = configurationOf("speech:\n  enabled: true\n  speaks: [typed, worker-needs-you]\n");

        configuration.changeSpeech(SpeechChange.switchingTo(false));

        assertThat(configuration.speech()).isEqualTo(new SpeechSettings(false, new SpokenKinds(Set.of(TurnKind.TYPED, TurnKind.WORKER_NEEDS_YOU)),
                Delivery.SETTLED));
    }

    @Test
    void switchesSpeechIntoAHomeWithoutAConfiguration() throws IOException {
        PersonalConfiguration absent = new PersonalConfiguration(new EdiHome(home));

        absent.changeSpeech(SpeechChange.switchingTo(true));

        assertThat(Files.readString(home.resolve("config/personal.yaml"))).isEqualTo("speech:\n  enabled: true\n");
        assertThat(absent.speech().on()).isTrue();
    }

    @Test
    void switchesSpeechWhereItStandsAndKeepsTheRestAsWritten() throws IOException {
        String before = "# The captain's own settings\nidentity:\n  address: Skipper # short\n";
        String after = "\n# Presence follows\npresence:\n  quietBatch: PT10M\n";
        PersonalConfiguration configuration = configurationOf(before + "speech:\n  enabled: true\n  speaks: every-turn\n" + after);

        configuration.changeSpeech(SpeechChange.switchingTo(false));

        assertThat(Files.readString(home.resolve("config/personal.yaml"))).isEqualTo(before + "speech:\n  enabled: false\n  speaks: every-turn\n" + after);
        assertThat(configuration.speech()).isEqualTo(new SpeechSettings(false, SpokenKinds.EVERY_KIND, Delivery.SETTLED));
    }

    @Test
    void speaksInTheSettledDeliveryWhereNothingElseIsSet() throws IOException {
        assertThat(configurationOf("speech:\n  enabled: true\n").speech().delivery()).isEqualTo(Delivery.SETTLED);
        assertThat(new PersonalConfiguration(new EdiHome(home)).speech().delivery()).isEqualTo(Delivery.SETTLED);
    }

    @Test
    void readsEachSettingOfTheDeliveryThatIsWritten() throws IOException {
        PersonalConfiguration configuration = configurationOf("speech:\n  voice: bm_george\n  speed: 1.2\n  melody: 1\n  pitch: 1.5\n  effect: 0\n"
                + "  character: circuitry\n  longestSpoken: 900\n");

        assertThat(configuration.speech().delivery())
                .isEqualTo(new Delivery(SpeechVoice.BM_GEORGE, 1.2, 1, 1.5, 0, EffectCharacter.CIRCUITRY, new LongestSpoken(900)));
    }

    @Test
    void readsALongestSpokenUpToTenThousandCharacters() throws IOException {
        assertThat(configurationOf("speech:\n  longestSpoken: 10000\n").speech().delivery().longest()).isEqualTo(new LongestSpoken(10_000));
    }

    @Test
    void refusesADeliveryOutsideWhatSpeechCanSpeakNamingTheRange() throws IOException {
        assertThatThrownBy(() -> configurationOf("speech:\n  speed: 3\n").speech())
                .isInstanceOf(InvalidConfiguration.class).hasMessageEndingWith("Speech's speed runs from 0.5 to 2, not 3.");
        assertThatThrownBy(() -> configurationOf("speech:\n  longestSpoken: 10001\n").speech())
                .isInstanceOf(InvalidConfiguration.class).hasMessageEndingWith("Speech's longest spoken length runs from 100 to 10000, not 10001.");
        assertThatThrownBy(() -> configurationOf("speech:\n  voice: af_heart\n").speech())
                .isInstanceOf(InvalidConfiguration.class).hasMessageEndingWith("Speech speaks in one of the British voices bf_alice, bf_emma, bf_isabella,"
                        + " bf_lily, bm_daniel, bm_fable, bm_george, bm_lewis, not \"af_heart\".");
    }

    @Test
    void keepsOnlyTheSettingsChangedBesideTheRestOfTheSection() throws IOException {
        PersonalConfiguration configuration = configurationOf("identity:\n  address: Skipper\nspeech:\n  enabled: true\n  speaks: every-turn\n");

        configuration.changeSpeech(SpeechChange.parse(Optional.empty(), List.of("pitch", "-1", "character", "even", "longestSpoken", "800")));

        assertThat(Files.readString(home.resolve("config/personal.yaml"))).isEqualTo("identity:\n  address: Skipper\nspeech:\n  enabled: true\n"
                + "  speaks: every-turn\n  pitch: -1.0\n  character: even\n  longestSpoken: 800\n");
        assertThat(configuration.speech())
                .isEqualTo(new SpeechSettings(true, SpokenKinds.EVERY_KIND, new Delivery(SpeechVoice.BF_EMMA, 0.9, 1.7, -1, 1.5, EffectCharacter.EVEN,
                        new LongestSpoken(800))));
    }

    @Test
    void refusesAChangeOutsideWhatSpeechCanSpeakAndKeepsTheFileAsItWas() throws IOException {
        PersonalConfiguration configuration = configurationOf("speech:\n  enabled: true\n");

        assertThatThrownBy(() -> configuration.changeSpeech(SpeechChange.parse(Optional.of(false), List.of("effect", "2.5"))))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Speech's effect strength runs from 0 to 2, not 2.5.");
        assertThat(Files.readString(home.resolve("config/personal.yaml"))).isEqualTo("speech:\n  enabled: true\n");
    }

    @Test
    void switchesSpeechOffEvenWhenASettingWrittenByHandIsOutOfRange() throws IOException {
        PersonalConfiguration configuration = configurationOf("speech:\n  enabled: true\n  speed: 9\n");

        configuration.changeSpeech(SpeechChange.switchingTo(false));

        assertThat(Files.readString(home.resolve("config/personal.yaml"))).isEqualTo("speech:\n  enabled: false\n  speed: 9\n");
    }

    @Test
    void refusesToSwitchSpeechInAConfigurationItCannotRead() throws IOException {
        PersonalConfiguration configuration = configurationOf("speech: loud\n");

        assertThatThrownBy(() -> configuration.changeSpeech(SpeechChange.switchingTo(true))).isInstanceOf(InvalidConfiguration.class);
        assertThat(Files.readString(home.resolve("config/personal.yaml"))).isEqualTo("speech: loud\n");
    }

    @Test
    void refusesAPresenceItCannotRead() {
        assertThatThrownBy(() -> configurationOf("presence:\n  autoQuietAfter: soon\n").presence())
                .isInstanceOf(InvalidConfiguration.class).hasMessageContaining("which is not a duration such as PT15M");
        assertThatThrownBy(() -> configurationOf("presence:\n  autoQuietAfter: -PT1M\n").presence())
                .isInstanceOf(InvalidConfiguration.class).hasMessageContaining("never negative");
    }

    @Test
    void readsAZeroAutoQuietAfterAsQuietOnSilenceTurnedOff() throws IOException {
        assertThat(configurationOf("presence:\n  autoQuietAfter: PT0S\n").presence().quietsOnSilence()).isFalse();
        assertThat(configurationOf("presence:\n  quietBatch: PT10M\n").presence().quietsOnSilence()).isTrue();
    }

    @Test
    void writesTheAddressWordOnlyIntoAHomeWithoutAConfiguration() throws IOException {
        assertThat(new PersonalConfiguration(new EdiHome(home)).contentAddressing(CaptainAddress.DEFAULT)).isEqualTo("identity:\n  address: Commander\n");
        assertThat(configurationOf("presence:\n  quietBatch: PT10M\n").contentAddressing(CaptainAddress.DEFAULT))
                .isEqualTo("presence:\n  quietBatch: PT10M\n");
    }

    @Test
    void readsAPersonalityThatNamesSomeScalesOnTopOfBalanced() throws IOException {
        CaptainsPersonality personality = configurationOf("edi-personality:\n  humour: 2\n  formality: 5\n  demo:\n    humour: 4\n").personality();

        assertThat(personality.own()).isEqualTo(Personality.of(2, 5, 3, 3, 3, 3, 3, 3, 3));
        assertThat(personality.demo()).isEqualTo(new PersonalityOverride(Map.of(Scale.HUMOUR, Level.of(4))));
    }

    @Test
    void readsScalesAndTheDemoWhateverTheirCase() throws IOException {
        CaptainsPersonality personality = configurationOf("edi-personality:\n  Humour: 2\n  Demo:\n    Humour: 4\n").personality();

        assertThat(personality.own()).isEqualTo(Personality.of(2, 3, 3, 3, 3, 3, 3, 3, 3));
        assertThat(personality.demo()).isEqualTo(new PersonalityOverride(Map.of(Scale.HUMOUR, Level.of(4))));
    }

    @Test
    void refusesAPersonalityItCannotRead() {
        assertThatThrownBy(() -> configurationOf("edi-personality:\n  humour: 8\n").personality())
                .isInstanceOf(InvalidConfiguration.class).hasMessageEndingWith("edi-personality.humour holds 8, which is not a level from 1 to 5; write a level from 1 to 5 there, or remove the levels from the edi-personality section, keeping its examples, to start from Balanced.");
        assertThatThrownBy(() -> configurationOf("edi-personality:\n  demo:\n    formality: 0\n").personality())
                .isInstanceOf(InvalidConfiguration.class).hasMessageEndingWith("edi-personality.demo.formality holds 0, which is not a level from 1 to 5; write a level from 1 to 5 there, or remove the levels from the edi-personality section, keeping its examples, to start from Balanced.");
        assertThatThrownBy(() -> configurationOf("edi-personality:\n  humour: dry\n").personality())
                .isInstanceOf(InvalidConfiguration.class).hasMessageEndingWith("edi-personality.humour holds \"dry\", which is not a level from 1 to 5; write a level from 1 to 5 there, or remove the levels from the edi-personality section, keeping its examples, to start from Balanced.");
        assertThatThrownBy(() -> configurationOf("edi-personality:\n  humor: 2\n").personality())
                .isInstanceOf(InvalidConfiguration.class).hasMessageContaining("humor is not a personality scale");
        assertThatThrownBy(() -> configurationOf("edi-personality:\n  humour: 3\n  Humour: 4\n").personality())
                .isInstanceOf(InvalidConfiguration.class).hasMessageEndingWith("edi-personality names humour twice; name each scale once.");
        assertThatThrownBy(() -> configurationOf("edi-personality:\n  demo:\n    formality: 4\n    Formality: 2\n").personality())
                .isInstanceOf(InvalidConfiguration.class).hasMessageEndingWith("edi-personality.demo names formality twice; name each scale once.");
        assertThatThrownBy(() -> configurationOf("edi-personality:\n  demo:\n    formality: 4\n  Demo:\n    formality: 2\n").personality())
                .isInstanceOf(InvalidConfiguration.class).hasMessageEndingWith("edi-personality names demo twice; name the demo once.");
        assertThatThrownBy(() -> configurationOf("edi-personality: lively\n").personality())
                .isInstanceOf(InvalidConfiguration.class).hasMessageEndingWith("edi-personality holds the personality's scales and their levels, such as humour: 3.");
        assertThatThrownBy(() -> configurationOf("edi-personality:\n  demo: 4\n").personality())
                .isInstanceOf(InvalidConfiguration.class).hasMessageEndingWith("edi-personality.demo holds the scales a demo overrides, such as formality: 4.");
    }

    @Test
    void writesTheChosenPersonalityIntoAHomeWithoutAConfiguration() throws IOException {
        PersonalConfiguration absent = new PersonalConfiguration(new EdiHome(home));

        absent.choose(CaptainsPersonality.UNCHOSEN.changedBy(Preset.PLAIN));

        assertThat(Files.readString(home.resolve("config/personal.yaml"))).isEqualTo(PLAIN_SECTION);
        assertThat(absent.personality().own()).isEqualTo(Preset.PLAIN.personality());
    }

    @Test
    void appendsThePersonalityAndKeepsEverythingElseAsWritten() throws IOException {
        String written = "# The captain's own settings\nidentity:\n  address: Skipper # short\npresence:\n  quietBatch: PT10M";
        PersonalConfiguration configuration = configurationOf(written);

        configuration.choose(CaptainsPersonality.UNCHOSEN.changedBy(Preset.PLAIN));

        assertThat(Files.readString(home.resolve("config/personal.yaml"))).isEqualTo(written + "\n" + PLAIN_SECTION);
    }

    @Test
    void replacesThePersonalityWhereItStandsAndKeepsTheRestAsWritten() throws IOException {
        String before = "identity:\n  address: Skipper # short\n";
        String after = "\n# Presence follows\npresence:\n  quietBatch: PT10M\n";
        PersonalConfiguration configuration = configurationOf(before + "edi-personality:\n  # dry, please\n  humour: 2\n" + after);

        configuration.choose(configuration.personality().changedBy(Preset.PLAIN));

        assertThat(Files.readString(home.resolve("config/personal.yaml"))).isEqualTo(before + PLAIN_SECTION + after);
    }

    @Test
    void rewritesTheWholeConfigurationWhenThePersonalityIsNotWrittenAsABlock() throws IOException {
        PersonalConfiguration configuration = configurationOf("identity:\n  address: Skipper\nedi-personality: {humour: 2}\n");

        configuration.choose(configuration.personality().changedBy(Preset.PLAIN));

        assertThat(Files.readString(home.resolve("config/personal.yaml"))).isEqualTo("identity:\n  address: Skipper\n" + PLAIN_SECTION);
    }

    @Test
    void readsTheCaptainsExamplesWithTheirTraitsMoodAndDay() throws IOException {
        PersonalConfiguration configuration = configurationOf(PLAIN_SECTION + TWO_EXAMPLES);

        assertThat(configuration.examples().inOrderKept()).containsExactly(LAMP, KETTLE);
        assertThat(configuration.personality().own()).isEqualTo(Preset.PLAIN.personality());
    }

    @Test
    void keepsTheExamplesWhenTheLevelsChange() throws IOException {
        PersonalConfiguration configuration = configurationOf("identity:\n  address: Skipper\n" + PLAIN_SECTION + TWO_EXAMPLES);

        configuration.choose(configuration.personality().changedBy(Preset.BALANCED));

        assertThat(configuration.examples().inOrderKept()).containsExactly(LAMP, KETTLE);
        assertThat(configuration.personality().own()).isEqualTo(Preset.BALANCED.personality());
    }

    @Test
    void writesTheExamplesBelowTheLevelsAndKeepsTheRestAsWritten() throws IOException {
        String before = "identity:\n  address: Skipper # short\n";
        String after = "\n# Presence follows\npresence:\n  quietBatch: PT10M\n";
        PersonalConfiguration configuration = configurationOf(before + PLAIN_SECTION + after);

        configuration.keep(new CaptainsExamples(List.of(LAMP, KETTLE)));

        assertThat(Files.readString(home.resolve("config/personal.yaml"))).isEqualTo(before + PLAIN_SECTION + TWO_EXAMPLES + after);
    }

    @Test
    void keepsExamplesWithoutChoosingAPersonality() throws IOException {
        PersonalConfiguration configuration = configurationOf("identity:\n  address: Skipper\n");

        configuration.keep(new CaptainsExamples(List.of(LAMP)));

        assertThat(configuration.personality()).isEqualTo(CaptainsPersonality.UNCHOSEN);
        assertThat(configuration.examples().inOrderKept()).containsExactly(LAMP);
        assertThat(Files.readString(home.resolve("config/personal.yaml"))).startsWith("identity:\n  address: Skipper\nedi-personality:\n  examples:\n");
    }

    @Test
    void removesTheSectionWhenTheLastExampleOfAnUnchosenPersonalityIsForgotten() throws IOException {
        String written = "# The captain's own settings\nidentity:\n  address: Skipper # short\n";
        PersonalConfiguration configuration = configurationOf(written);
        configuration.keep(new CaptainsExamples(List.of(LAMP)));

        configuration.keep(CaptainsExamples.NONE);
        assertThat(Files.readString(home.resolve("config/personal.yaml"))).isEqualTo(written);

        configuration.keep(new CaptainsExamples(List.of(LAMP)));
        assertThat(Files.readString(home.resolve("config/personal.yaml"))).startsWith(written + "edi-personality:\n  examples:\n");
    }

    @Test
    void leavesNoSectionBehindWhenTheConfigurationHeldOnlyItsLastExample() throws IOException {
        PersonalConfiguration configuration = configurationOf("edi-personality:\n" + TWO_EXAMPLES);

        configuration.keep(CaptainsExamples.NONE);

        assertThat(Files.readString(home.resolve("config/personal.yaml"))).doesNotContain("edi-personality");
        assertThat(configuration.personality()).isEqualTo(CaptainsPersonality.UNCHOSEN);
        assertThat(configuration.examples()).isEqualTo(CaptainsExamples.NONE);
    }

    @Test
    void readsNoExamplesWithoutTheList() throws IOException {
        assertThat(configurationOf(PLAIN_SECTION).examples()).isEqualTo(CaptainsExamples.NONE);
        assertThat(configurationOf("identity:\n  address: Skipper\n").examples()).isEqualTo(CaptainsExamples.NONE);
    }

    @Test
    void refusesExamplesItCannotRead() {
        assertThatThrownBy(() -> configurationOf("edi-personality:\n  examples: the lamp\n").examples())
                .isInstanceOf(InvalidConfiguration.class)
                .hasMessageEndingWith("edi-personality.examples holds a list of the captain's exchanges, each with said, fit, traits, mood and added.");
        assertThatThrownBy(() -> configurationOf("edi-personality:\n  examples:\n    - said: Lamp?\n      fit: Lamp.\n      traits: [wit]\n"
                + "      added: 2026-12-18\n").examples())
                .hasMessageEndingWith("edi-personality.examples, example 1, is refused: wit is not a personality scale; the scales are humour, formality,"
                        + " verbosity, warmth, directness, initiative, depth, enthusiasm, flavour.");
        assertThatThrownBy(() -> configurationOf("edi-personality:\n  examples:\n    - said: Lamp?\n      fit: Lamp.\n      traits: [humour]\n"
                + "      mood: playful\n      added: 2026-12-18\n").examples())
                .hasMessageContaining("example 1, is refused: playful is not a mood;");
        assertThatThrownBy(() -> configurationOf("edi-personality:\n  examples:\n    - said: Lamp?\n      fit: Lamp.\n      traits: [humour]\n"
                + "      added: yesterday\n").examples())
                .hasMessageEndingWith("example 1, is refused: added holds yesterday, which is not a day such as 2026-12-16.");
        assertThatThrownBy(() -> configurationOf("edi-personality:\n  examples:\n    - said: Lamp?\n      traits: [humour]\n"
                + "      added: 2026-12-18\n").examples())
                .hasMessageEndingWith("example 1, is refused: An example holds the reply that fit the captain's line.");
    }

    @Test
    void readsTheLevelsWhileAnExampleIsRefused() throws IOException {
        PersonalConfiguration configuration = configurationOf(PLAIN_SECTION + "  examples: the lamp\n");

        assertThat(configuration.personality().own()).isEqualTo(Preset.PLAIN.personality());
    }

    private PersonalConfiguration configurationOf(String content) throws IOException {
        Files.createDirectories(home.resolve("config"));
        Files.writeString(home.resolve("config/personal.yaml"), content);
        return new PersonalConfiguration(new EdiHome(home));
    }
}
