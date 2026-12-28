package io.github.ythibos.edi.adapter.speech;

import io.github.ythibos.edi.domain.speech.SpeechCondition;
import tools.jackson.databind.JsonNode;

record ProgramAnswer(SpeechCondition condition, String words, int spoken) {

    static ProgramAnswer of(JsonNode answer) {
        if (answer.has("refused")) {
            throw new SpeechUnanswered("the speech program refused the request: " + answer.path("refused").asString());
        }
        return new ProgramAnswer(conditionNamed(answer.path("state").asString()), answer.path("words").asString(""), answer.path("spoken").asInt());
    }

    boolean saysATextWasSpoken() {
        return spoken > 0;
    }

    private static SpeechCondition conditionNamed(String state) {
        return switch (state) {
            case "idle" -> SpeechCondition.IDLE;
            case "speaking" -> SpeechCondition.SPEAKING;
            case "dropped" -> SpeechCondition.DROPPED;
            case "failed" -> SpeechCondition.ERROR;
            default -> throw new SpeechUnanswered("the speech program answered the unknown state \"" + state + "\"");
        };
    }
}
