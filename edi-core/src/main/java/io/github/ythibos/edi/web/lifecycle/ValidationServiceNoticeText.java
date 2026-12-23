package io.github.ythibos.edi.web.lifecycle;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.web.text.TextPresenter;

@Component
class ValidationServiceNoticeText implements TextPresenter<ValidationServiceNotice> {

    @Override
    public Class<ValidationServiceNotice> presents() {
        return ValidationServiceNotice.class;
    }

    @Override
    public String text(ValidationServiceNotice notice) {
        return notice.lines().stream().map(line -> line + "\n").reduce("", String::concat);
    }
}
