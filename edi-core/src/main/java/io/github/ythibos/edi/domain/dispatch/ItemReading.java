package io.github.ythibos.edi.domain.dispatch;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.task.TaskSize;

public record ItemReading(List<DecisionNumber> asked) {

    public static final int MOST_QUESTIONS = 5;

    public ItemReading {
        asked = List.copyOf(asked);
        if (new HashSet<>(asked).size() < asked.size()) {
            throw new IllegalArgumentException("A reading names each question it asked once.");
        }
        if (asked.size() > MOST_QUESTIONS) {
            throw new Refusal(Rule.ITEM_READ, "The reading of an item puts at most " + MOST_QUESTIONS + " questions to the captain in one round, not "
                    + asked.size() + ".");
        }
    }

    public static boolean isOwedBefore(CategoryId category, Intake intake) {
        return comesFromAnItem(intake) && !category.isMechanical() && intake.size() != TaskSize.XS;
    }

    public boolean foundNothingOpen() {
        return asked.isEmpty();
    }

    public void requireAnsweredAmong(Collection<DecisionNumber> answered, TaskId task) {
        List<String> unanswered = asked.stream().filter(question -> !answered.contains(question)).map(DecisionNumber::toString).toList();
        if (!unanswered.isEmpty()) {
            throw new Refusal(Rule.ITEM_READ, "Among the answered decisions of " + task + " there is no " + String.join(", no ", unanswered)
                    + "; the reading is recorded once each question it asked is answered and its answer is written into the item.");
        }
    }

    private static boolean comesFromAnItem(Intake intake) {
        return intake.kind() == TaskKind.SHIP && (intake.size() != null || intake.projects().stream().anyMatch(ProjectName::isEdiItself));
    }
}
