package io.github.ythibos.edi.domain.wake;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.primary.TurnKind;

class WakeKindTest {

    @Test
    void namesAWorkersQuestionBlockAndDoneTheChecksOfAMergeTheCaptainsWordForAnActAndAMessageWantingAReplyAsDeliveredAtOnceAndNothingThatSpeaksToTheCaptain() {
        assertThat(Arrays.stream(WakeKind.values()).filter(WakeKind::isDeliveredAtOnceInQuiet))
                .containsExactly(WakeKind.NEEDS_DECISION, WakeKind.BLOCKED, WakeKind.DONE, WakeKind.CHECKS_TO_RUN, WakeKind.WORD_GIVEN,
                        WakeKind.EXCHANGE_REPLY_WANTED);
    }

    @Test
    void startsATurnOfTheKindOfWhatItTells() {
        assertThat(wakesStarting(TurnKind.WORKER_NEEDS_YOU)).containsExactly(WakeKind.NEEDS_DECISION, WakeKind.BLOCKED, WakeKind.FAILED);
        assertThat(wakesStarting(TurnKind.WORKER_DONE)).containsExactly(WakeKind.DONE);
        assertThat(wakesStarting(TurnKind.OTHER_NEWS)).containsExactly(WakeKind.DRAFT_MERGED, WakeKind.WORD_GIVEN, WakeKind.DRAFT_CLOSED, WakeKind.DELIVERY_FAILED,
                WakeKind.DECISION_RAISED, WakeKind.DECISION_ROUND, WakeKind.DECISION_ANSWERED, WakeKind.RECHECK_ASKED, WakeKind.MAYBE_OVERTAKEN,
                WakeKind.BOARD_ANSWERED, WakeKind.BOARD_ANSWERED_WORKER_GONE, WakeKind.BOARD_ANSWER_REFUSED, WakeKind.BOARD_RECEIPT_NOT_SENT,
                WakeKind.EXCHANGE_MESSAGE, WakeKind.EXCHANGE_REPLY_WANTED, WakeKind.EXCHANGE_UNREACHABLE);
        assertThat(wakesStarting(TurnKind.TYPED)).isEmpty();
        assertThat(wakesStarting(TurnKind.FOLLOW_UP)).isEmpty();
    }

    private static List<WakeKind> wakesStarting(TurnKind kind) {
        return Arrays.stream(WakeKind.values()).filter(wake -> wake.turnKind() == kind).toList();
    }
}
