package io.github.ythibos.edi.web.personality;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.application.personality.PersonalityInForce;
import io.github.ythibos.edi.domain.personality.CaptainsPersonality;
import io.github.ythibos.edi.domain.personality.Personality;
import io.github.ythibos.edi.domain.personality.PersonalityOverride;
import io.github.ythibos.edi.domain.status.CaptainAddress;

class PersonalityTextTest {

    private static final boolean NO_DEMO = false;
    private static final CaptainsPersonality BRIDGE = chosen(Personality.of(2, 5, 3, 4, 3, 4, 3, 4, 4));

    private final PersonalityText text = new PersonalityText();

    @Test
    void namesThePersonalityTheAddressWordAndTheBadNewsRail() {
        assertThat(text.text(new PersonalityInForce(CaptainAddress.DEFAULT, BRIDGE, NO_DEMO))).isEqualTo("""
                Personality: humour 2, formality 5, verbosity 3, warmth 4, directness 3, initiative 4, depth 3, enthusiasm 4, flavour 4; \
                edi-personality says what each level means.
                Address word "Commander": almost always with bad news, a decision needed or the session's first message; usually with good news; \
                sometimes with a status report or nothing to report; it goes at the start of the message or at the start of a later sentence.
                Bad news: humour 1, formality 5, verbosity 3, warmth 4, directness 4, initiative 4, depth 3, enthusiasm 1, flavour 2, \
                and never "Acknowledged".
                """);
    }

    @Test
    void offersThePresetsWhileThePersonalityIsBalancedByDefault() {
        assertThat(text.lines(new PersonalityInForce(new CaptainAddress("Skipper"), CaptainsPersonality.UNCHOSEN, NO_DEMO))).containsExactly(
                "Personality: humour 3, formality 3, verbosity 3, warmth 3, directness 3, initiative 3, depth 3, enthusiasm 3, flavour 3;"
                        + " edi-personality says what each level means.",
                "No personality is chosen yet, so Balanced applies: offer the captain the presets in this session (edi-personality).",
                "Address word \"Skipper\": usually with bad news, a decision needed or the session's first message; sometimes with good news;"
                        + " rarely with a status report or nothing to report; it goes at the start of the message, at the start of a later sentence"
                        + " or as a closing tag.",
                "Bad news: humour 1, formality 3, verbosity 3, warmth 3, directness 4, initiative 3, depth 3, enthusiasm 1, flavour 2,"
                        + " and never \"Acknowledged\".");
    }

    @Test
    void speaksWithTheDemoOverrideWhileADemoHolds() {
        assertThat(text.lines(new PersonalityInForce(CaptainAddress.DEFAULT, BRIDGE, true)).getFirst()).isEqualTo(
                "Personality for the demo: humour 3, formality 4, verbosity 3, warmth 4, directness 3, initiative 4, depth 3, enthusiasm 4, flavour 4;"
                        + " edi-personality says what each level means.");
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

    private static CaptainsPersonality chosen(Personality personality) {
        return new CaptainsPersonality(Optional.of(personality), PersonalityOverride.SHIPPED_DEMO);
    }
}
