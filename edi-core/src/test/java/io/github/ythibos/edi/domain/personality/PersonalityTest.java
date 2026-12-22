package io.github.ythibos.edi.domain.personality;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class PersonalityTest {

    private static final Personality BRIDGE = Personality.of(2, 5, 3, 4, 3, 4, 3, 4, 4);

    @Test
    void setsEveryScaleFromOneToFive() {
        assertThat(BRIDGE.levelOf(Scale.FORMALITY)).isEqualTo(Level.of(5));
        assertThatThrownBy(() -> Level.of(0)).hasMessage("A personality level runs from 1 to 5, not 0.");
        assertThatThrownBy(() -> Level.of(6)).hasMessage("A personality level runs from 1 to 5, not 6.");
        assertThatThrownBy(() -> new Personality(Map.of(Scale.HUMOUR, Level.of(2))))
                .hasMessage("A personality sets every scale; this one lacks formality, verbosity, warmth, directness, initiative, depth, enthusiasm, flavour.");
    }

    @Test
    void bringsBadNewsWithoutHumourOrEnthusiasmAndWithDirectness() {
        Personality lively = Personality.of(5, 2, 1, 4, 5, 1, 3, 5, 1);
        Personality plain = Preset.PLAIN.personality();

        assertThat(BRIDGE.overriddenBy(BRIDGE.forBadNews())).isEqualTo(Personality.of(1, 5, 3, 4, 4, 4, 3, 1, 2));
        assertThat(lively.overriddenBy(lively.forBadNews())).isEqualTo(Personality.of(1, 2, 2, 4, 5, 1, 3, 1, 1));
        assertThat(plain.overriddenBy(plain.forBadNews())).isEqualTo(plain);
        assertThat(BRIDGE.forBadNews().levels()).containsOnlyKeys(Scale.HUMOUR, Scale.VERBOSITY, Scale.DIRECTNESS, Scale.ENTHUSIASM, Scale.FLAVOUR);
    }

    @Test
    void takesTheLevelsAnOverrideNamesAndKeepsTheRest() {
        assertThat(BRIDGE.overriddenBy(PersonalityOverride.SHIPPED_DEMO)).isEqualTo(Personality.of(3, 4, 3, 4, 3, 4, 3, 4, 4));
    }

    @Test
    void setsTheMiddleOfEveryScaleWhenBalanced() {
        assertThat(Preset.BALANCED.personality().levels().values()).containsOnly(Level.of(3));
    }

    @Test
    void speaksBalancedUntilTheCaptainChoosesAndOverridesItForADemo() {
        CaptainsPersonality chosen = CaptainsPersonality.UNCHOSEN.changedBy(PersonalityChange.parse(List.of("humour", "4")));

        assertThat(CaptainsPersonality.UNCHOSEN.isChosen()).isFalse();
        assertThat(CaptainsPersonality.UNCHOSEN.speaking(false)).isEqualTo(Preset.BALANCED.personality());
        assertThat(chosen).isEqualTo(new CaptainsPersonality(Optional.of(Personality.of(4, 3, 3, 3, 3, 3, 3, 3, 3)), PersonalityOverride.SHIPPED_DEMO));
        assertThat(chosen.speaking(true)).isEqualTo(Personality.of(3, 4, 3, 3, 3, 3, 3, 3, 4));
        assertThat(chosen.changedBy(Preset.PLAIN).own()).isEqualTo(Preset.PLAIN.personality());
    }
}
