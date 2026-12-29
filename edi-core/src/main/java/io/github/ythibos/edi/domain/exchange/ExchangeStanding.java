package io.github.ythibos.edi.domain.exchange;

import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.domain.exchange.ExchangeMessage;
import io.github.ythibos.edi.domain.exchange.ExchangeOutage;

public sealed interface ExchangeStanding {

    record Known(List<ExchangeMessage> unconfirmed, Optional<ExchangeOutage> outage) implements ExchangeStanding {

        public Known {
            unconfirmed = List.copyOf(unconfirmed);
        }
    }

    record Unreadable(String reason) implements ExchangeStanding {
    }
}
