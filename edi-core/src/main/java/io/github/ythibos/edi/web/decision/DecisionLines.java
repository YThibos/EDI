package io.github.ythibos.edi.web.decision;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.decision.CaptainAnswer;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.web.text.Moments;
import io.github.ythibos.edi.web.text.Words;

@Component
public class DecisionLines {

    private static final String INDENT = "  ";

    private final Moments moments;

    public DecisionLines(Moments moments) {
        this.moments = moments;
    }

    public List<String> of(Decision decision) {
        List<String> lines = new ArrayList<>();
        lines.add(decision.number() + "  " + decision.task() + "  " + decision.card().title());
        lines.addAll(cardLines(decision.card()));
        if (!decision.isOpen()) {
            lines.addAll(answerLines(decision.answer()));
        }
        return lines;
    }

    private static List<String> cardLines(DecisionCard card) {
        List<String> lines = new ArrayList<>();
        if (!card.context().isEmpty()) {
            lines.add(Words.indented(card.context(), INDENT));
        }
        card.options().forEach(option -> lines.add(INDENT + "(" + option.key() + ") " + option.text()));
        lines.add(INDENT + "Recommended: " + card.recommendation().key() + " - " + card.recommendation().why());
        return lines;
    }

    private List<String> answerLines(CaptainAnswer answer) {
        List<String> lines = new ArrayList<>();
        lines.add(INDENT + closingOf(answer) + " " + moments.minute(answer.answeredAt()) + " (" + optionOf(answer) + answer.channel().word() + "):");
        lines.add(Words.indented(answer.verbatim(), INDENT + INDENT));
        if (!answer.interpretation().isEmpty()) {
            lines.add(INDENT + "Interpretation: " + answer.interpretation());
        }
        return lines;
    }

    private static String closingOf(CaptainAnswer answer) {
        return answer.closesAsOvertaken() ? "Closed as overtaken by " + answer.overtakenBy() : "Answered";
    }

    private static String optionOf(CaptainAnswer answer) {
        return answer.choosesAnOption() ? "option " + answer.option() + ", " : "";
    }
}
