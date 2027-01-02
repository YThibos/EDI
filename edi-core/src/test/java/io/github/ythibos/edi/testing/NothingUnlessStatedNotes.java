package io.github.ythibos.edi.testing;

import java.util.List;

import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.application.fleet.DeliveryNotesQuery;
import io.github.ythibos.edi.domain.delivery.AdditionsStatement;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.task.TaskId;

final class NothingUnlessStatedNotes extends DeliveryNotesQuery {

    private static final DeliveryNote NOTHING_AFTER_THE_MERGE = DeliveryNotes.read("## " + DeliveryNote.AFTER_THE_MERGE_HEADING + "\n\n"
            + DeliveryNote.NO_STEPS_LINE + "\n");
    private static final AdditionsStatement NOTHING_ADDED = AdditionsStatement.written(List.of(AdditionsStatement.NOTHING_ADDED_LINE));

    NothingUnlessStatedNotes(WorkersRoot workersRoot) {
        super(workersRoot);
    }

    @Override
    public DeliveryNote noteOf(TaskId task) {
        DeliveryNote written = super.noteOf(task);
        DeliveryNote steps = written.statesTheStepsAfterLanding() ? written : NOTHING_AFTER_THE_MERGE;
        return new DeliveryNote(steps.stepsAfterLanding(), steps.goodToKnow(), steps.provenBeforeLanding(), steps.landingOrder(), steps.hasTheSectionAfterLanding(),
                steps.linesOutsideTheStepsFormat(), steps.headingAnchors(), steps.anchorOfTheSteps(), additionsOf(written), steps.stopsLeftOut(),
                written.criteriaAccount());
    }

    private static AdditionsStatement additionsOf(DeliveryNote written) {
        return written.additions().isWritten() ? written.additions() : NOTHING_ADDED;
    }
}
