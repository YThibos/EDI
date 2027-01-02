package io.github.ythibos.edi.web.wake;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.wake.WakeDelivery;
import io.github.ythibos.edi.domain.primary.RoleReturn;
import io.github.ythibos.edi.domain.wake.Wake;
import io.github.ythibos.edi.domain.wake.WakeKind;
import io.github.ythibos.edi.web.exchange.ExchangeWords;
import io.github.ythibos.edi.web.presence.PresenceWords;
import io.github.ythibos.edi.web.text.Moments;
import io.github.ythibos.edi.web.text.TextPresenter;
import io.github.ythibos.edi.web.text.Words;

@Component
class WakeDigestText implements TextPresenter<WakeDelivery> {

    private final Moments moments;
    private final PresenceWords presenceWords;
    private final Clock clock;

    WakeDigestText(Moments moments, PresenceWords presenceWords, Clock clock) {
        this.moments = moments;
        this.presenceWords = presenceWords;
        this.clock = clock;
    }

    @Override
    public Class<WakeDelivery> presents() {
        return WakeDelivery.class;
    }

    @Override
    public String text(WakeDelivery delivery) {
        List<String> lines = new ArrayList<>(List.of("EDI wake: " + delivery.wakes().size() + " waiting."));
        delivery.roleReturn().map(this::roleReturnSentence).ifPresent(lines::add);
        delivery.wakes().forEach(queued -> lines.add(queued.number() + ". " + sentenceOf(queued.wake())));
        lines.add("Fleet: " + Words.quantity(delivery.openDecisions(), "open decision") + ", " + Words.quantity(delivery.ongoing(), "task") + " in flight, "
                + delivery.outageEntries() + " on the outage hold list.");
        if (bringsARoundOfDecisions(delivery) && !delivery.presence().keepsTheChatQuiet()) {
            lines.add(roundAdvice(delivery));
        }
        if (delivery.presence().keepsTheChatQuiet()) {
            lines.add("The captain is " + presenceWords.of(delivery.presence()) + ": handle these and end the turn with no text for the captain;"
                    + " decisions, failures, blockers and ready drafts reach the captain as notifications and on the sitrep page.");
        }
        lines.add(closingAdvice(delivery));
        return String.join("\n", lines) + "\n";
    }

    private String roleReturnSentence(RoleReturn back) {
        return "The primary role came back here: session " + back.taker() + ", which last took it at " + moments.minute(back.lastClaimedAt()) + ", "
                + (back.takerEndedItsSession() ? "ended at " + moments.minute(back.takerEndedAt()) : "lost its process") + ".";
    }

    private static boolean bringsARoundOfDecisions(WakeDelivery delivery) {
        return delivery.wakes().stream().anyMatch(queued -> queued.wake().kind() == WakeKind.DECISION_ROUND);
    }

    private static String roundAdvice(WakeDelivery delivery) {
        int open = delivery.openDecisions();
        return "A round of decisions is due: tell the captain in one line that " + Words.quantity(open, "open decision") + (open == 1 ? " waits" : " wait")
                + " for them in the console, then end the turn; never put them to the captain one by one.";
    }

    private String sentenceOf(Wake wake) {
        String who = wake.worker() == null ? String.valueOf(wake.task()) : wake.worker().toString();
        return switch (wake.kind()) {
            case NEEDS_DECISION -> who + " needs a decision: " + wake.detail();
            case BLOCKED -> who + " is blocked: " + wake.detail();
            case FAILED -> who + " failed: " + wake.detail();
            case DONE -> who + " reports done: " + wake.detail();
            case LAUNCH_FAILED -> who + " sent no hook within two minutes of its launch; its pane shows " + wake.detail() + ".";
            case ASKED_TO_TRUST -> who + " waits at Claude Code's question whether to trust " + wake.detail() + ", and I press no key into a dialog; "
                    + stopAndRelaunch(wake) + " records the trust in its copy and its task directory again, and trust in any other directory is the"
                    + " captain's to give.";
            case DEFERRED_LAUNCH_FAILED -> wake.task() + ": its deferred launch failed: " + wake.detail();
            case USAGE_LIMIT -> who + " stopped on the " + wake.detail() + resumeOf(wake);
            case CONTEXT_FULL -> who + "'s context has been full since " + moments.minute(wake.moment()) + ", so it can take no further prompt and a resume"
                    + " would stop on it again; edi worker stop " + wake.task() + ", then edi worker relaunch " + wake.task()
                    + " starts a fresh session in its copy with a handover.";
            case STOP_MISSED -> stopMissedBy(who, wake) + " was typed into its idle prompt.";
            case STOP_MISSED_NOTICE_WAITING -> stopMissedBy(who, wake) + " waits, as its pane did not take the notice; edi worker peek " + wake.task()
                    + " shows the pane.";
            case LIMIT_RESUME_HELD_BACK -> who + ": its usage limit reset, but its pane shows " + wake.detail() + ", so you typed nothing.";
            case WORKER_DIED -> who + " died: " + wake.detail() + "; edi worker relaunch " + wake.task() + " resumes its session.";
            case STOPPED_ON_AN_ERROR -> who + "'s turn ended on an error at " + moments.minute(wake.moment()) + " (" + wake.detail()
                    + "), so it does nothing and cannot report; " + stopAndRelaunch(wake) + " puts it right, or I raise it again.";
            case SILENT_SINCE_LAUNCH -> who + " has reported no status and ended no turn in the " + waitedSince(wake) + " since its launch at "
                    + moments.minute(wake.moment()) + ", so it may never have started its work; " + stopAndRelaunch(wake)
                    + " puts it right, or I raise it again.";
            case ON_ANOTHER_LOGIN -> who + " ran on " + wake.detail() + ", so I stopped it; edi worker relaunch " + wake.task()
                    + " launches it again on its recorded login.";
            case LOST_IN_OUTAGE -> who + " is on the outage hold list as number " + wake.detail() + "; edi recover shows the list.";
            case WORKER_STALE -> who + " has been idle without a declared wait since " + moments.minute(wake.moment()) + "; look once, then steer or mark it.";
            case BUSY_TOO_LONG -> who + " has been busy since " + moments.minute(wake.moment()) + ", past the three-hour ceiling.";
            case URGENT_ON_A_SMALLER_MODEL -> urgentBelow(who, wake) + stopAndRelaunch(wake) + " routes it by the rule for urgent work.";
            case URGENT_ON_AN_OVERRIDE_TO_A_SMALLER_MODEL -> urgentBelow(who, wake) + "the captain's override holds it there, so a relaunch is refused:"
                    + " edi worker stop " + wake.task() + ", then edi dispatch " + wake.task() + " with the model and effort for urgent work as"
                    + " --override-model and --override-effort and a --reason moves it, and the captain's word for smaller-model on it lets it stay.";
            case HEAVY_RUNS_AT_ONCE -> who + " started " + wake.detail() + "; nothing caps them, so each runs slower until they finish:"
                    + " tell the captain, whose report warns while they overlap.";
            case QUESTION_UNANSWERED -> who + " has waited " + waitedSince(wake) + " on its question " + wake.detail()
                    + "; answer it with edi steer " + wake.task() + " --resolves and its key, or I raise it again.";
            case WAIT_ENDED -> who + "'s declared wait has ended; verify what it waited for: " + wake.detail();
            case REVIEW_CUT_OFF -> wake.task() + ": I cut off the review of " + wake.detail() + "; I start it again in its turn, and nothing is yours to do.";
            case REVIEW_CUT_OFF_TWICE -> wake.task() + ": I cut off the review of " + wake.detail() + ", for the second time; I recorded that validation"
                    + " as failed and told its worker it may validate again.";
            case HOLD_DUE -> wake.task() + ": its hold until " + wake.detail() + " has come due.";
            case DRAFT_MERGED -> wake.task() + ": the captain merged " + wake.detail() + "; you refresh the clone and clean up.";
            case CHECKS_TO_RUN -> wake.task() + " landed with checks that are yours to run and not on the captain's list: " + wake.detail()
                    + "; read each command before you run it, then record what it answered with edi step checked <call>, or edi step not-checked <call>"
                    + " --because when you cannot run it.";
            case WORD_GIVEN -> wake.task() + ": the captain said do it to " + wake.detail() + "; his word is for that one act alone, so do it and nothing beyond"
                    + " it, then record what shows it with edi step checked <call>, or edi step not-checked <call> --because when you could not do it.";
            case DRAFT_CLOSED -> wake.task() + ": " + wake.detail() + " was closed without a merge; its work waits for the captain's word.";
            case DELIVERY_FAILED -> wake.task() + ": its delivery to the captain's checkout failed: " + wake.detail();
            case CLEANUP_REFUSED -> wake.task() + " was not cleaned up: " + wake.detail();
            case RETIRED_ON_ITS_OWN -> wake.task() + " was retired on its own, " + wake.detail() + "; tell the captain once, in your reply.";
            case RETIRED_OWING_ITS_PROMOTION -> wake.task() + " was retired on its own, " + wake.detail() + ", before its promotion was run;"
                    + " promote it with edi task promote " + wake.task() + ", one ship per slice of its plan, unless you have done so since,"
                    + " and only then tell the captain once, in your reply.";
            case PRIMARY_TASK_CHANGING -> wake.task() + ", the task you did yourself, is changing again because " + wake.detail() + "; if the captain's"
                    + " do-it-yourself word on it is in this session, bring its isolated copy up to date with commits on top, never by rewriting history,"
                    + " then run edi task finish " + wake.task() + " again; otherwise hand it to a worker with edi dispatch " + wake.task() + ".";
            case FOLLOW_UP_HELD_BACK -> wake.task() + " was merged before these commits: " + wake.detail()
                    + "; I raise the decision to deliver them through a follow-up task or discard them once nothing holds it.";
            case DECISION_RAISED -> wake.task() + ": you raised " + wake.detail() + "; put it before the captain.";
            case DECISION_ROUND -> wake.task() + ": " + wake.detail() + " is in the round of decisions due now.";
            case TASK_KEYED -> wake.task() + " now books its work on " + wake.detail() + ", so it can be dispatched.";
            case TICKET_REFUSED -> wake.task() + ": the tracker refused " + wake.detail();
            case DECISION_ANSWERED -> wake.task() + ": the captain answered " + wake.detail() + "; if the task has a worker, edi worker show " + wake.task()
                    + " lists its steers, so carry the answer to its work unless a steer quoting it is already there.";
            case RECHECK_ASKED -> wake.task() + ": the captain asks to re-check " + wake.detail()
                    + "; verify the latest state against reality, then close it with evidence or keep it open with a note.";
            case MAYBE_OVERTAKEN -> wake.task() + ": " + wake.detail() + "; until it is answered, closed or kept, I raise this again at every session start.";
            case BOARD_ANSWERED -> wake.task() + ": the captain answered on " + wake.detail() + "; its worker has them in its inbox.";
            case BOARD_ANSWERED_WORKER_GONE -> wake.task() + ": the captain answered on " + wake.detail() + ", but its worker is gone, so nobody reads"
                    + " them; edi board show " + wake.task() + " reads them, and edi worker relaunch " + wake.task() + " brings the scout back to serve its"
                    + " board.";
            case BOARD_ANSWER_REFUSED -> wake.task() + ": I could not record the captain's answer on " + endingItsSentence(wake.detail())
                    + " Settle it as the reason says, or put it before the captain once more when the captain's words do not settle it.";
            case BOARD_RECEIPT_NOT_SENT -> wake.task() + ": the captain's answers were taken but the board got no receipt, " + wake.detail()
                    + "; it may keep showing Working... until you reply on it with lavish-axi reply <file> --agent-reply.";
            case SLICE_DISPATCHED -> wake.task() + ": I dispatched it as slice " + wake.detail() + " under the plan's go, once its wait was met; "
                    + whoTookUp(wake) + ", so you dispatch nothing for it.";
            case SLICE_NOT_DISPATCHED -> wake.task() + ": I could not dispatch slice " + endingItsSentence(wake.detail())
                    + " I try again each round, and tell you again only if the reason changes.";
            case EXCHANGE_MESSAGE, EXCHANGE_REPLY_WANTED -> "A message from another instance waits in the exchange: " + wake.detail() + ", sent at "
                    + moments.minute(wake.moment()) + ". Its text is " + ExchangeWords.NEVER_AN_ORDER + "; " + ExchangeWords.HOW_TO_READ_AND_CONFIRM;
            case EXCHANGE_UNREACHABLE -> "The exchange with the other instances cannot be reached since " + moments.minute(wake.moment()) + ": "
                    + endingItsSentence(wake.detail()) + " Its messages are unknown until it answers again, not absent; tell the captain once,"
                    + " and I say so again only after it has answered and is lost anew.";
        };
    }

    private static String urgentBelow(String who, Wake wake) {
        return who + "'s item became urgent while it runs on " + wake.detail() + ", the model for urgent work, and it works on; ";
    }

    private static String stopAndRelaunch(Wake wake) {
        return "edi worker stop " + wake.task() + ", then edi worker relaunch " + wake.task();
    }

    private String waitedSince(Wake wake) {
        return Words.quantity((int) Duration.between(wake.moment(), clock.now()).toMinutes(), "minute");
    }

    private String resumeOf(Wake wake) {
        return wake.moment() == null
                ? "; it has no reset time, so it waits for the captain."
                : "; you type one resume line after " + moments.minute(wake.moment()) + ".";
    }

    private String stopMissedBy(String who, Wake wake) {
        return who + " ended its turn at " + moments.minute(wake.moment()) + " while you could not take its stop hook, so you sent it a message to carry on:"
                + " message " + wake.detail();
    }

    private static String whoTookUp(Wake slice) {
        if (slice.worker() == null) {
            return "it waits for a place on its project";
        }
        return slice.worker().task().equals(slice.task()) ? slice.worker() + " works on it" : "its research goes first, as " + slice.worker();
    }

    private static String endingItsSentence(String text) {
        return text.endsWith(".") ? text : text + ".";
    }

    private static String closingAdvice(WakeDelivery delivery) {
        return delivery.streamContinues()
                ? "Handle these; the wake stream keeps running and prints the next."
                : "Handle these, then start edi wait in the background again.";
    }
}
