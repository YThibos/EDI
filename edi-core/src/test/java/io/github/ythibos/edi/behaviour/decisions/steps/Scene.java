package io.github.ythibos.edi.behaviour.decisions.steps;

import java.util.HashMap;
import java.util.Map;

import io.github.ythibos.edi.domain.decision.DecisionNumber;

public class Scene {

    private final Map<String, DecisionNumber> asked = new HashMap<>();
    private PlayedEdi edi;
    private String refusal;

    public void isPlayedBy(PlayedEdi played) {
        edi = played;
    }

    public void asked(String question, DecisionNumber number) {
        asked.put(question, number);
    }

    public void tries(Runnable act) {
        refusal = null;
        try {
            act.run();
        } catch (RuntimeException refused) {
            refusal = refused.getMessage();
        }
    }

    PlayedEdi edi() {
        return edi;
    }

    DecisionNumber numberOf(String question) {
        return asked.get(question);
    }

    String refusal() {
        return refusal;
    }
}
