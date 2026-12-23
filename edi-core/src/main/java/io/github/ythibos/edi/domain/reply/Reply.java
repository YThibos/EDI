package io.github.ythibos.edi.domain.reply;

import java.util.Objects;

public record Reply(String text) {

    public Reply {
        text = Objects.requireNonNullElse(text, "");
    }

    public boolean holdsARenderedHeading() {
        return text.contains(HeadingFrame.TOP) && text.contains(HeadingFrame.BOTTOM);
    }
}
