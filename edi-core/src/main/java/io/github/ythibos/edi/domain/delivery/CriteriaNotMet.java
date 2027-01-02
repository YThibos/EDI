package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.decision.DecisionOption;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.decision.Recommendation;
import io.github.ythibos.edi.domain.status.WorkerWords;
import io.github.ythibos.edi.domain.task.TaskId;

public record CriteriaNotMet(TaskId task, AccountedCriteria accounted) {

    private static final OptionKey MEET_THEM = new OptionKey('A');
    private static final OptionKey WITHOUT_THEM = new OptionKey('B');
    private static final OptionKey LATER = new OptionKey('C');
    private static final Set<OptionKey> ACCEPTING = Set.of(WITHOUT_THEM, LATER);

    public CriteriaNotMet {
        Objects.requireNonNull(task, "A criterion not met is one of a task's delivery.");
        Objects.requireNonNull(accounted, () -> "The delivery of " + task + " accounts for its criteria, if only for none.");
    }

    public static boolean sendsItsTaskBack(Decision answered) {
        return isAboutCriteriaNotMet(answered) && !answered.answer().closesAsOvertaken() && !acceptsTheDelivery(answered);
    }

    public boolean isToBeAskedAfter(List<Decision> raisedOnTheTask) {
        List<Decision> asked = raisedOnTheTask.stream().filter(CriteriaNotMet::isAboutCriteriaNotMet).toList();
        if (accounted.notMet().isEmpty()) {
            return asked.stream().anyMatch(decision -> decision.isOpen() && !isTheQuestionOf(decision));
        }
        return asked.isEmpty() || !isTheQuestionOf(asked.getLast()) || choseToHaveThemMet(asked.getLast());
    }

    public DecisionCard card() {
        return new DecisionCard(titleFor(task), context(), options(), recommendation());
    }

    private static boolean acceptsTheDelivery(Decision answered) {
        return answered.answer().choosesAnOption() && ACCEPTING.contains(answered.answer().option());
    }

    private static boolean isAboutCriteriaNotMet(Decision decision) {
        return decision.card().title().equals(titleFor(decision.task()));
    }

    private static String titleFor(TaskId task) {
        return "Accept the delivery of " + task + " with acceptance criteria not met?";
    }

    private boolean isTheQuestionOf(Decision decision) {
        return decision.card().context().equals(card().context());
    }

    private static boolean choseToHaveThemMet(Decision decision) {
        return decision.answer() != null && MEET_THEM.equals(decision.answer().option());
    }

    private String context() {
        List<CriteriaAccount.Line> notMet = accounted.notMet();
        if (notMet.isEmpty()) {
            return "The delivery note of " + task + " reported criteria as not met, and its latest delivery reports none any more, so nothing is left to choose.";
        }
        return "The delivery note of " + task + " reports " + notMet.stream().map(CriteriaAccount.Line::criterion).distinct().count() + " of the "
                + accounted.criteria().numbers().size() + " numbered acceptance criteria of its item as not met:\n"
                + notMet.stream().map(this::inWords).collect(Collectors.joining("\n"));
    }

    private String inWords(CriteriaAccount.Line notMet) {
        return "Criterion " + notMet.criterion() + ", \"" + accounted.criteria().wordingOf(notMet.criterion()) + "\", is not met, in "
                + WorkerWords.quoted(notMet.reasonNotMet());
    }

    private static List<DecisionOption> options() {
        return List.of(new DecisionOption(MEET_THEM, "Have them met: the worker goes on with the task, or a follow-up task does once its request is merged"),
                new DecisionOption(WITHOUT_THEM, "Accept the delivery without them: the item no longer asks for them"),
                new DecisionOption(LATER, "Accept the delivery and put them on the backlog as an item of their own"));
    }

    private Recommendation recommendation() {
        return accounted.notMet().isEmpty()
                ? new Recommendation(WITHOUT_THEM, "the latest delivery reports no criterion as not met, so it can be accepted as it stands")
                : new Recommendation(MEET_THEM, "the item asks for them, and a criterion left open at the merge is easily forgotten");
    }
}
