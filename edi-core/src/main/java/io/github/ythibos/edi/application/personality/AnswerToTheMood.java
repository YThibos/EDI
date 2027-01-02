package io.github.ythibos.edi.application.personality;

import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.personality.Mood;
import io.github.ythibos.edi.domain.visor.AnswerOnTheFace;
import io.github.ythibos.edi.domain.visor.Expression;

@Component
public class AnswerToTheMood implements AnswerOnTheFace {

    @Override
    public Optional<Expression> to(String message) {
        return Mood.readFrom(message).flatMap(AnswerToTheMood::expressionFor);
    }

    private static Optional<Expression> expressionFor(Mood mood) {
        return Optional.ofNullable(switch (mood) {
            case AFFECTIONATE, PLEASED -> Expression.SMILE;
            case TEASING, JOKING -> Expression.SMIRK;
            case LET_DOWN, SAD -> Expression.SERIOUS;
            case LAUGHING, CHEEKY, SCEPTICAL, UNIMPRESSED, SURPRISED, ANNOYED, SHRUGGING, SARCASTIC -> null;
        });
    }
}
