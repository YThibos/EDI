package io.github.ythibos.edi.speech;

public class SpeechFailure extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public SpeechFailure(String message) {
        super(message);
    }

    public SpeechFailure(String message, Throwable cause) {
        super(message, cause);
    }
}
