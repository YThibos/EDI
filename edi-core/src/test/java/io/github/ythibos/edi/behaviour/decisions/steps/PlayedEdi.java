package io.github.ythibos.edi.behaviour.decisions.steps;

import java.util.List;

import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;

public interface PlayedEdi {

    void takesIn(String task);

    DecisionNumber asks(String task, DecisionCard question);

    void isAnswered(String questionOrTask, OptionKey option, String words);

    List<String> questionsOnTheCaptainsList();

    boolean waitsForAnAnswer(String task);

    GivenByTheCaptain answerTo(DecisionNumber question);

    record GivenByTheCaptain(OptionKey option, String words) {
    }
}
