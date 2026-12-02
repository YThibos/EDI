package io.github.ythibos.edi.testing;

import java.util.ArrayList;
import java.util.List;

import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.validation.ValidationQueue;
import io.github.ythibos.edi.application.validation.VerifyStage;
import io.github.ythibos.edi.domain.validation.ValidationId;

public final class ValidationsQueuedByHand extends ValidationQueue {

    private final List<ValidationId> queued = new ArrayList<>();

    public ValidationsQueuedByHand(VerifyStage verifyStage, ValidationStore validations, TransactionTemplate transaction) {
        super(verifyStage, validations, transaction);
    }

    @Override
    public synchronized void verify(ValidationId validation) {
        if (!queued.contains(validation)) {
            queued.add(validation);
        }
    }

    public synchronized List<ValidationId> takeTheQueued() {
        List<ValidationId> taken = List.copyOf(queued);
        queued.clear();
        return taken;
    }
}
