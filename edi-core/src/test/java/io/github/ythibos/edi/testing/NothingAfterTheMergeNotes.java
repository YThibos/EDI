package io.github.ythibos.edi.testing;

import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.application.fleet.DeliveryNotesQuery;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.task.TaskId;

final class NothingAfterTheMergeNotes extends DeliveryNotesQuery {

    private static final DeliveryNote NOTHING = DeliveryNotes.read("## " + DeliveryNote.AFTER_THE_MERGE_HEADING + "\n\n" + DeliveryNote.NO_STEPS_LINE + "\n");

    NothingAfterTheMergeNotes(WorkersRoot workersRoot) {
        super(workersRoot);
    }

    @Override
    public DeliveryNote noteOf(TaskId task) {
        DeliveryNote written = super.noteOf(task);
        return written.statesTheStepsAfterLanding() ? written : NOTHING;
    }
}
