package io.github.ythibos.edi.application.validation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.domain.validation.FindingsMessage;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.Validation;

@Component
public class FindingsToTheWorker {

    private static final Logger LOG = LoggerFactory.getLogger(FindingsToTheWorker.class);

    private final SteerWorker steer;

    public FindingsToTheWorker(SteerWorker steer) {
        this.steer = steer;
    }

    public void deliverWhenDue(Validation validation, StageName stage) {
        FindingsMessage message = new FindingsMessage(validation, stage);
        if (!message.isDue()) {
            return;
        }
        try {
            steer.carryOn(validation.task(), message.text());
        } catch (RuntimeException undelivered) {
            LOG.warn("The {} findings of {} could not reach the worker of {}: {}", stage.word(), validation.id(), validation.task(),
                    undelivered.getMessage());
        }
    }
}
