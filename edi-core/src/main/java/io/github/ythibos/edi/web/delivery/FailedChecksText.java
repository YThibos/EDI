package io.github.ythibos.edi.web.delivery;

import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.delivery.FailedCheckLog;
import io.github.ythibos.edi.domain.delivery.FailedChecks;
import io.github.ythibos.edi.web.text.TextPresenter;
import io.github.ythibos.edi.web.text.Words;

@Component
class FailedChecksText implements TextPresenter<FailedChecks> {

    @Override
    public Class<FailedChecks> presents() {
        return FailedChecks.class;
    }

    @Override
    public String text(FailedChecks failed) {
        return Words.counted("Failed checks on " + failed.request() + " at " + failed.headCommit(), failed.logs().size()) + "\n"
                + failed.logs().stream().map(FailedChecksText::logged).collect(Collectors.joining());
    }

    private static String logged(FailedCheckLog failed) {
        return "\n" + failed.check().name() + ", " + failed.check().outcome() + ": " + failed.check().link() + "\n"
                + (failed.isThere() ? failed.log() : failed.whyNone()) + "\n";
    }
}
