package io.github.ythibos.edi.domain.validation;

import java.util.Objects;
import java.util.Optional;

import io.github.ythibos.edi.domain.publish.RequestText;

public record Publication(RequestText composed, String publishedHead, RequestText posted, Optional<String> releaseLabel) {

    public Publication {
        Objects.requireNonNull(composed, "A publication holds the composed text of its request.");
        publishedHead = publishedHead == null || publishedHead.isBlank() ? null : publishedHead.strip();
    }

    public static Publication composed(RequestText composed, Optional<String> releaseLabel) {
        return new Publication(composed, null, null, releaseLabel);
    }

    public Publication besideThePosted(Optional<RequestText> text) {
        return new Publication(composed, publishedHead, text.orElse(null), releaseLabel);
    }

    public Publication pushedAt(String head) {
        return new Publication(composed, head, posted, releaseLabel);
    }

    public Optional<String> head() {
        return Optional.ofNullable(publishedHead);
    }

    public Optional<RequestText> postedBeside() {
        return Optional.ofNullable(posted);
    }
}
