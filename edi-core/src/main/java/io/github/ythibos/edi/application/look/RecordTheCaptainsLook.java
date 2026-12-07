package io.github.ythibos.edi.application.look;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.CaptainsLookStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.look.CaptainsLook;
import io.github.ythibos.edi.domain.look.LookSource;

@Service
public class RecordTheCaptainsLook {

    private final CaptainsLookStore looks;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public RecordTheCaptainsLook(CaptainsLookStore looks, Clock clock, TransactionTemplate transaction) {
        this.looks = looks;
        this.clock = clock;
        this.transaction = transaction;
    }

    public CaptainsLook ofAReportShownAtTheEndOfATypedTurn() {
        return recorded(LookSource.REPORT);
    }

    public CaptainsLook ofTheConsolePageInView() {
        return recorded(LookSource.PAGE);
    }

    private CaptainsLook recorded(LookSource source) {
        return transaction.execute(_ -> {
            CaptainsLook look = new CaptainsLook(source, clock.now());
            looks.record(look);
            return look;
        });
    }
}
