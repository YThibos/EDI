package io.github.ythibos.edi.web.personality;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.application.personality.PersonalityInForce;
import io.github.ythibos.edi.domain.personality.CaptainsPersonality;
import io.github.ythibos.edi.domain.personality.Level;
import io.github.ythibos.edi.domain.personality.Personality;
import io.github.ythibos.edi.domain.personality.PersonalityOverride;
import io.github.ythibos.edi.domain.personality.Scale;
import io.github.ythibos.edi.domain.status.CaptainAddress;

class PersonalityReminderTextTest {

    private static final int LONGEST_REMINDER = 900;
    private static final boolean NO_DEMO = false;

    @Test
    void namesEachTraitsWordsTheAddressWordsUseAndTheReachOfBadNews() {
        assertThat(PersonalityReminderText.of(new PersonalityInForce(CaptainAddress.DEFAULT, CaptainsPersonality.UNCHOSEN, NO_DEMO))).isEqualTo("""
                Your voice in this reply: \
                humour - fairly humorous: wit woven into the news, the captain's banter answered in kind, an emoticon now and then; \
                formality - neutral and professional; \
                verbosity - plus the evidence; \
                warmth - credits the captain's part; \
                directness - recommends, with the reason; \
                initiative - offers one next step; \
                depth - names the checks; \
                enthusiasm - measured; \
                flavour - the calm ship's intelligence at the close.
                Address word "Commander": usually with bad news, a decision needed or the session's first message; \
                sometimes with good news; rarely with a status report or nothing to report.
                Bad news is said plainly where it stands and sets the tone of nothing after it; a status report is not bad news.""");
    }

    @Test
    void speaksTheLevelsOfTheDemoWhileADemoHolds() {
        PersonalityInForce duringTheDemo = new PersonalityInForce(CaptainAddress.DEFAULT, chosen(Personality.of(2, 3, 3, 3, 3, 3, 3, 3, 3)), true);

        assertThat(PersonalityReminderText.of(duringTheDemo))
                .startsWith("Your voice for the demo in this reply: humour - fairly humorous:")
                .contains("formality - formal: no contractions, measured words;");
    }

    @Test
    void keepsTheAddressWordOutAtTheLowestFormality() {
        PersonalityInForce casual = new PersonalityInForce(new CaptainAddress("Skipper"), chosen(Personality.of(3, 1, 3, 3, 3, 3, 3, 3, 3)), NO_DEMO);

        assertThat(PersonalityReminderText.of(casual)).contains("\nAddress word \"Skipper\": never.\n");
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5})
    void staysWithinItsBudgetWhateverTheFormality(int formality) {
        PersonalityInForce longest = new PersonalityInForce(CaptainAddress.DEFAULT, chosen(withTheLongestWordsAtEveryScaleButFormality(formality)), NO_DEMO);

        assertThat(PersonalityReminderText.of(longest)).hasSizeLessThanOrEqualTo(LONGEST_REMINDER);
    }

    private static Personality withTheLongestWordsAtEveryScaleButFormality(int formality) {
        Map<Scale, Level> levels = new EnumMap<>(Scale.class);
        for (Scale scale : Scale.values()) {
            levels.put(scale, scale == Scale.FORMALITY ? Level.of(formality) : levelWithTheLongestWords(scale));
        }
        return new Personality(levels);
    }

    private static Level levelWithTheLongestWords(Scale scale) {
        return scale.description().levels().stream().max(Comparator.comparingInt(description -> description.words().length())).orElseThrow().level();
    }

    private static CaptainsPersonality chosen(Personality personality) {
        return new CaptainsPersonality(Optional.of(personality), PersonalityOverride.SHIPPED_DEMO);
    }
}
