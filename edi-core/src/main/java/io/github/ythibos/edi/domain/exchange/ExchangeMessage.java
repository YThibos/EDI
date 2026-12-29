package io.github.ythibos.edi.domain.exchange;

import java.time.Instant;
import java.util.Objects;

public record ExchangeMessage(MessageName name, InstanceName sender, Instant sent, boolean wantsAReply, boolean inTheExchange) {

    public ExchangeMessage {
        Objects.requireNonNull(name, "A message is known by its file name.");
        Objects.requireNonNull(sender, "A message comes from the instance whose branch holds it.");
        Objects.requireNonNull(sent, "A message carries the time it was sent.");
    }
}
