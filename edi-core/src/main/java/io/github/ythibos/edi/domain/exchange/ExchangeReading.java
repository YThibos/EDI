package io.github.ythibos.edi.domain.exchange;

import java.util.List;

import io.github.ythibos.edi.domain.exchange.ExchangeMessage;
import io.github.ythibos.edi.domain.exchange.ExchangeOutage;

public sealed interface ExchangeReading {

    List<ExchangeMessage> unread();

    record Reached(List<ExchangeMessage> unread) implements ExchangeReading {

        public Reached {
            unread = List.copyOf(unread);
        }
    }

    record Unreachable(ExchangeOutage outage, List<ExchangeMessage> unread) implements ExchangeReading {

        public Unreachable {
            unread = List.copyOf(unread);
        }
    }
}
