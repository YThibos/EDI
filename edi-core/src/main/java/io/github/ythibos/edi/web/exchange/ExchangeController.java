package io.github.ythibos.edi.web.exchange;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.exchange.ConfirmExchangeMessage;
import io.github.ythibos.edi.application.exchange.ExchangeQuery;
import io.github.ythibos.edi.domain.exchange.ExchangeView;
import io.github.ythibos.edi.web.access.Caller;

@RestController
@RequestMapping("/api/exchange")
class ExchangeController {

    private final ExchangeQuery query;
    private final ConfirmExchangeMessage confirmation;

    ExchangeController(ExchangeQuery query, ConfirmExchangeMessage confirmation) {
        this.query = query;
        this.confirmation = confirmation;
    }

    @GetMapping
    ExchangeView unread(Caller caller) {
        caller.requireThePrimaryOrTheCaptain("The exchange's unread messages");
        return query.unread();
    }

    @PostMapping("/confirmations")
    ConfirmedMessage confirmed(@RequestBody ConfirmRequest request, Caller caller) {
        caller.requirePrimary("edi exchange confirm");
        return new ConfirmedMessage(confirmation.confirm(request.message()));
    }
}
