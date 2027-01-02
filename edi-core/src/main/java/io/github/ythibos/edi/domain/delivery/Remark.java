package io.github.ythibos.edi.domain.delivery;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public record Remark(String author, Instant at, String about, String text) {

    public Remark {
        Objects.requireNonNull(author, "A remark on the forge has an author.");
        Objects.requireNonNull(at, "A remark on the forge has its moment.");
        Objects.requireNonNull(text, "A remark on the forge has a text.");
    }

    public static Remark onTheWhole(String author, Instant at, String text) {
        return new Remark(author, at, null, text);
    }

    public Optional<String> subject() {
        return Optional.ofNullable(about);
    }
}
