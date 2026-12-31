package io.github.ythibos.edi.domain.publish;

public record OutgoingSubject(String commitId, String text) {

    int length() {
        return text.codePointCount(0, text.length());
    }
}
