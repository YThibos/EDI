package io.github.ythibos.edi.web.personality;

import java.util.stream.Collectors;

import io.github.ythibos.edi.application.personality.PersonalityInForce;
import io.github.ythibos.edi.domain.personality.Addressing;
import io.github.ythibos.edi.domain.personality.Level;
import io.github.ythibos.edi.domain.personality.Personality;
import io.github.ythibos.edi.domain.personality.Scale;

final class PersonalityReminderText {

    private static final String BAD_NEWS = "Bad news is said plainly where it stands and sets the tone of nothing after it; a status report is not bad news.";

    private PersonalityReminderText() {
    }

    static String of(PersonalityInForce personality) {
        return String.join("\n", voiceLine(personality), addressLine(personality), BAD_NEWS);
    }

    static String unreadable(String refusal) {
        return "Your voice cannot be read, so tell the captain and speak at the middle of every scale until it is repaired: " + refusal;
    }

    private static String voiceLine(PersonalityInForce personality) {
        return voiceHeading(personality) + wordsOf(personality.speaking()) + ".";
    }

    private static String voiceHeading(PersonalityInForce personality) {
        return personality.demoHolds() ? "Your voice for the demo in this reply: " : "Your voice in this reply: ";
    }

    private static String wordsOf(Personality personality) {
        return personality.levels().entrySet().stream()
                .map(level -> level.getKey().word() + " - " + wordsAt(level.getKey(), level.getValue()))
                .collect(Collectors.joining("; "));
    }

    private static String wordsAt(Scale scale, Level level) {
        return scale.description().at(level).words();
    }

    private static String addressLine(PersonalityInForce personality) {
        return "Address word \"" + personality.address().word() + "\": " + addressUse(personality.speaking().addressing()) + ".";
    }

    private static String addressUse(Addressing addressing) {
        return addressing.isNever() ? "never" : PersonalityText.howOften(addressing);
    }
}
