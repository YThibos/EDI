package io.github.ythibos.edi.web.exchange;

import io.github.ythibos.edi.domain.exchange.MessageName;

record ConfirmRequest(String name) {

    MessageName message() {
        return new MessageName(name);
    }
}
