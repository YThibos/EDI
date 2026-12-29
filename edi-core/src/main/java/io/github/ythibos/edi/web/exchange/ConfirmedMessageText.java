package io.github.ythibos.edi.web.exchange;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.web.text.TextPresenter;

@Component
class ConfirmedMessageText implements TextPresenter<ConfirmedMessage> {

    @Override
    public Class<ConfirmedMessage> presents() {
        return ConfirmedMessage.class;
    }

    @Override
    public String text(ConfirmedMessage confirmed) {
        return "Confirmed " + confirmed.message().name() + " from " + confirmed.message().sender()
                + " as read: its name is in read.txt on this instance's own branch of the exchange, pushed.\n";
    }
}
