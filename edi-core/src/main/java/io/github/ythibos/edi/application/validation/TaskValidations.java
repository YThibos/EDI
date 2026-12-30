package io.github.ythibos.edi.application.validation;

import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.domain.delivery.PipelineFinding;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.Publication;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.Validation;

public record TaskValidations(TaskId task, List<Reading> validations) {

    public TaskValidations {
        validations = List.copyOf(validations);
    }

    public record Reading(Validation validation, Optional<Reviewer> reviewer, Optional<Reviewer> endToEnd,
            Optional<List<PipelineFinding>> pipelineFindings,
            Optional<Publication> publication) {

        public static Reading unreviewed(Validation validation) {
            return new Reading(validation, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
        }

        Reading reviewedBy(Optional<Reviewer> latest) {
            return new Reading(validation, latest, endToEnd, pipelineFindings, publication);
        }

        Reading runBy(Optional<Reviewer> latest) {
            return new Reading(validation, reviewer, latest, pipelineFindings, publication);
        }

        Reading besidePipelineFindings(Optional<List<PipelineFinding>> atTheSameHead) {
            return new Reading(validation, reviewer, endToEnd, atTheSameHead, publication);
        }

        Reading publishedAs(Optional<Publication> composed) {
            return new Reading(validation, reviewer, endToEnd, pipelineFindings, composed);
        }
    }
}
