package io.github.ythibos.edi.speech;

import java.time.Duration;

record RecitalEnd(Kind kind, String words) {

    static final RecitalEnd FINISHED = new RecitalEnd(Kind.FINISHED, "");
    static final RecitalEnd STOPPED = new RecitalEnd(Kind.STOPPED, "");

    static RecitalEnd dropped(Duration limit) {
        return new RecitalEnd(Kind.DROPPED, "the first audio was not ready within " + limit.toSeconds() + " s, so the text was dropped");
    }

    static RecitalEnd failed(RuntimeException failure) {
        return new RecitalEnd(Kind.FAILED, failure.getMessage());
    }

    String logLine() {
        return switch (kind) {
            case FINISHED -> "a text was spoken to its end";
            case STOPPED -> "a text was stopped";
            case DROPPED -> words;
            case FAILED -> "a text failed: " + words;
        };
    }

    enum Kind {
        FINISHED,
        STOPPED,
        DROPPED,
        FAILED
    }
}
