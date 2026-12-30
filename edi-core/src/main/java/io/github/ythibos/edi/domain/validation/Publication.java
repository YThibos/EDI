package io.github.ythibos.edi.domain.validation;

import java.util.Objects;
import java.util.Optional;

import io.github.ythibos.edi.domain.publish.RequestText;

public record Publication(RequestText composed, String publishedHead) {

    public Publication {
        Objects.requireNonNull(composed, "A publication holds the composed text of its request.");
        publishedHead = publishedHead == null || publishedHead.isBlank() ? null : publishedHead.strip();
    }

    public static Publication composed(RequestText composed) {
        return new Publication(composed, null);
    }

    public Publication pushedAt(String head) {
        return new Publication(composed, head);
    }

    public Optional<String> head() {
        return Optional.ofNullable(publishedHead);
    }
}
