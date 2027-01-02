package io.github.ythibos.edi.domain.delivery;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.StepStanding.NotChecked;
import io.github.ythibos.edi.domain.delivery.StepStanding.PutBack;
import io.github.ythibos.edi.domain.delivery.StepStanding.Replaced;
import io.github.ythibos.edi.domain.delivery.StepStanding.TickedByTheCaptain;
import io.github.ythibos.edi.domain.delivery.StepStanding.TickedOnAFact;
import io.github.ythibos.edi.domain.delivery.StepStanding.Waiting;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.AskAnswered;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingChecked;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingClosed;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingMet;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingNotChecked;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingPutBack;
import io.github.ythibos.edi.domain.event.DomainEvent.StepFactReadable;
import io.github.ythibos.edi.domain.event.DomainEvent.StepFactUnreadable;
import io.github.ythibos.edi.domain.event.DomainEvent.StepsAfterLandingListed;
import io.github.ythibos.edi.domain.event.DomainEvent.StopReplaced;
import io.github.ythibos.edi.domain.task.TaskId;

public record StepsOfALanding(TaskId task, List<StepAfterLanding> steps, Map<Integer, StepStanding> standings, List<String> goodToKnow,
        List<String> proven, Map<Integer, String> unreadableFacts, Set<Integer> everPutBack, Map<Integer, Instant> listedAt, boolean looksHeldBack) {

    private static final StepStanding WAITING = new Waiting();

    public StepsOfALanding {
        steps = List.copyOf(steps);
        standings = Map.copyOf(standings);
        goodToKnow = List.copyOf(goodToKnow);
        proven = List.copyOf(proven);
        unreadableFacts = Map.copyOf(unreadableFacts);
        everPutBack = Set.copyOf(everPutBack);
        listedAt = Map.copyOf(listedAt);
    }

    public StepsOfALanding(TaskId task, List<StepAfterLanding> steps, Map<Integer, StepStanding> standings, List<String> goodToKnow,
            List<String> proven) {
        this(task, steps, standings, goodToKnow, proven, Map.of(), Set.of(), Map.of(), false);
    }

    public static List<StepsOfALanding> amongRecorded(List<RecordedStepEvent> recorded) {
        Map<TaskId, Instant> listings = latestListingMomentOfEachTask(recorded);
        return amongEvents(recorded.stream().map(RecordedStepEvent::event).toList()).stream().map(landing -> landing.listedAsIn(listings)).toList();
    }

    public static List<StepsOfALanding> amongEvents(List<DomainEvent> stepEvents) {
        Map<TaskId, Map<Integer, StepStanding>> standingsOfEachTask = standingsOfEachTask(stepEvents);
        Map<TaskId, Map<Integer, String>> unreadableFactsOfEachTask = unreadableFactsOfEachTask(stepEvents);
        Map<TaskId, Set<Integer>> putBackOfEachTask = stepsEverPutBackOfEachTask(stepEvents);
        WritersOfKeptStops writers = WritersOfKeptStops.among(stepEvents);
        return latestListingOfEachTask(stepEvents).values().stream()
                .map(listing -> new StepsOfALanding(listing.task(), numbered(listing).stream().map(writers::withItsWriter).toList(),
                        standingsOfEachTask.getOrDefault(listing.task(), Map.of()), listing.goodToKnow(), listing.proven(),
                        unreadableFactsOfEachTask.getOrDefault(listing.task(), Map.of()), putBackOfEachTask.getOrDefault(listing.task(), Set.of()), Map.of(), false))
                .toList();
    }

    public CallKey call() {
        return new CallKey.OfTheSteps(task);
    }

    public List<StepAfterLanding> open() {
        return steps.stream().filter(step -> standingOf(step).isOpen()).toList();
    }

    public StepsOfALanding withLooksHeldBack() {
        return new StepsOfALanding(task, steps, standings, goodToKnow, proven, unreadableFacts, everPutBack, listedAt, true);
    }

    public StepsOfALanding holdingOnly(Predicate<StepAfterLanding> held) {
        return new StepsOfALanding(task, steps.stream().filter(held).toList(), standings, goodToKnow, proven, unreadableFacts, everPutBack, listedAt, looksHeldBack);
    }

    private StepsOfALanding listedAsIn(Map<TaskId, Instant> listings) {
        Map<Integer, Instant> moments = steps.stream().filter(step -> listings.containsKey(step.writtenBy()))
                .collect(Collectors.toMap(StepAfterLanding::number, step -> listings.get(step.writtenBy())));
        return new StepsOfALanding(task, steps, standings, goodToKnow, proven, unreadableFacts, everPutBack, moments, looksHeldBack);
    }

    public boolean hasAnOpenLook() {
        return open().stream().anyMatch(StepsOfALanding::isALook);
    }

    public List<StepAfterLanding> openForTheCaptain() {
        return open().stream().filter(this::isForTheCaptain).toList();
    }

    public List<StepAfterLanding> openForThePrimary() {
        return open().stream().filter(this::isForThePrimary).toList();
    }

    public List<OpenCheck> openChecks() {
        return openForThePrimary().stream().map(step -> new OpenCheck(step, standingOf(step), unreadableFactOf(step))).toList();
    }

    public List<OpenAsk> openAsks() {
        return open().stream().filter(StepAfterLanding::asksForTheCaptainsWord).map(this::askOf).toList();
    }

    private OpenAsk askOf(StepAfterLanding step) {
        return new OpenAsk(step, standingOf(step), unreadableFactOf(step), waitsUnjudgedSince(step));
    }

    public StepsOfALanding withoutItsAsks() {
        return holdingOnly(step -> !step.asksForTheCaptainsWord());
    }

    public List<StepAfterLanding> openStops() {
        return open().stream().filter(StepAfterLanding::isAStop).toList();
    }

    public List<StepAfterLanding> tickedStops() {
        return steps.stream().filter(step -> step.isAStop() && standingOf(step).isTicked()).toList();
    }

    public List<StepAfterLanding> replacedStops() {
        return steps.stream().filter(this::isReplaced).toList();
    }

    public List<StepAfterLanding> stepsOfTheCaptain() {
        return steps.stream().filter(step -> !isReplaced(step) && standingOf(step).evidenceThatTicked().isEmpty() && isForTheCaptain(step)).toList();
    }

    public List<CheckedStep> stepsTickedOnEvidence() {
        return steps.stream().flatMap(step -> standingOf(step).evidenceThatTicked().map(evidence -> new CheckedStep(step, evidence)).stream()).toList();
    }

    public List<StepAfterLanding> openToTheirFact() {
        return steps.stream().filter(this::isOpenToItsFact).toList();
    }

    public Optional<String> unreadableFactOf(StepAfterLanding step) {
        return Optional.ofNullable(unreadableFacts.get(step.number())).filter(_ -> isOpenToItsFact(step));
    }

    public Optional<Instant> waitsUnjudgedSince(StepAfterLanding step) {
        return Optional.ofNullable(listedAt.get(step.number())).filter(_ -> standingOf(step).isOpen() && !isJudgedByItsFact(step));
    }

    private boolean isJudgedByItsFact(StepAfterLanding step) {
        return isOpenToItsFact(step) && unreadableFactOf(step).isEmpty();
    }

    private boolean isOpenToItsFact(StepAfterLanding step) {
        return step.written().factToRead().isPresent() && standingOf(step).isOpen() && !everPutBack.contains(step.number());
    }

    public StepStanding standingOf(StepAfterLanding step) {
        return standings.getOrDefault(step.number(), WAITING);
    }

    public boolean waitsOnTheCaptain() {
        return !openForTheCaptain().isEmpty();
    }

    public boolean listsAStepOfTheCaptain() {
        return !stepsOfTheCaptain().isEmpty();
    }

    private boolean isForTheCaptain(StepAfterLanding step) {
        return !isForThePrimary(step) && !isAnAskOffTheList(step) && !(looksHeldBack && isALook(step));
    }

    private boolean isAnAskOffTheList(StepAfterLanding step) {
        return step.asksForTheCaptainsWord() && !askOf(step).isOnTheList();
    }

    private static boolean isALook(StepAfterLanding step) {
        return step.written().kind() == StepKind.LOOK;
    }

    private boolean isForThePrimary(StepAfterLanding step) {
        return step.written().kind() == StepKind.CHECK && standingOf(step).leavesACheckWithThePrimary();
    }

    private boolean isReplaced(StepAfterLanding step) {
        return standingOf(step) instanceof Replaced;
    }

    private static Map<TaskId, Map<Integer, StepStanding>> standingsOfEachTask(List<DomainEvent> stepEvents) {
        Map<TaskId, Map<Integer, StepStanding>> standings = new HashMap<>();
        stepEvents.forEach(event -> follow(event, standings.computeIfAbsent(event.task(), _ -> new HashMap<>())));
        return standings;
    }

    private static void follow(DomainEvent event, Map<Integer, StepStanding> standings) {
        switch (event) {
            case StepAfterLandingClosed closed -> standings.put(closed.step(), new TickedByTheCaptain());
            case StepAfterLandingChecked checked -> standings.put(checked.step(), StepStanding.after(checked.check()));
            case StepAfterLandingMet met -> standings.put(met.step(), new TickedOnAFact(met.met()));
            case StepAfterLandingNotChecked notChecked -> standings.put(notChecked.step(), new NotChecked(notChecked.because(), notChecked.at()));
            case StopReplaced replaced -> standings.put(replaced.step(), Replaced.after(standings.getOrDefault(replaced.step(), WAITING)));
            case StepAfterLandingPutBack putBack -> standings.put(putBack.step(), new PutBack(putBack.evidence()));
            case AskAnswered answered -> standings.put(answered.step(), answered.answer().standingSince(answered.at(),
                    standings.getOrDefault(answered.step(), WAITING)));
            default -> { }
        }
    }

    private static Map<TaskId, Map<Integer, String>> unreadableFactsOfEachTask(List<DomainEvent> stepEvents) {
        Map<TaskId, Map<Integer, String>> unreadable = new HashMap<>();
        stepEvents.forEach(event -> followTheFact(event, unreadable.computeIfAbsent(event.task(), _ -> new HashMap<>())));
        return unreadable;
    }

    private static void followTheFact(DomainEvent event, Map<Integer, String> unreadable) {
        switch (event) {
            case StepFactUnreadable fact -> unreadable.put(fact.step(), fact.because());
            case StepFactReadable fact -> unreadable.remove(fact.step());
            default -> { }
        }
    }

    private static Map<TaskId, Set<Integer>> stepsEverPutBackOfEachTask(List<DomainEvent> stepEvents) {
        return stepEvents.stream().filter(StepAfterLandingPutBack.class::isInstance).map(StepAfterLandingPutBack.class::cast)
                .collect(Collectors.groupingBy(StepAfterLandingPutBack::task, Collectors.mapping(StepAfterLandingPutBack::step, Collectors.toSet())));
    }

    private static Map<TaskId, Instant> latestListingMomentOfEachTask(List<RecordedStepEvent> recorded) {
        Map<TaskId, Instant> moments = new HashMap<>();
        recorded.stream().filter(event -> event.event() instanceof StepsAfterLandingListed).forEach(listed -> moments.put(listed.event().task(), listed.at()));
        return moments;
    }

    private static Map<TaskId, StepsAfterLandingListed> latestListingOfEachTask(List<DomainEvent> stepEvents) {
        Map<TaskId, StepsAfterLandingListed> latest = new LinkedHashMap<>();
        stepEvents.stream().filter(StepsAfterLandingListed.class::isInstance).map(StepsAfterLandingListed.class::cast)
                .forEach(listing -> latest.put(listing.task(), listing));
        return latest;
    }

    public static List<StepAfterLanding> numbered(StepsAfterLandingListed listing) {
        return IntStream.range(0, listing.steps().size())
                .mapToObj(index -> new StepAfterLanding(listing.task(), index + 1, listing.steps().get(index)))
                .toList();
    }
}
