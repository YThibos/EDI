package io.github.ythibos.edi.domain.authority;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;

public record NotTypedMessage(UUID session, int number, String text, NotTypedReason reason, Instant sentAt) implements CaptainMessage {

    public NotTypedMessage {
        Objects.requireNonNull(session, "A prompt that is not the captain's is received in a primary session.");
        Objects.requireNonNull(reason, "A prompt that is not the captain's says why it is not.");
        Objects.requireNonNull(sentAt, "A prompt that is not the captain's records when it arrived.");
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("A prompt that is not the captain's holds its text.");
        }
    }

    @Override
    public String wholeText() {
        return text.strip();
    }

    @Override
    public List<MessageLine> lines() {
        return TypedMessage.linesOf(text);
    }

    public Refusal refusalToCite() {
        return new Refusal(Rule.TYPED_WORDS, reason.refusal(number));
    }
}
