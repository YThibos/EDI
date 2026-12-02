package io.github.ythibos.edi.domain.validation;

import java.util.Arrays;

public enum FindingAction {
    FIX("fix"),
    ASK_CAPTAIN("ask-captain"),
    NOTE("note");

    private final String word;

    FindingAction(String word) {
        this.word = word;
    }

    public static FindingAction named(String word) {
        return Arrays.stream(values())
                .filter(action -> action.word.equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A finding's action is fix, ask-captain or note, not " + word + "."));
    }

    public String word() {
        return word;
    }
}
