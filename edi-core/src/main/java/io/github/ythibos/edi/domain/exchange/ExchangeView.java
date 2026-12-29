package io.github.ythibos.edi.domain.exchange;

import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.domain.exchange.ExchangeMessage;
import io.github.ythibos.edi.domain.exchange.ExchangeOutage;
import io.github.ythibos.edi.domain.exchange.InstanceName;

public sealed interface ExchangeView {

    record NotSetUp() implements ExchangeView {
    }

    record Unread(InstanceName own, Optional<ExchangeOutage> outage, List<UnreadMessage> messages) implements ExchangeView {

        public Unread {
            messages = List.copyOf(messages);
        }
    }

    record UnreadMessage(ExchangeMessage message, String text) {
    }
}
