package io.github.ythibos.edi.domain.task;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import io.github.ythibos.edi.domain.landing.AfterTheMergedHead;
import io.github.ythibos.edi.domain.landing.BranchCommit;

public sealed interface StageTrigger {

    record Dispatch(Holds holds, List<TaskId> unmetWaits, boolean capacityFree) implements StageTrigger {

        public Dispatch {
            unmetWaits = List.copyOf(unmetWaits);
        }
    }

    record TakenByThePrimary(Holds holds, List<TaskId> unmetWaits, boolean deliversADraftForReview) implements StageTrigger {

        public TakenByThePrimary {
            unmetWaits = List.copyOf(unmetWaits);
        }
    }

    record DoneReported(
            List<String> uncommittedPaths,
            List<String> snapshotVersions,
            List<Integer> unacknowledgedMessages,
            Optional<String> heldByItsRun,
            List<String> handOverGaps,
            boolean reportFiled) implements StageTrigger {

        public DoneReported {
            uncommittedPaths = List.copyOf(uncommittedPaths);
            snapshotVersions = List.copyOf(snapshotVersions);
            unacknowledgedMessages = List.copyOf(unacknowledgedMessages);
            handOverGaps = List.copyOf(handOverGaps);
        }

        public DoneReported withMessagesWaiting(List<Integer> waiting) {
            return new DoneReported(uncommittedPaths, snapshotVersions, waiting, heldByItsRun, handOverGaps, reportFiled);
        }
    }

    record FinishedByThePrimary(DoneReported done) implements StageTrigger {

        public FinishedByThePrimary {
            Objects.requireNonNull(done, "The primary's finish carries what its done claims.");
        }
    }

    record ForgeObserved(boolean draft, Optional<String> heldByItsRun, boolean checksFailing, boolean atTheDeliveredHead, boolean textRefused,
            Optional<String> missingReleaseLabels) implements StageTrigger {
    }

    record Change(ChangeCause cause) implements StageTrigger {

        public Change {
            Objects.requireNonNull(cause, "A change says what began it.");
        }
    }

    record RequestMerged(String mergedHead, AfterTheMergedHead after) implements StageTrigger {

        public RequestMerged {
            if (mergedHead == null || mergedHead.isBlank()) {
                throw new IllegalArgumentException("A followed merge records the head the forge merged.");
            }
            Objects.requireNonNull(after, "A followed merge knows what the task made after its merged head.");
        }
    }

    record LandingObserved(boolean landedCommitInTheBase, List<BranchCommit> commitsAfterTheMergedHead) implements StageTrigger {

        public LandingObserved {
            commitsAfterTheMergedHead = List.copyOf(commitsAfterTheMergedHead);
        }
    }

    record CleanUp(Set<Leftover> leftovers, boolean reportFiled, String reason) implements StageTrigger {

        public static final String BY_HAND = "cleaned up";

        public CleanUp {
            leftovers = Set.copyOf(leftovers);
            Objects.requireNonNull(reason, "A clean-up says why the task was retired.");
        }

        public static String onItsOwn(String reason) {
            return "retired on its own: " + reason;
        }
    }

    record CaptainItemAnswered(Holds holdsAfterTheAnswer) implements StageTrigger {
    }

    record Drop(CaptainsWord word, List<String> unlandedWork, boolean discardingWork) implements StageTrigger {

        public Drop {
            Objects.requireNonNull(word, "A task is dropped only on the captain's word.");
            unlandedWork = List.copyOf(unlandedWork);
        }
    }
}
