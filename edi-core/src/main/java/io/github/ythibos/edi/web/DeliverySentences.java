package io.github.ythibos.edi.web;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.ythibos.edi.application.delivery.DeliverDraft.DeliveredDraft;
import io.github.ythibos.edi.application.delivery.FollowMerges.MergedWork;
import io.github.ythibos.edi.application.delivery.PushBranch.PushedBranch;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.ticket.StepsOfATicket;
import io.github.ythibos.edi.domain.ticket.Ticket;
import io.github.ythibos.edi.domain.tracker.StoryPush;
import io.github.ythibos.edi.web.Confirmation.AskAnswered;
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
        return deliveryStepsOf(work) + asksOf(work) + checksOf(work) + work.ticketWaiting().map(DeliverySentences::ticketTotal).orElse("");
    }

    private static String deliveryStepsOf(MergedWork work) {
        String steps = listed(work.stepsAfterLanding().stream().filter(step -> !step.asksForTheCaptainsWord()));
        if (steps.isEmpty()) {
            return "";
        }
        return "\nThe captain's to do after the merge, until he says he did each one; close one with edi tick <call> and his cited message,"
                + " and check yourself, with edi step checked <call>, each one a command can answer:\n" + steps;
    }

    private static String asksOf(MergedWork work) {
        String asks = listed(work.stepsAfterLanding().stream().filter(StepAfterLanding::asksForTheCaptainsWord));
        return asks.isEmpty() ? "" : "\nAsks for the captain's word, each an entry of its own on the sitrep page; do one only once he says do it, which wakes you:\n"
                + asks;
    }

    private static String listed(Stream<StepAfterLanding> steps) {
        return steps.map(DeliverySentences::stepOf).collect(Collectors.joining("\n"));
    }

    private static String checksOf(MergedWork work) {
        if (work.checksOfThePrimary().isEmpty()) {
            return "";
        }
        return "\nYours to check after the merge, and not on the captain's list; read each command a worker wrote before you run it, and record what it"
                + " answered with edi step checked <call>:\n"
                + listed(work.checksOfThePrimary().stream());
    }

    private static String ticketTotal(StepsOfATicket ticket) {
        return stepsOnTheList(ticket) + (ticket.walkThroughWaits() ? walkThroughWaiting(ticket) : "");
    }

    private static String stepsOnTheList(StepsOfATicket ticket) {
        List<StepAfterLanding> open = ticket.openOnTheList();
        return open.isEmpty() ? "" : "\nIts ticket " + ticket.ticket().key() + " holds " + Words.quantity(open.size(), "step")
                + " open in its entry; close every one with edi tick " + ticket.call() + " and his cited message.";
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
                : checked.call() + " failed its check, so it stays open with the evidence; file the bug, tell the captain, and check it again once it is fixed, an ask for his word only after a new do it.";
    }

    static String stepNotChecked(CallKey step) {
        return step + " is on the captain's list, with the reason you could not check it.";
    }

    static String stepPutBack(CallKey step) {
        return step + " is back on the captain's list: only his own tick closes it, or for an ask for his word also a new do it.";
    }

    static String askAnswered(AskAnswered answered) {
        return switch (answered.answer()) {
            case DO_IT -> "Recorded the captain's word on " + answered.call() + ", for that one act; you do it and tick it with its evidence.";
            case MYSELF -> answered.call() + " is the captain's own to do, and stays on his list until he ticks it.";
            case NOT_NOW -> answered.call() + " waits as a quiet line on the sitrep page until the captain answers it again.";
        };
    }

    static String cleanedUp(Task task) {
        return "Cleaned up " + task.id() + ": its work is landed, its isolated copy and branch are removed, and the task is done.";
    }
}
