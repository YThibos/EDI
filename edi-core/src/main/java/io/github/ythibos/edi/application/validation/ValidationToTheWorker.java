package io.github.ythibos.edi.application.validation;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.domain.validation.CutOffMessage;
import io.github.ythibos.edi.domain.validation.FindingsMessage;
import io.github.ythibos.edi.domain.validation.PassedMessage;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.Validation;

@Component
public class ValidationToTheWorker {

    private static final Logger LOG = LoggerFactory.getLogger(ValidationToTheWorker.class);

    private final SteerWorker steer;

    public ValidationToTheWorker(SteerWorker steer) {
        this.steer = steer;
    }

    public void tellAfter(Validation validation, StageName stage) {
        messageAfter(validation, stage).ifPresent(text -> delivered(validation, stage, text));
    }

    public void tellItMayValidateAgain(Validation validation, Reviewer cutOffTwice) {
        delivered(validation, cutOffTwice.kind().stage(), new CutOffMessage(validation, cutOffTwice).text());
    }

    private static Optional<String> messageAfter(Validation validation, StageName stage) {
        FindingsMessage findings = new FindingsMessage(validation, stage);
        if (findings.isDue()) {
            return Optional.of(findings.text());
        }
        PassedMessage passed = new PassedMessage(validation);
        return passed.isDue() ? Optional.of(passed.text()) : Optional.empty();
    }

    private void delivered(Validation validation, StageName stage, String text) {
        try {
            steer.carryOn(validation.task(), text);
        } catch (RuntimeException undelivered) {
            LOG.warn("What {} of {} found could not reach the worker of {}: {}", stage.word(), validation.id(), validation.task(),
                    undelivered.getMessage());
        }
    }
}
