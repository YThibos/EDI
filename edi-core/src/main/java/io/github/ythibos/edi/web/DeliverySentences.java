package io.github.ythibos.edi.web;

import java.util.List;
import java.util.stream.Collectors;

import io.github.ythibos.edi.application.delivery.DeliverDraft.DeliveredDraft;
import io.github.ythibos.edi.application.delivery.FollowMerges.MergedWork;
import io.github.ythibos.edi.application.delivery.PushBranch.PushedBranch;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.ticket.StepsOfATicket;
import io.github.ythibos.edi.domain.ticket.Ticket;
import io.github.ythibos.edi.domain.tracker.StoryPush;
import io.github.ythibos.edi.web.Confirmation.StepChecked;
import io.github.ythibos.edi.web.text.Words;

final class DeliverySentences {

    private DeliverySentences() {
    }

    static String pushed(PushedBranch pushed) {
        return "Pushed " + pushed.branch() + " at " + pushed.head() + " to " + pushed.repository() + "; the publish check passed.";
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
        return merge + "; " + cleanUp + work.story().map(DeliverySentences::storyLine).orElse("") + stepsOf(work);
    }

    private static String storyLine(StoryPush push) {
        return " " + switch (push) {
            case StoryPush.Pushed pushed -> "The story of " + pushed.key() + " was pushed to its ticket from " + pushed.file() + ".";
            case StoryPush.Skipped skipped -> "The story of " + skipped.key() + " was not pushed: " + skipped.because() + ".";
            case StoryPush.Failed failed -> "The push of the story of " + failed.key() + " failed, and is recorded on the task: "
                    + failed.because();
        };
    }

    private static String stepsOf(MergedWork work) {
        return deliveryStepsOf(work) + checksOf(work) + work.ticketWaiting().map(DeliverySentences::ticketTotal).orElse("");
    }

    private static String deliveryStepsOf(MergedWork work) {
        if (work.stepsAfterLanding().isEmpty()) {
            return "";
        }
        String steps = work.stepsAfterLanding().stream().map(DeliverySentences::stepOf).collect(Collectors.joining("\n"));
        return "\nThe captain's to do after the merge, until he says he did each one; close one with edi tick <call> and his cited message,"
                + " and check yourself, with edi step checked <call>, each one a command can answer:\n" + steps;
    }

    private static String checksOf(MergedWork work) {
        if (work.checksOfThePrimary().isEmpty()) {
            return "";
        }
        return "\nYours to check after the merge, and not on the captain's list; read each command a worker wrote before you run it, and record what it"
                + " answered with edi step checked <call>:\n"
                + work.checksOfThePrimary().stream().map(DeliverySentences::stepOf).collect(Collectors.joining("\n"));
    }

    private static String ticketTotal(StepsOfATicket ticket) {
        return stepsOnTheList(ticket) + (ticket.walkThroughWaits() ? walkThroughWaiting(ticket) : "");
    }

    private static String stepsOnTheList(StepsOfATicket ticket) {
        List<StepAfterLanding> open = ticket.openOnTheList();
        return open.isEmpty() ? "" : "\nIts ticket " + ticket.ticket().key() + " holds " + Words.quantity(open.size(), "step")
                + " open in all; close every one with edi tick " + ticket.call() + " and his cited message.";
    }

    private static String walkThroughWaiting(StepsOfATicket ticket) {
        return "\nThe walk-through of " + ticket.ticket().key() + ", " + Words.quantity(ticket.openStops().size(), "stop") + ", waits as a quiet line while "
                + ticket.ticket().atWork().stream().map(Ticket::nameOf).collect(Collectors.joining(", "))
                + " is at work, so ask the captain for none of it yet; he opens it sooner with \"Walk it now\" on the sitrep page.";
    }

    private static String stepOf(StepAfterLanding step) {
        return "  " + step.call() + "  " + step.wording();
    }

    static String stepChecked(StepChecked checked) {
        return checked.check().passed()
                ? "Ticked " + checked.call() + " on your check; the sitrep page folds it under \"Checked for you\" with its evidence, and the captain can put it back on his list."
                : checked.call() + " failed its check, so it stays open with the evidence; file the bug, tell the captain, and check it again once it is fixed.";
    }

    static String stepNotChecked(CallKey step) {
        return step + " is on the captain's list, with the reason you could not check it.";
    }

    static String stepPutBack(CallKey step) {
        return step + " is back on the captain's list, and only his own tick closes it.";
    }

    static String cleanedUp(Task task) {
        return "Cleaned up " + task.id() + ": its work is landed, its isolated copy and branch are removed, and the task is done.";
    }
}
