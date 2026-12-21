package io.github.ythibos.edi.testing;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.application.fleet.DeliveryNotesQuery;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.task.TaskId;

final class NothingAfterTheMergeNotes extends DeliveryNotesQuery {

    private static final DeliveryNote NOTHING = DeliveryNotes.read("## " + DeliveryNote.AFTER_THE_MERGE_HEADING + "\n\n" + DeliveryNote.NO_STEPS_LINE + "\n");

    NothingAfterTheMergeNotes(EdiHome home) {
        super(home);
    }

    @Override
    public DeliveryNote noteOf(TaskId task) {
        DeliveryNote written = super.noteOf(task);
        return written.statesTheStepsAfterLanding() ? written : NOTHING;
    }
}
