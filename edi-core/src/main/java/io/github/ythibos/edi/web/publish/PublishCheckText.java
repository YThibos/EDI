package io.github.ythibos.edi.web.publish;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.web.text.TextPresenter;

@Component
class PublishCheckText implements TextPresenter<PublishCheckResult> {

    @Override
    public Class<PublishCheckResult> presents() {
        return PublishCheckResult.class;
    }

    @Override
    public String text(PublishCheckResult result) {
        return result.verdict().report(result.range());
    }
}
