package io.github.ythibos.edi.web.personality;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.personality.PersonalityInForce;
import io.github.ythibos.edi.domain.personality.AddressPlacement;
import io.github.ythibos.edi.domain.personality.Addressing;
import io.github.ythibos.edi.domain.personality.Level;
import io.github.ythibos.edi.domain.personality.LevelDescription;
import io.github.ythibos.edi.domain.personality.Likelihood;
import io.github.ythibos.edi.domain.personality.MessageContext;
import io.github.ythibos.edi.domain.personality.Personality;
import io.github.ythibos.edi.domain.personality.PersonalityOverride;
import io.github.ythibos.edi.domain.personality.Scale;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import io.github.ythibos.edi.web.text.TextPresenter;

@Component
public class PersonalityText implements TextPresenter<PersonalityInForce> {

    private static final String BAD_NEWS_DEFINED = "Bad news is a worker or check that failed and will not recover alone, a blocker that needs the captain,"
            + " lost or discarded work, a security finding, a usage limit or a missed deadline, never a status report, an open decision"
            + " or a red check a worker is fixing; ";

    @Override
    public Class<PersonalityInForce> presents() {
        return PersonalityInForce.class;
    }

    @Override
    public String text(PersonalityInForce personality) {
        return String.join("\n", lines(personality)) + "\n\n" + String.join("\n", table(personality.speaking())) + "\n";
    }

    public List<String> lines(PersonalityInForce personality) {
        List<String> lines = new ArrayList<>(List.of(introLine(personality)));
        lines.addAll(choiceToOffer(personality));
        lines.addAll(scaleSentences(personality.speaking(), personality.address()));
        lines.add(addressLine(personality.address(), personality.speaking().addressing()));
        lines.add(badNewsLine(personality.speaking()));
        return lines;
    }

    private static List<String> table(Personality personality) {
        List<String> rows = new ArrayList<>(List.of("| Scale | Level | Words |", "|---|---|---|"));
        for (Scale scale : Scale.values()) {
            rows.add("| " + scale.word() + " | " + personality.levelOf(scale).value() + " | " + levelWords(scale, personality.levelOf(scale)) + " |");
        }
        return rows;
    }

    static String levelWords(Scale scale, Level level) {
        return scale.description().at(level).words();
    }

    private static String introLine(PersonalityInForce personality) {
        String heading = personality.demoHolds() ? "Personality for the demo: " : "Personality: ";
        return heading + "you speak at these levels; edi-personality says how they combine.";
    }

    private static List<String> choiceToOffer(PersonalityInForce personality) {
        return personality.captains().isChosen() ? List.of()
                : List.of("No personality is chosen yet, so Balanced applies: offer the captain the presets in this session (edi-personality).");
    }

    private static List<String> scaleSentences(Personality personality, CaptainAddress address) {
        return Arrays.stream(Scale.values()).map(scale -> scaleSentence(scale, personality.levelOf(scale), address)).toList();
    }

    private static String scaleSentence(Scale scale, Level level, CaptainAddress address) {
        LevelDescription description = scale.description().at(level);
        return capitalised(scale.word()) + " - " + description.words() + "; for example \"" + exampleSaidTo(description, address) + "\".";
    }

    private static String capitalised(String word) {
        return word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1);
    }

    private static String exampleSaidTo(LevelDescription description, CaptainAddress address) {
        return description.exampleAsSaid().replace(CaptainAddress.DEFAULT.word(), address.word());
    }

    private static String addressLine(CaptainAddress address, Addressing addressing) {
        String heading = "Address word \"" + address.word() + "\": ";
        if (addressing.isNever()) {
            return heading + "never.";
        }
        return heading + howOften(addressing) + "; it goes " + where(addressing) + ".";
    }

    static String howOften(Addressing addressing) {
        Map<Likelihood, List<String>> contextsByLikelihood = new LinkedHashMap<>();
        for (MessageContext context : MessageContext.values()) {
            contextsByLikelihood.computeIfAbsent(addressing.in(context), _ -> new ArrayList<>()).add(contextWords(context));
        }
        return contextsByLikelihood.entrySet().stream()
                .map(often -> likelihoodWords(often.getKey()) + " with " + alternatives(often.getValue()))
                .collect(Collectors.joining("; "));
    }

    private static String where(Addressing addressing) {
        return addressing.preferredPlace()
                .map(preferred -> "preferably " + placeWords(preferred) + ", else " + placesWords(addressing.places().stream().filter(place -> place != preferred).toList()))
                .orElseGet(() -> placesWords(addressing.places()));
    }

    private static String contextWords(MessageContext context) {
        return switch (context) {
            case BAD_NEWS -> "bad news";
            case DECISION_NEEDED -> "a decision needed";
            case FIRST_MESSAGE -> "the session's first message";
            case GOOD_NEWS -> "good news";
            case STATUS_REPORT -> "a status report";
            case NOTHING_TO_REPORT -> "nothing to report";
        };
    }

    private static String likelihoodWords(Likelihood likelihood) {
        return switch (likelihood) {
            case NEVER -> "never";
            case RARELY -> "rarely";
            case SOMETIMES -> "sometimes";
            case USUALLY -> "usually";
            case ALMOST_ALWAYS -> "almost always";
        };
    }

    private static String alternatives(List<String> words) {
        if (words.size() == 1) {
            return words.getFirst();
        }
        return String.join(", ", words.subList(0, words.size() - 1)) + " or " + words.getLast();
    }

    private static String placeWords(AddressPlacement placement) {
        return switch (placement) {
            case OPENING_THE_MESSAGE -> "at the start of the message";
            case OPENING_A_LATER_SENTENCE -> "at the start of a later sentence";
            case CLOSING_TAG -> "as a closing tag";
        };
    }

    private static String placesWords(List<AddressPlacement> places) {
        return alternatives(places.stream().map(PersonalityText::placeWords).toList());
    }

    private static String badNewsLine(Personality personality) {
        return BAD_NEWS_DEFINED + "its own sentences are said plainly, at " + plainRegister(personality.forBadNews())
                + ", never softened and never \"Acknowledged\"; the replies after it keep the levels above.";
    }

    private static String plainRegister(PersonalityOverride forBadNews) {
        return forBadNews.levels().entrySet().stream()
                .map(railed -> railed.getKey().word() + " (" + levelWords(railed.getKey(), railed.getValue()) + ")")
                .collect(Collectors.joining(", "));
    }
}
