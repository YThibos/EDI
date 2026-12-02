package io.github.ythibos.edi.application.fleet;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.landing.BranchCommit;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskStage;

public record FinishingTask(Task task, Delivery delivery, List<BranchCommit> commitsAfterTheMergedHead, List<String> cleanupFindings) {

    public FinishingTask {
        commitsAfterTheMergedHead = List.copyOf(commitsAfterTheMergedHead);
        cleanupFindings = List.copyOf(cleanupFindings);
    }

    public Standing standing() {
        if (task.stage().isHandedOver()) {
            return handedOverStanding();
        }
        if (hasWorkNotLanded()) {
            return Standing.NOT_LANDED;
        }
        return task.stage() == TaskStage.MERGED ? Standing.MERGED : Standing.LANDED;
    }

    private Standing handedOverStanding() {
        return task.intake().kind() == TaskKind.SCOUT ? Standing.REPORT_READY : Standing.DELIVERED;
    }

    private boolean hasWorkNotLanded() {
        return !cleanupFindings.isEmpty() || !commitsAfterTheMergedHead.isEmpty();
    }

    public Optional<String> whatHasNotLanded() {
        return whatHasNotLanded(FinishingTask::asWritten);
    }

    public Optional<String> whatHasNotLanded(UnaryOperator<String> subjectWords) {
        if (!cleanupFindings.isEmpty()) {
            return Optional.of("its cleanup found work that has not landed: " + String.join("; ", cleanupFindings));
        }
        if (!commitsAfterTheMergedHead.isEmpty()) {
            return Optional.of(commitsNotLanded(subjectWords));
        }
        return Optional.empty();
    }

    private static String asWritten(String subject) {
        return "\"" + subject + "\"";
    }

    private String commitsNotLanded(UnaryOperator<String> subjectWords) {
        String count = commitsAfterTheMergedHead.size() == 1 ? "1 commit" : commitsAfterTheMergedHead.size() + " commits";
        return count + " not landed: " + commitsAfterTheMergedHead.stream().map(commit -> named(commit, subjectWords)).collect(Collectors.joining(", "));
    }

    private static String named(BranchCommit commit, UnaryOperator<String> subjectWords) {
        return commit.subject().isEmpty() ? "commit " + commit.shortId() : "commit " + commit.shortId() + " " + subjectWords.apply(commit.subject());
    }

    public Optional<Delivery> requestMergedElsewhere() {
        return Optional.ofNullable(delivery).filter(Delivery::isStacked).filter(Delivery::isMerged);
    }

    public enum Standing {
        REPORT_READY,
        DELIVERED,
        MERGED,
        LANDED,
        NOT_LANDED;

        public String word() {
            return name().toLowerCase(Locale.ROOT).replace('_', ' ');
        }
    }
}
