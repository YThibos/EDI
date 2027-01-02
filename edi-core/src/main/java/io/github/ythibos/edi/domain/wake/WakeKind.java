package io.github.ythibos.edi.domain.wake;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

import io.github.ythibos.edi.domain.primary.TurnKind;

public enum WakeKind {
    NEEDS_DECISION,
    BLOCKED,
    FAILED,
    DONE,
    LAUNCH_FAILED,
    ASKED_TO_TRUST,
    DEFERRED_LAUNCH_FAILED,
    USAGE_LIMIT,
    LIMIT_RESUME_HELD_BACK,
    CONTEXT_FULL,
    STOP_MISSED,
    STOP_MISSED_NOTICE_WAITING,
    WORKER_DIED,
    STOPPED_ON_AN_ERROR,
    SILENT_SINCE_LAUNCH,
    ON_ANOTHER_LOGIN,
    LOST_IN_OUTAGE,
    WORKER_STALE,
    BUSY_TOO_LONG,
    URGENT_ON_A_SMALLER_MODEL,
    URGENT_ON_AN_OVERRIDE_TO_A_SMALLER_MODEL,
    HEAVY_RUNS_AT_ONCE,
    REVIEW_CUT_OFF,
    REVIEW_CUT_OFF_TWICE,
    WAIT_ENDED,
    QUESTION_UNANSWERED,
    HOLD_DUE,
    DRAFT_MERGED,
    CHECKS_TO_RUN,
    WORD_GIVEN,
    DRAFT_CLOSED,
    DELIVERY_FAILED,
    CLEANUP_REFUSED,
    RETIRED_ON_ITS_OWN,
    RETIRED_OWING_ITS_PROMOTION,
    PRIMARY_TASK_CHANGING,
    FOLLOW_UP_HELD_BACK,
    DECISION_RAISED,
    DECISION_ROUND,
    TASK_KEYED,
    TICKET_REFUSED,
    DECISION_ANSWERED,
    RECHECK_ASKED,
    MAYBE_OVERTAKEN,
    BOARD_ANSWERED,
    BOARD_ANSWERED_WORKER_GONE,
    BOARD_ANSWER_REFUSED,
    BOARD_RECEIPT_NOT_SENT,
    SLICE_DISPATCHED,
    SLICE_NOT_DISPATCHED,
    EXCHANGE_MESSAGE,
    EXCHANGE_REPLY_WANTED,
    EXCHANGE_UNREACHABLE;

    private static final Set<WakeKind> DELIVERED_AT_ONCE_IN_QUIET = EnumSet.of(NEEDS_DECISION, BLOCKED, DONE, CHECKS_TO_RUN, WORD_GIVEN, EXCHANGE_REPLY_WANTED);
    private static final Set<WakeKind> OF_THE_EXCHANGE = EnumSet.of(EXCHANGE_MESSAGE, EXCHANGE_REPLY_WANTED, EXCHANGE_UNREACHABLE);

    public static WakeKind named(String word) {
        return Arrays.stream(values())
                .filter(kind -> kind.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No wake is called " + word + "."));
    }

    public boolean isDeliveredAtOnceInQuiet() {
        return DELIVERED_AT_ONCE_IN_QUIET.contains(this);
    }

    public TurnKind turnKind() {
        return switch (this) {
            case NEEDS_DECISION, BLOCKED, FAILED -> TurnKind.WORKER_NEEDS_YOU;
            case DONE -> TurnKind.WORKER_DONE;
            case DECISION_RAISED, DECISION_ROUND, DECISION_ANSWERED, WORD_GIVEN, RECHECK_ASKED, MAYBE_OVERTAKEN, BOARD_ANSWERED, BOARD_ANSWERED_WORKER_GONE,
                    BOARD_ANSWER_REFUSED, BOARD_RECEIPT_NOT_SENT, DRAFT_MERGED, DRAFT_CLOSED, DELIVERY_FAILED, EXCHANGE_MESSAGE, EXCHANGE_REPLY_WANTED,
                    EXCHANGE_UNREACHABLE -> TurnKind.OTHER_NEWS;
            case LAUNCH_FAILED, ASKED_TO_TRUST, DEFERRED_LAUNCH_FAILED, USAGE_LIMIT, LIMIT_RESUME_HELD_BACK, CONTEXT_FULL, STOP_MISSED,
                    STOP_MISSED_NOTICE_WAITING, WORKER_DIED, STOPPED_ON_AN_ERROR, SILENT_SINCE_LAUNCH, ON_ANOTHER_LOGIN, LOST_IN_OUTAGE, WORKER_STALE,
                    BUSY_TOO_LONG, URGENT_ON_A_SMALLER_MODEL, URGENT_ON_AN_OVERRIDE_TO_A_SMALLER_MODEL, HEAVY_RUNS_AT_ONCE, REVIEW_CUT_OFF,
                    REVIEW_CUT_OFF_TWICE, WAIT_ENDED, QUESTION_UNANSWERED, HOLD_DUE, CHECKS_TO_RUN,
                    CLEANUP_REFUSED, RETIRED_ON_ITS_OWN, RETIRED_OWING_ITS_PROMOTION, PRIMARY_TASK_CHANGING, FOLLOW_UP_HELD_BACK, TASK_KEYED,
                    TICKET_REFUSED, SLICE_DISPATCHED, SLICE_NOT_DISPATCHED -> TurnKind.UPKEEP;
        };
    }

    public boolean concernsATask() {
        return !OF_THE_EXCHANGE.contains(this);
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
