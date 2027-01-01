package io.github.ythibos.edi.application.validation;

import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.Publication;
import io.github.ythibos.edi.domain.validation.ReviewWait;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ShadowValidation;
import io.github.ythibos.edi.domain.validation.Validation;

public record TaskValidations(TaskId task, List<ShadowValidation> inShadow, List<Reading> validations) {

    public TaskValidations {
        inShadow = List.copyOf(inShadow);
        validations = List.copyOf(validations);
    }

    public record Reading(Validation validation, Optional<Reviewer> reviewer, Optional<Reviewer> endToEnd, Optional<Publication> publication,
            List<Reviewer> cutOffBefore, Optional<ReviewWait> reviewWait) {

        public Reading {
            cutOffBefore = List.copyOf(cutOffBefore);
        }

        public static Reading unreviewed(Validation validation) {
            return new Reading(validation, Optional.empty(), Optional.empty(), Optional.empty(), List.of(), Optional.empty());
        }

        Reading reviewedBy(Optional<Reviewer> latest) {
            return new Reading(validation, latest, endToEnd, publication, cutOffBefore, reviewWait);
        }

        Reading runBy(Optional<Reviewer> latest) {
            return new Reading(validation, reviewer, latest, publication, cutOffBefore, reviewWait);
        }

        Reading publishedAs(Optional<Publication> composed) {
            return new Reading(validation, reviewer, endToEnd, composed, cutOffBefore, reviewWait);
        }

        Reading startedAgainAfter(List<Reviewer> earlier) {
            return new Reading(validation, reviewer, endToEnd, publication, earlier, reviewWait);
        }

        public Reading waiting(Optional<ReviewWait> wait) {
            return new Reading(validation, reviewer, endToEnd, publication, cutOffBefore, wait);
        }
    }
}
