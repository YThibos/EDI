package io.github.ythibos.edi.adapter.speech;

class SpeechUnanswered extends RuntimeException {

    private static final long serialVersionUID = 1L;

    SpeechUnanswered(String message) {
        super(message);
    }

    SpeechUnanswered(String message, Throwable cause) {
        super(message, cause);
    }
}
