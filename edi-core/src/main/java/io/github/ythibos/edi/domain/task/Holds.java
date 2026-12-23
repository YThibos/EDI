package io.github.ythibos.edi.domain.task;

import static java.util.function.Predicate.not;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.Hold.OpenDecision;

public record Holds(List<Hold> held) {

    public Holds {
        held = List.copyOf(held);
    }

    public static Holds none() {
        return new Holds(List.of());
    }

    public Holds with(Hold hold) {
        refuseARepeatOf(hold);
        return new Holds(Stream.concat(held.stream(), Stream.of(hold)).toList());
    }

    public Holds answered(DecisionNumber number) {
        if (!openDecisions().contains(number)) {
            throw new Refusal(Rule.TASK_HOLD, "The task does not wait: " + number + " waits for its answer.");
        }
        return without(hold -> hold instanceof OpenDecision decision && decision.number().equals(number));
    }

    public Holds released(Hold hold) {
        if (hold instanceof OpenDecision decision) {
            throw new Refusal(Rule.TASK_HOLD, decision.number() + " holds the task until it is answered; answering it releases it.");
        }
        if (held.stream().noneMatch(hold::repeats)) {
            throw new Refusal(Rule.TASK_HOLD, "The task does not wait: " + hold.reason() + ".");
        }
        return without(hold::repeats);
    }

    public Holds released() {
        return without(not(Hold::isReleasedByItsAnswer));
    }

    public boolean isEmpty() {
        return held.isEmpty();
    }

    public boolean holdsOnlyOpenDecisions() {
        return held.stream().allMatch(Hold::isReleasedByItsAnswer);
    }

    public boolean holdsOnlyOpenDecisionsAmong(List<DecisionNumber> decisions) {
        return held.stream().allMatch(hold -> hold instanceof OpenDecision open && decisions.contains(open.number()));
    }

    public List<DecisionNumber> openDecisions() {
        return held.stream().filter(OpenDecision.class::isInstance).map(OpenDecision.class::cast).map(OpenDecision::number).toList();
    }

    public String openDecisionsInWords() {
        return String.join(" and ", openDecisions().stream().map(DecisionNumber::toString).toList());
    }

    public List<Hold> releasable() {
        return held.stream().filter(not(Hold::isReleasedByItsAnswer)).toList();
    }

    public Optional<Hold> ofKind(HoldKind kind) {
        return held.stream().filter(hold -> hold.kind() == kind).findFirst();
    }

    public Optional<Hold.OutsideWait> outsideWait() {
        return ofKind(HoldKind.OUTSIDE).map(Hold.OutsideWait.class::cast);
    }

    public Optional<Instant> onTheCaptainSince() {
        return held.stream().filter(hold -> hold.kind().waitsOnTheCaptain()).map(Hold::since).min(Comparator.naturalOrder());
    }

    public List<String> reasons() {
        return held.stream().map(Hold::reason).toList();
    }

    private void refuseARepeatOf(Hold hold) {
        Optional<Hold> repeated = held.stream().filter(hold::repeats).findFirst();
        if (repeated.isPresent()) {
            throw new Refusal(Rule.TASK_HOLD, "The task already waits: " + repeated.get().reason() + ".");
        }
    }

    private Holds without(Predicate<Hold> leaving) {
        return new Holds(held.stream().filter(not(leaving)).toList());
    }
}
