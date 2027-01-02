package io.github.ythibos.edi.web.console;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.fleet.AskWaiting;
import io.github.ythibos.edi.application.fleet.FinishingTask;
import io.github.ythibos.edi.application.fleet.FleetSnapshot;
import io.github.ythibos.edi.application.fleet.LandedTask;
import io.github.ythibos.edi.application.fleet.OngoingTask;
import io.github.ythibos.edi.application.fleet.OpenDecision;
import io.github.ythibos.edi.application.fleet.ParkedTask;
import io.github.ythibos.edi.application.fleet.ReadyForReview;
import io.github.ythibos.edi.application.fleet.MergedDeliveryWaiting;
import io.github.ythibos.edi.application.fleet.StepCheckedForTheCaptain;
import io.github.ythibos.edi.application.fleet.TaskLinks;
import io.github.ythibos.edi.application.fleet.TicketWaiting;
import io.github.ythibos.edi.application.fleet.WaitingBoard;
import io.github.ythibos.edi.application.fleet.WaitsOn;
import io.github.ythibos.edi.application.fleet.WorkerQuestion;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.delivery.AnswerToAnAsk;
import io.github.ythibos.edi.domain.delivery.AskedAct;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.delivery.MetFact;
import io.github.ythibos.edi.domain.delivery.OpenAsk;
import io.github.ythibos.edi.domain.delivery.StepAfterLanding;
import io.github.ythibos.edi.domain.delivery.StepCheck;
import io.github.ythibos.edi.domain.delivery.StepEvidence;
import io.github.ythibos.edi.domain.delivery.StepStanding;
import io.github.ythibos.edi.domain.delivery.StepStanding.FailedItsCheck;
import io.github.ythibos.edi.domain.delivery.StepStanding.NotChecked;
import io.github.ythibos.edi.domain.delivery.StepStanding.PutBack;
import io.github.ythibos.edi.domain.delivery.StepStanding.PutOff;
import io.github.ythibos.edi.domain.delivery.StepStanding.Replaced;
import io.github.ythibos.edi.domain.delivery.StepStanding.TheCaptainsToDo;
import io.github.ythibos.edi.domain.delivery.StepStanding.TickedByTheCaptain;
import io.github.ythibos.edi.domain.delivery.StepStanding.TickedOnACheck;
import io.github.ythibos.edi.domain.delivery.StepStanding.TickedOnAFact;
import io.github.ythibos.edi.domain.delivery.StepStanding.Waiting;
import io.github.ythibos.edi.domain.delivery.StepStanding.WordGiven;
import io.github.ythibos.edi.domain.delivery.StepsOfALanding;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.plan.Plan;
import io.github.ythibos.edi.domain.plan.PlanHeading;
import io.github.ythibos.edi.domain.plan.PlanStandings;
import io.github.ythibos.edi.domain.plan.SliceStanding;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.speech.SpeechState;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import io.github.ythibos.edi.domain.status.StatusReport;
import io.github.ythibos.edi.domain.status.StatusState;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.ticket.StepsOfATicket;
import io.github.ythibos.edi.domain.ticket.Ticket;
import io.github.ythibos.edi.domain.task.Wait;
import io.github.ythibos.edi.domain.validation.RunOfRecord;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.web.console.ConsoleSitrep.AfterLanding;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Ask;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Board;
import io.github.ythibos.edi.web.console.ConsoleSitrep.BoardDecision;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Card;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Charted;
import io.github.ythibos.edi.web.console.ConsoleSitrep.CheckedStep;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Landed;
import io.github.ythibos.edi.web.console.ConsoleSitrep.MergedDelivery;
import io.github.ythibos.edi.web.console.ConsoleSitrep.LimitStop;
import io.github.ythibos.edi.web.console.ConsoleSitrep.NextSlice;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Ongoing;
import io.github.ythibos.edi.web.console.ConsoleSitrep.OngoingPlan;
import io.github.ythibos.edi.web.console.ConsoleSitrep.OutsideWait;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Piece;
import io.github.ythibos.edi.web.console.ConsoleSitrep.PlanSlice;
import io.github.ythibos.edi.web.console.ConsoleSitrep.StageCount;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Option;
import io.github.ythibos.edi.web.console.ConsoleSitrep.PresenceShown;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Proof;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Recommendation;
import io.github.ythibos.edi.web.console.ConsoleSitrep.ResearchDone;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Review;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Slice;
import io.github.ythibos.edi.web.console.ConsoleSitrep.SpeechShown;
import io.github.ythibos.edi.web.console.ConsoleSitrep.StandingStill;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Step;
import io.github.ythibos.edi.web.console.ConsoleSitrep.UpdateLine;
import io.github.ythibos.edi.web.console.ConsoleSitrep.StepCheckShown;
import io.github.ythibos.edi.web.console.ConsoleSitrep.WaitsOnShown;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Question;
import io.github.ythibos.edi.web.presence.PresenceWords;
import io.github.ythibos.edi.web.speech.SpeechWords;
import io.github.ythibos.edi.web.text.BoardWords;
import io.github.ythibos.edi.web.text.WaitingWords;
import io.github.ythibos.edi.web.text.Words;
import io.github.ythibos.edi.web.update.UpdateWords;

@Component
public class SitrepConsolePresenter {

    static final int LANDED_SHOWN = 10;
    static final int CHARTED_SHOWN = 20;
    private static final String WITHOUT_A_WORKER = "waiting";
    private static final String WITH_ME = "with me";
    private static final String ON_THE_USAGE_LIMIT = "usage limit";
    private static final String ON_AN_ERROR = "error";
    private static final String CHANGING = "changing";
    private static final String VALIDATING = "validating";
    private static final String STOPPED_ON_AN_ERROR = "stopped on an error";
    private static final String READY_TO_START = "ready to start";
    private static final String HELD = "held";

    private final PresenceWords presenceWords;
    private final StepTextPresenter stepTexts;

    public SitrepConsolePresenter(PresenceWords presenceWords, StepTextPresenter stepTexts) {
        this.presenceWords = presenceWords;
        this.stepTexts = stepTexts;
    }

    public ConsoleSitrep present(FleetSnapshot fleet, Instant generated, ZoneId zone, String machine, CaptainAddress address, Presence presence,
            SpeechState speech, Function<Collection<Task>, Map<TaskId, TaskLinks>> linksOf, Function<Collection<TaskId>, Map<TaskId, DeliveryNote>> notesOf) {
        List<ChartedTask> chartedTasks = chartedTasksOf(fleet);
        List<Charted> charted = chartedTasks.stream().map(ChartedTask::row).toList();
        Map<TaskId, DeliveryNote> notes = notesOf.apply(reviewedTasks(fleet));
        Map<TaskId, TaskLinks> links = linksOf.apply(tasksShown(fleet, chartedTasks));
        return new ConsoleSitrep(
                ConsoleSitrep.EDI_SITREP_V1,
                generated,
                zone.getId(),
                machine,
                address.word(),
                presenceShown(presence, generated),
                speechShown(speech),
                limitStopOf(fleet.ongoing()),
                fleet.waiting().decisions().stream().map(SitrepConsolePresenter::card).toList(),
                fleet.waiting().boards().stream().map(SitrepConsolePresenter::board).toList(),
                fleet.waiting().reviews().stream().map(ready -> review(ready, notes, fleet)).toList(),
                fleet.waiting().mergedDeliveries().stream().map(waiting -> mergedDelivery(waiting, links)).toList(),
                fleet.waiting().tickets().stream().map(waiting -> ticket(waiting, links)).toList(),
                fleet.waiting().quietTickets().stream().map(waiting -> ticket(waiting, links)).toList(),
                fleet.waiting().asksOnTheList().stream().map(waiting -> ask(waiting, links)).toList(),
                fleet.waiting().asksPutOff().stream().map(waiting -> ask(waiting, links)).toList(),
                fleet.stepsCheckedForTheCaptain(),
                updateOf(fleet),
                fleet.waiting().workerQuestions().stream().map(SitrepConsolePresenter::workerQuestion).toList(),
                fleet.atWork().stream().map(ongoing -> ongoing(ongoing, fleet)).toList(),
                fleet.plansAtWork().stream().map(standings -> ongoingPlan(standings, fleet)).toList(),
                fleet.waitingOnOthers().stream().map(parked -> outsideWait(parked, fleet)).toList(),
                standingStill(fleet),
                fleet.plansStandingStill().stream().map(standings -> ongoingPlan(standings, fleet)).toList(),
                fleet.researchDone().stream().map(scout -> researchDone(scout, fleet)).toList(),
                fleet.landed().stream().limit(LANDED_SHOWN).map(SitrepConsolePresenter::landed).toList(),
                fleet.landed().size(),
                charted.stream().limit(CHARTED_SHOWN).toList(),
                charted.size(),
                linksShown(links));
    }

    public List<CheckedStep> checkedForYou(List<StepCheckedForTheCaptain> checked, Function<Collection<Task>, Map<TaskId, TaskLinks>> linksOf) {
        Map<TaskId, TaskLinks> links = linksOf.apply(checked.stream().map(StepCheckedForTheCaptain::writer).distinct().toList());
        return checked.stream().map(ticked -> checkedStep(ticked, links)).toList();
    }

    private static UpdateLine updateOf(FleetSnapshot fleet) {
        return fleet.update().isWorthIt() ? new UpdateLine(UpdateWords.headline(fleet.update()), fleet.update().titles()) : null;
    }

    private static List<TaskId> reviewedTasks(FleetSnapshot fleet) {
        return fleet.waiting().reviews().stream().map(ready -> ready.task().id()).toList();
    }

    private static LimitStop limitStopOf(List<OngoingTask> ongoing) {
        List<OngoingTask> stopped = ongoing.stream().filter(standing -> standsOnTheLimit(standing.worker())).toList();
        if (stopped.isEmpty()) {
            return null;
        }
        Instant firstReset = stopped.stream().map(SitrepConsolePresenter::limitResetOf).filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
        return new LimitStop(firstReset, stopped.stream().map(standing -> standing.task().id().value()).toList());
    }

    private static boolean standsOnTheLimit(Worker worker) {
        return worker != null && !worker.isRetired() && worker.limitPark() != null;
    }

    private static Instant limitResetOf(OngoingTask ongoing) {
        return standsOnTheLimit(ongoing.worker()) ? ongoing.worker().limitPark().limit().resetsAt() : null;
    }

    private static List<Task> tasksShown(FleetSnapshot fleet, List<ChartedTask> charted) {
        return Stream.of(
                        fleet.waiting().decisions().stream().map(OpenDecision::task),
                        fleet.waiting().boards().stream().map(WaitingBoard::task),
                        fleet.waiting().reviews().stream().map(ReadyForReview::task),
                        fleet.waiting().mergedDeliveries().stream().map(MergedDeliveryWaiting::task),
                        Stream.concat(fleet.waiting().tickets().stream(), fleet.waiting().quietTickets().stream())
                                .flatMap(waiting -> waiting.steps().ticket().slices().stream()),
                        fleet.waiting().asks().stream().map(AskWaiting::task),
                        fleet.ongoingOutsideThePlans().stream().map(OngoingTask::task),
                        fleet.waitingOnOthers().stream().map(ParkedTask::task),
                        fleet.finishing().stream().map(FinishingTask::task),
                        fleet.landed().stream().limit(LANDED_SHOWN).map(LandedTask::task),
                        charted.stream().limit(CHARTED_SHOWN).map(ChartedTask::task))
                .flatMap(Function.identity())
                .toList();
    }

    private static Map<String, TaskLinks> linksShown(Map<TaskId, TaskLinks> links) {
        Map<String, TaskLinks> shown = new LinkedHashMap<>();
        links.forEach((task, taskLinks) -> shown.put(task.value(), taskLinks));
        return shown;
    }

    private PresenceShown presenceShown(Presence presence, Instant generated) {
        return new PresenceShown(presence.mode().word(), presence.demoHoldsAt(generated), presenceWords.of(presence));
    }

    private static SpeechShown speechShown(SpeechState speech) {
        return new SpeechShown(SpeechWords.stateOf(speech), speech.since(), SpeechWords.wordsOf(speech));
    }

    private static List<ChartedTask> chartedTasksOf(FleetSnapshot fleet) {
        Stream<ChartedTask> queued = fleet.queuedOutsideThePlans().stream().map(task -> new ChartedTask(task, queued(task, fleet)));
        Stream<ChartedTask> parked = fleet.heldOnOurSide().stream().map(parkedTask -> new ChartedTask(parkedTask.task(), parked(parkedTask, fleet)));
        return Stream.concat(queued, parked).sorted(Comparator.comparing(ChartedTask::filed)).toList();
    }

    private static Card card(OpenDecision open) {
        DecisionCard card = open.decision().card();
        return new Card(open.decision().number().toString(), open.task().id().value(), projectsOf(open.task()), card.title(), card.context(),
                card.options().stream().map(option -> new Option(option.key().toString(), option.text())).toList(),
                new Recommendation(card.recommendation().key().toString(), card.recommendation().why()), card.urgent(), open.decision().raisedAt(),
                open.stopsItsWorker() ? workOf(open.task()) : null);
    }

    private static String workOf(Task task) {
        String key = keyOf(task.intake());
        return key == null ? task.intake().title() : key + " " + task.intake().titleAfterItsKey();
    }

    private static Board board(WaitingBoard waiting) {
        Task task = waiting.task();
        return new Board(waiting.board().id().toString(), task.id().value(), task.intake().title(), projectsOf(task),
                waiting.board().openQuestions(), waiting.board().link(),
                waiting.decisions().stream().map(SitrepConsolePresenter::boardDecision).toList());
    }

    private static BoardDecision boardDecision(OpenDecision open) {
        return new BoardDecision(open.decision().number().toString(), open.decision().card().title());
    }

    private static Review review(ReadyForReview ready, Map<TaskId, DeliveryNote> notes, FleetSnapshot fleet) {
        Task task = ready.task();
        return new Review(task.id().value(), task.intake().title(), projectsOf(task), ready.delivery().address().url(), ready.delivery().stackedOn(),
                afterLanding(task, notes), errorStopOf(task, fleet));
    }

    private static Instant errorStopOf(Task task, FleetSnapshot fleet) {
        return fleet.errorStopOf(task.id()).orElse(null);
    }

    private MergedDelivery mergedDelivery(MergedDeliveryWaiting waiting, Map<TaskId, TaskLinks> links) {
        Task task = waiting.task();
        StepsOfALanding steps = waiting.steps();
        return new MergedDelivery(steps.call().toString(), task.id().value(), task.intake().title(), projectsOf(task),
                steps.stepsOfTheCaptain().stream().map(step -> step(step, steps, links)).toList(), steps.goodToKnow(),
                provenIn(steps, links));
    }

    private Step step(StepAfterLanding step, StepsOfALanding landing, Map<TaskId, TaskLinks> links) {
        return step(step, step.written().checklist(), landing.standingOf(step), landing.unreadableFactOf(step), landing.waitsUnjudgedSince(step), links);
    }

    private Step step(StepAfterLanding step, List<String> checklist, StepStanding standing, Optional<String> unreadableFact, Optional<Instant> waitsSince,
            Map<TaskId, TaskLinks> links) {
        WrittenStep written = step.written();
        return new Step(step.call().toString(), step.task().value(), step.number(), written.kind().word(), written.reason(), written.text(),
                piecesOf(step, written.textWithItsFact(), links), checklist, !standing.isOpen(), checkShown(standing),
                unreadableFact.orElse(null), waitsSince.orElse(null));
    }

    private List<Piece> piecesOf(StepAfterLanding step, String text, Map<TaskId, TaskLinks> links) {
        return stepTexts.piecesOf(step.writtenBy(), text, links.get(step.writtenBy()));
    }

    private Ask ask(AskWaiting waiting, Map<TaskId, TaskLinks> links) {
        StepAfterLanding step = waiting.ask().step();
        AskedAct act = waiting.ask().act();
        return new Ask(waiting.task().intake().title(), projectsOf(waiting.task()), askedStep(waiting.ask(), links),
                act.where().map(where -> piecesOf(step, where, links)).orElse(List.of()), act.undo().map(undo -> piecesOf(step, undo, links)).orElse(List.of()),
                waiting.ask().answer().map(AnswerToAnAsk::word).orElse(null), waiting.goodToKnow());
    }

    private Step askedStep(OpenAsk ask, Map<TaskId, TaskLinks> links) {
        return step(ask.step(), ask.act().checklist(), ask.standing(), ask.unreadableFact(), ask.waitsUnjudgedSince(), links);
    }

    private List<Proof> provenIn(StepsOfALanding steps, Map<TaskId, TaskLinks> links) {
        return steps.proven().stream().map(proof -> new Proof(stepTexts.piecesOf(steps.task(), proof, links.get(steps.task())))).toList();
    }

    private static StepCheckShown checkShown(StepStanding standing) {
        return switch (standing) {
            case TickedOnACheck(StepCheck check) -> evidence(StepCheckShown.PASSED, check);
            case TickedOnAFact(MetFact met) -> evidence(StepCheckShown.MET, met);
            case FailedItsCheck(StepCheck check) -> evidence(StepCheckShown.FAILED, check);
            case PutBack(StepEvidence evidence) -> evidence(StepCheckShown.PUT_BACK, evidence);
            case NotChecked(String because, Instant at) -> new StepCheckShown(StepCheckShown.NOT_CHECKED, null, null, because, at);
            case TheCaptainsToDo(_, StepStanding before) -> checkShown(before);
            case PutOff(_, StepStanding before) -> checkShown(before);
            case Waiting _, WordGiven _, TickedByTheCaptain _, Replaced _ -> null;
        };
    }

    private static StepCheckShown evidence(String outcome, StepEvidence evidence) {
        return switch (evidence) {
            case StepCheck check -> new StepCheckShown(outcome, check.command(), check.answer(), null, check.at());
            case MetFact met -> new StepCheckShown(outcome, null, null, met.shownBy(), met.at());
        };
    }

    private ConsoleSitrep.Ticket ticket(TicketWaiting waiting, Map<TaskId, TaskLinks> links) {
        StepsOfATicket steps = waiting.steps();
        Ticket ticket = steps.ticket();
        return new ConsoleSitrep.Ticket(steps.call().toString(), ticket.key().toString(),
                ticket.slices().stream().flatMap(slice -> projectsOf(slice).stream()).distinct().toList(),
                ticket.slices().stream().map(slice -> slice(slice, steps, links)).toList(),
                steps.inOrderOfKind().stream().map(step -> step(step, steps.landingOf(step), links)).toList());
    }

    private Slice slice(Task slice, StepsOfATicket steps, Map<TaskId, TaskLinks> links) {
        List<StepsOfALanding> landings = steps.landings().stream().filter(landing -> landing.task().equals(slice.id())).toList();
        return new Slice(slice.id().value(), Ticket.nameOf(slice), slice.stage().isStillToBeMerged(),
                landings.stream().flatMap(landing -> landing.goodToKnow().stream()).toList(),
                landings.stream().flatMap(landing -> provenIn(landing, links).stream()).toList());
    }

    private static AfterLanding afterLanding(Task task, Map<TaskId, DeliveryNote> notes) {
        DeliveryNote note = notes.getOrDefault(task.id(), DeliveryNote.BLANK);
        return new AfterLanding(note.stepsForTheCaptain().stream().map(WrittenStep::wording).toList(), note.landingOrder());
    }

    private static Question workerQuestion(WorkerQuestion waiting) {
        Task task = waiting.task();
        return new Question(task.id().value(), task.intake().title(), projectsOf(task), waiting.question(), waiting.worker().lastStatus().at());
    }

    private static Ongoing ongoing(OngoingTask ongoing, FleetSnapshot fleet) {
        Task task = ongoing.task();
        Optional<String> whyChanging = fleet.whyChanging(ongoing);
        return new Ongoing(task.id().value(), keyOf(task.intake()), task.intake().titleAfterItsKey(), task.intake().kind().word(), projectsOf(task),
                atWorkStateOf(ongoing, whyChanging), doingOf(ongoing), draftOf(ongoing.delivery()), whyChanging.orElse(null), limitResetOf(ongoing),
                errorStopOf(task, fleet), waitsOnShown(fleet.waitsOn(ongoing), fleet));
    }

    private static WaitsOnShown waitsOnShown(WaitsOn waitsOn, FleetSnapshot fleet) {
        return new WaitsOnShown(waitsOn.party().word(), waitsOn.name(), waitsOn.since(), fleet.isStale(waitsOn));
    }

    private static OngoingPlan ongoingPlan(PlanStandings standings, FleetSnapshot fleet) {
        PlanHeading heading = standings.plan().heading();
        return new OngoingPlan(heading.key().toString(), heading.title(), heading.project().value(), standings.slices().size(),
                standings.slicesByStage().entrySet().stream().map(stage -> new StageCount(stage.getKey(), stage.getValue())).toList(),
                standings.slices().stream().map(standing -> planSlice(standing, fleet)).toList(),
                standings.nextSlice().map(next -> nextSlice(next, standings.plan())).orElse(null), waitsOnShown(fleet.waitsOn(standings), fleet));
    }

    private static PlanSlice planSlice(SliceStanding standing, FleetSnapshot fleet) {
        Task task = standing.task();
        return new PlanSlice(standing.slice().number(), task.id().value(), task.intake().titleAfterItsKey(), standing.stageWord(),
                fleet.isOngoing(task.id()), fleet.whyChanging(task.id()).orElse(null), errorStopOf(task, fleet));
    }

    private static NextSlice nextSlice(SliceStanding next, Plan plan) {
        return new NextSlice(next.slice().number(), next.task().intake().titleAfterItsKey(), waitOf(next, plan));
    }

    private static String waitOf(SliceStanding next, Plan plan) {
        return next.isEligible() ? READY_TO_START : whatHoldsItBack(next, plan);
    }

    private static String whatHoldsItBack(SliceStanding next, Plan plan) {
        List<String> reasons = new ArrayList<>();
        if (next.task().isHeld()) {
            reasons.add(HELD);
        }
        if (next.stillWaitsInThePlan(plan)) {
            reasons.add(next.slice().awaits().words());
        }
        List<Wait> outsideThePlan = next.unmetWaitsOutside(plan);
        if (!outsideThePlan.isEmpty()) {
            reasons.add(Words.waits(outsideThePlan));
        }
        return String.join("; ", reasons);
    }

    private static OutsideWait outsideWait(ParkedTask parked, FleetSnapshot fleet) {
        Task task = parked.task();
        return new OutsideWait(task.id().value(), keyOf(task.intake()), task.intake().titleAfterItsKey(), task.intake().kind().word(), projectsOf(task),
                fleet.sliceOf(task.id()).orElse(null), parked.outsideWait().orElseThrow().why(), waitsOnShown(fleet.waitsOn(parked), fleet));
    }

    private static List<StandingStill> standingStill(FleetSnapshot fleet) {
        return Stream.concat(fleet.ongoingStandingStill().stream().map(ongoing -> standingStill(ongoing, fleet)),
                fleet.finishingStandingStill().stream().map(finishing -> standingStill(finishing, fleet))).toList();
    }

    private static StandingStill standingStill(OngoingTask ongoing, FleetSnapshot fleet) {
        Task task = ongoing.task();
        Optional<String> whyChanging = fleet.whyChanging(ongoing);
        return new StandingStill(task.id().value(), keyOf(task.intake()), task.intake().titleAfterItsKey(), task.intake().kind().word(), projectsOf(task),
                stateOf(ongoing.worker(), whyChanging), doingOf(ongoing), whyChanging.orElse(null), null, null, draftOf(ongoing.delivery()),
                limitResetOf(ongoing), errorStopOf(task, fleet), waitsOnShown(fleet.waitsOn(ongoing), fleet));
    }

    private static StandingStill standingStill(FinishingTask finishing, FleetSnapshot fleet) {
        Task task = finishing.task();
        return new StandingStill(task.id().value(), keyOf(task.intake()), task.intake().titleAfterItsKey(), task.intake().kind().word(), projectsOf(task),
                finishing.standing().word(), null, null, WaitingWords.offTheBase(finishing).orElse(null), finishing.whatHasNotLanded().orElse(null),
                draftOf(finishing.delivery()), null, errorStopOf(task, fleet), waitsOnShown(fleet.waitsOn(finishing), fleet));
    }

    private static ResearchDone researchDone(FinishingTask scout, FleetSnapshot fleet) {
        Task task = scout.task();
        return new ResearchDone(task.id().value(), keyOf(task.intake()), task.intake().titleAfterItsKey(), projectsOf(task), BoardWords.RESEARCH_NEXT_STEP,
                waitsOnShown(fleet.waitsOn(scout), fleet));
    }

    private static Landed landed(LandedTask landed) {
        Task task = landed.task();
        return new Landed(task.id().value(), task.intake().title(), task.intake().kind().word(), projectsOf(task), task.closed(),
                draftOf(landed.delivery()), BoardWords.outcomeOf(task));
    }

    private static Charted queued(Task task, FleetSnapshot fleet) {
        return new Charted(task.id().value(), task.intake().title(), task.intake().kind().word(), projectsOf(task), null,
                waitsOnShown(fleet.waitsOnAsQueued(task), fleet));
    }

    private static Charted parked(ParkedTask parked, FleetSnapshot fleet) {
        Task task = parked.task();
        String title = parked.decision() == null ? task.intake().title() : parked.decision().number() + " " + parked.decision().card().title();
        return new Charted(task.id().value(), title, task.intake().kind().word(), projectsOf(task), parked.whyParked(),
                waitsOnShown(fleet.waitsOn(parked), fleet));
    }

    private static List<String> projectsOf(Task task) {
        return task.intake().projects().stream().map(ProjectName::value).toList();
    }

    private static String keyOf(Intake intake) {
        return intake.workKey() == null ? null : intake.workKey().toString();
    }


    private static String atWorkStateOf(OngoingTask ongoing, Optional<String> whyChanging) {
        if (whyChanging.isEmpty() && !hasAWorkerAtWork(ongoing)) {
            return VALIDATING;
        }
        return stateOf(ongoing.worker(), whyChanging);
    }

    private static boolean hasAWorkerAtWork(OngoingTask ongoing) {
        return ongoing.worker() != null && ongoing.worker().isAtWork();
    }

    private static String stateOf(Worker worker, Optional<String> whyChanging) {
        return whyChanging.isPresent() ? CHANGING : stateOf(worker);
    }

    private static String stateOf(Worker worker) {
        if (worker == null) {
            return WITHOUT_A_WORKER;
        }
        if (standsOnTheLimit(worker)) {
            return ON_THE_USAGE_LIMIT;
        }
        if (worker.isStoppedOnAnError()) {
            return ON_AN_ERROR;
        }
        if (worker.lastStatus() == null) {
            return worker.activity().word();
        }
        if (worker.waitsOnThePrimary()) {
            return WITH_ME;
        }
        StatusState reported = worker.lastStatus().report().state();
        return reported == StatusState.RESOLVED ? StatusState.WORKING.word() : reported.word();
    }

    private static String doingOf(OngoingTask ongoing) {
        return WaitingWords.doing(activityOf(ongoing), ongoing);
    }

    private static String activityOf(OngoingTask ongoing) {
        Worker worker = ongoing.worker();
        if (isStoppedOnAnError(worker)) {
            return STOPPED_ON_AN_ERROR;
        }
        return Optional.ofNullable(ongoing.runOfRecord()).flatMap(RunOfRecord::activityInTheSitrep).orElseGet(() -> activityOf(worker));
    }

    private static boolean isStoppedOnAnError(Worker worker) {
        return worker != null && worker.isStoppedOnAnError();
    }

    private static String activityOf(Worker worker) {
        if (worker == null) {
            return "no worker yet";
        }
        if (standsOnTheLimit(worker)) {
            return "stopped on the " + worker.limitPark().limit().name();
        }
        return worker.lastStatus() == null ? worker.activity().word() : reportedDoing(worker.lastStatus().report());
    }

    private static String reportedDoing(StatusReport report) {
        if (report.isForThePrimary()) {
            return whatEdiIsSettling(report);
        }
        return report.state() == StatusState.RESOLVED ? "back at work; I settled its question" : report.text();
    }

    private static String whatEdiIsSettling(StatusReport report) {
        return report.state() == StatusState.BLOCKED ? "I am helping it past a block" : "I am settling a question";
    }

    private static String draftOf(Delivery delivery) {
        return delivery == null ? null : delivery.address().url();
    }

    private CheckedStep checkedStep(StepCheckedForTheCaptain ticked, Map<TaskId, TaskLinks> links) {
        Task task = ticked.task();
        return new CheckedStep(task.intake().title(), projectsOf(task), tickedStep(ticked.checked().step(), ticked.checked().evidence(), links));
    }

    private Step tickedStep(StepAfterLanding step, StepEvidence evidence, Map<TaskId, TaskLinks> links) {
        Optional<String> noUnreadableFact = Optional.empty();
        Optional<Instant> noWaiting = Optional.empty();
        return step(step, step.written().checklist(), StepStanding.tickedOn(evidence), noUnreadableFact, noWaiting, links);
    }

    private record ChartedTask(Task task, Charted row) {

        Instant filed() {
            return task.created();
        }
    }
}
