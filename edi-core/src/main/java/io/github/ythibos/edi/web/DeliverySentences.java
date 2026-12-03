package io.github.ythibos.edi.web;

import java.util.stream.Collectors;

import io.github.ythibos.edi.application.delivery.DeliverDraft.DeliveredDraft;
import io.github.ythibos.edi.application.delivery.FollowMerges.MergedWork;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.task.Task;

final class DeliverySentences {

    private DeliverySentences() {
    }

    static String delivered(DeliveredDraft delivered) {
        String how = delivered.opened() ? "Opened the draft " : "Recorded the open draft ";
        return how + delivered.delivery().address() + " for " + delivered.delivery().task() + "; you watch it until the captain merges it.";
    }

    static String followedUp(MergedWork work) {
        String merge = work.delivery() == null
                ? "The captain merged " + work.task() + " locally"
                : "Recorded the merge of " + work.delivery().address() + " as " + work.delivery().landedCommit();
        String cleanUp = work.cleanUp().done()
                ? work.task() + " is cleaned up and done."
                : work.task() + " is not cleaned up yet: " + work.cleanUp().refusal();
        return merge + "; " + cleanUp + stepsOf(work);
    }

    private static String stepsOf(MergedWork work) {
        if (work.stepsAfterLanding().isEmpty()) {
            return "";
        }
        String steps = work.stepsAfterLanding().stream().map(DeliverySentences::stepOf).collect(Collectors.joining(" "));
        return "\nThe captain's to do after the merge, until he says he did each: " + steps
                + "\nClose one on his word with edi step " + work.task() + " <number> and his cited message.";
    }

    private static String stepOf(StepAfterLanding step) {
        return step.number() + ". " + step.text();
    }

    static String cleanedUp(Task task) {
        return "Cleaned up " + task.id() + ": its work is landed, its isolated copy and branch are removed, and the task is done.";
    }
}
