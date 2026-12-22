package io.github.ythibos.edi.web.report;

import static java.util.function.Predicate.not;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.fleet.DealtWith;
import io.github.ythibos.edi.application.fleet.FinishingTask;
import io.github.ythibos.edi.application.fleet.FleetSnapshot;
import io.github.ythibos.edi.application.fleet.OngoingTask;
import io.github.ythibos.edi.application.fleet.ParkedTask;
import io.github.ythibos.edi.application.fleet.WaitsOn;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.plan.PlanStandings;
import io.github.ythibos.edi.domain.plan.SliceStanding;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.HeavyRuns;
import io.github.ythibos.edi.web.presence.PresenceWords;
import io.github.ythibos.edi.web.text.BoardWords;
import io.github.ythibos.edi.web.text.TextPresenter;
import io.github.ythibos.edi.web.text.WaitingWords;

@Component
public class CaptainReportPresenter implements TextPresenter<CaptainReport> {

    private static final int QUEUED_SHOWN = 5;
    private static final Comparator<Task> NEWEST_FILED_FIRST = Comparator.comparing(CaptainReportPresenter::filedOn).reversed();

    private final PresenceWords presenceWords;

    public CaptainReportPresenter(PresenceWords presenceWords) {
        this.presenceWords = presenceWords;
    }

    @Override
    public Class<CaptainReport> presents() {
        return CaptainReport.class;
    }

    @Override
    public String text(CaptainReport report) {
        FleetSnapshot fleet = report.fleet();
        int width = report.width().columns();
        List<String> lines = new ArrayList<>(presenceOf(report, width));
        lines.addAll(DecisionZone.lines(WaitingEntries.of(fleet.waiting()), width));
        lines.addAll(dealtWithSection(fleet.dealtWith(), width));
        lines.addAll(countedSection(heading(BoardWords.AT_WORK), atWorkItems(fleet), "Nothing running", width));
        lines.addAll(waitingOnOthersSection(fleet, width));
        lines.addAll(standingStillSection(fleet, width));
        lines.addAll(researchDoneSection(fleet, width));
        lines.addAll(chartedNextSection(fleet, width));
        return lines.stream().map(ReportLines::withoutTrailingSpaces).collect(Collectors.joining("\n", "", "\n"));
    }

    private List<String> presenceOf(CaptainReport report, int width) {
        List<String> lines = new ArrayList<>();
        if (report.showsThePresence()) {
            lines.addAll(ReportLines.standing("Presence: " + presenceWords.of(report.presence()), width));
        }
        if (report.showsTheUnreadableCalendar()) {
            lines.addAll(ReportLines.standing("Calendar: " + presenceWords.ofTheUnreadableCalendar(report.unreadableCalendar()), width));
        }
        if (report.showsTheHeavyRunsAtOnce()) {
            lines.addAll(ReportLines.standing("Builds: " + heavyRunsOf(report.heavyRunsAtOnce()), width));
        }
        if (!lines.isEmpty()) {
            lines.add("");
        }
        return lines;
    }

    private static String heavyRunsOf(HeavyRuns atOnce) {
        List<String> runs = atOnce.runs().stream().map(run -> run.worker().task() + "'s " + run.run().words()).toList();
        return String.join(", ", runs.subList(0, runs.size() - 1)) + " and " + runs.getLast()
                + " run at once; I cap none of them, so each is slower until they finish.";
    }

    private static LocalDate filedOn(Task task) {
        return LocalDate.ofInstant(task.created(), ZoneOffset.UTC);
    }

    private static List<String> countedSection(String title, List<ReportItem> items, String placeholder, int width) {
        return afterABlankLine(ReportLines.countedSection(title, items, placeholder, width));
    }

    private static List<String> dealtWithSection(DealtWith dealtWith, int width) {
        if (dealtWith.isEmpty()) {
            return List.of();
        }
        List<ReportItem> items = Stream.of(
                        dealtWith.decisions().stream().map(CaptainReportPresenter::answeredItem),
                        dealtWith.boards().stream().map(CaptainReportPresenter::settledBoardItem),
                        dealtWith.reviews().stream().map(CaptainReportPresenter::settledRequestItem))
                .flatMap(Function.identity())
                .toList();
        return countedSection("DEALT WITH, WAITING FOR YOUR TICK", items, "", width);
    }

    private static ReportItem answeredItem(DealtWith.Answered answered) {
        Decision decision = answered.decision();
        return new ReportItem(ProjectSet.of(answered.task()), new CallKey.OfADecision(decision.number()) + " " + decision.card().title() + " - answered");
    }

    private static ReportItem settledBoardItem(DealtWith.SettledBoard settled) {
        return new ReportItem(ProjectSet.of(settled.task()), new CallKey.OfABoard(settled.board().id()) + " Board for "
                + settled.task().intake().title() + " - " + WaitingWords.settledBoard(settled.board()));
    }

    private static ReportItem settledRequestItem(DealtWith.SettledRequest settled) {
        return new ReportItem(ProjectSet.of(settled.task()), new CallKey.OfAReview(settled.task().id()) + " " + settled.task().intake().title()
                + " - " + settled.delivery().state().word() + " " + settled.delivery().address().url());
    }

    private static String heading(String group) {
        return group.toUpperCase(Locale.ROOT);
    }

    private static List<ReportItem> atWorkItems(FleetSnapshot fleet) {
        return Stream.concat(fleet.plansAtWork().stream().map(standings -> planItem(standings, fleet)), atWorkTaskItems(fleet)).toList();
    }

    private static ReportItem planItem(PlanStandings standings, FleetSnapshot fleet) {
        return new ReportItem(new ProjectSet(List.of(standings.plan().heading().project().value())),
                WaitingWords.plan(standings, runningSlices(standings, fleet)) + errorStopsOf(standings, fleet) + changingSlices(standings, fleet));
    }

    private static List<Integer> runningSlices(PlanStandings standings, FleetSnapshot fleet) {
        List<Integer> errorStopped = errorStoppedSlices(standings, fleet);
        return standings.slices().stream()
                .filter(SliceStanding::isWorking)
                .filter(standing -> fleet.isAtWork(standing.task().id()))
                .map(standing -> standing.slice().number())
                .filter(not(errorStopped::contains))
                .toList();
    }

    private static List<Integer> errorStoppedSlices(PlanStandings standings, FleetSnapshot fleet) {
        return standings.slices().stream()
                .filter(standing -> fleet.isStoppedOnAnError(standing.task().id()))
                .map(standing -> standing.slice().number())
                .toList();
    }

    private static String errorStopsOf(PlanStandings standings, FleetSnapshot fleet) {
        return errorStoppedSlices(standings, fleet).stream().map(slice -> " - " + WaitingWords.sliceStoppedOnAnError(slice)).collect(Collectors.joining());
    }

    private static String changingSlices(PlanStandings standings, FleetSnapshot fleet) {
        return standings.slices().stream()
                .flatMap(standing -> changingSlice(standing, fleet).stream())
                .map(words -> " - " + words)
                .collect(Collectors.joining());
    }

    private static Optional<String> changingSlice(SliceStanding standing, FleetSnapshot fleet) {
        TaskId task = standing.task().id();
        return fleet.whyChanging(task).map(why -> "slice " + standing.slice().number() + " " + WaitingWords.changing(why, fleet.comingBackOf(task)));
    }

    private static Stream<ReportItem> atWorkTaskItems(FleetSnapshot fleet) {
        return fleet.atWork().stream().map(ongoing -> new ReportItem(ProjectSet.of(ongoing.task()), ongoingWords(ongoing, fleet)));
    }

    private static String ongoingWords(OngoingTask ongoing, FleetSnapshot fleet) {
        return WaitingWords.ongoing(ongoing.task().intake().title(), ongoing) + comingBack(fleet, ongoing);
    }

    private static String comingBack(FleetSnapshot fleet, OngoingTask ongoing) {
        return fleet.whyChanging(ongoing).map(why -> " - " + WaitingWords.changing(why, fleet.comingBackOf(ongoing.task().id()))).orElse("");
    }

    private static List<String> waitingOnOthersSection(FleetSnapshot fleet, int width) {
        return sectionUnlessEmpty(BoardWords.WAITING_ON_OTHERS, fleet.waitingOnOthers().stream().map(parked -> outsideWaitItem(parked, fleet)).toList(), width);
    }

    private static ReportItem outsideWaitItem(ParkedTask parked, FleetSnapshot fleet) {
        String title = fleet.sliceOf(parked.task().id()).map(slice -> slice + " " + parked.task().intake().title()).orElse(parked.task().intake().title());
        return new ReportItem(ProjectSet.of(parked.task()),
                title + " - " + waitsOn(fleet.waitsOn(parked), fleet) + ": " + parked.outsideWait().orElseThrow().why());
    }

    private static String waitsOn(WaitsOn waitsOn, FleetSnapshot fleet) {
        return BoardWords.waitsOn(waitsOn, fleet.takenAt());
    }

    private static List<String> standingStillSection(FleetSnapshot fleet, int width) {
        List<ReportItem> items = Stream.of(
                        fleet.plansStandingStill().stream().map(standings -> standingStill(planItem(standings, fleet), fleet.waitsOn(standings), fleet)),
                        fleet.ongoingStandingStill().stream().filter(ongoing -> !fleet.isStoppedOnAnError(ongoing.task().id()))
                                .map(ongoing -> standingStillItem(ongoing, fleet)),
                        fleet.finishingStandingStill().stream().map(finishing -> standingStillItem(finishing, fleet)))
                .flatMap(Function.identity())
                .toList();
        return sectionUnlessEmpty(BoardWords.STANDING_STILL, items, width);
    }

    private static ReportItem standingStillItem(OngoingTask ongoing, FleetSnapshot fleet) {
        return standingStill(new ReportItem(ProjectSet.of(ongoing.task()), ongoingWords(ongoing, fleet)), fleet.waitsOn(ongoing), fleet);
    }

    private static ReportItem standingStillItem(FinishingTask finishing, FleetSnapshot fleet) {
        ReportItem item = new ReportItem(ProjectSet.of(finishing.task()), WaitingWords.finishing(finishing.task().intake().title(), finishing));
        return standingStill(item, fleet.waitsOn(finishing), fleet);
    }

    private static ReportItem standingStill(ReportItem item, WaitsOn waitsOn, FleetSnapshot fleet) {
        return new ReportItem(item.projects(), item.text() + " - " + waitsOn(waitsOn, fleet));
    }

    private static List<String> researchDoneSection(FleetSnapshot fleet, int width) {
        return sectionUnlessEmpty(BoardWords.RESEARCH_DONE, fleet.researchDone().stream().map(CaptainReportPresenter::researchDoneItem).toList(), width);
    }

    private static ReportItem researchDoneItem(FinishingTask scout) {
        return new ReportItem(ProjectSet.of(scout.task()), scout.task().intake().title() + " - " + BoardWords.RESEARCH_NEXT_STEP);
    }

    private static List<String> sectionUnlessEmpty(String group, List<ReportItem> items, int width) {
        return items.isEmpty() ? List.of() : countedSection(heading(group), items, "", width);
    }

    private static List<String> chartedNextSection(FleetSnapshot fleet, int width) {
        List<ReportItem> held = fleet.heldOnOurSide().stream().map(CaptainReportPresenter::heldItem).toList();
        List<Task> queued = fleet.queuedOutsideThePlans().stream().sorted(NEWEST_FILED_FIRST).toList();
        if (held.isEmpty() && queued.isEmpty()) {
            return List.of();
        }
        List<ReportItem> queuedShown = fleet.isQuiet() ? queued.stream().limit(QUEUED_SHOWN).map(CaptainReportPresenter::queuedItem).toList() : List.of();
        List<String> body = new ArrayList<>(chartedLines(Stream.concat(held.stream(), queuedShown.stream()).toList(), width));
        body.addAll(queuedLeftOut(queued.size() - queuedShown.size(), queuedShown.isEmpty()));
        return section(ReportLines.counted(heading(BoardWords.CHARTED_NEXT), held.size() + queued.size()), body);
    }

    private static List<String> chartedLines(List<ReportItem> shown, int width) {
        return shown.isEmpty() ? List.of() : ProjectColumn.lines(shown, "", width);
    }

    private static List<String> queuedLeftOut(int leftOut, boolean noneShown) {
        if (leftOut == 0) {
            return List.of();
        }
        return List.of(ProjectColumn.unlabelled("(+" + leftOut + (noneShown ? " queued)" : " more queued)")));
    }

    private static List<String> section(String heading, List<String> body) {
        return afterABlankLine(ReportLines.headed(heading, body));
    }

    private static List<String> afterABlankLine(List<String> section) {
        List<String> lines = new ArrayList<>(List.of(""));
        lines.addAll(section);
        return lines;
    }

    private static ReportItem heldItem(ParkedTask parked) {
        return new ReportItem(ProjectSet.of(parked.task()), parkedTitleOf(parked) + " - " + parked.whyParked());
    }

    private static ReportItem queuedItem(Task task) {
        return new ReportItem(ProjectSet.of(task), task.intake().title());
    }

    private static String parkedTitleOf(ParkedTask parked) {
        Decision decision = parked.decision();
        return decision == null ? parked.task().intake().title() : decision.number() + " " + decision.card().title();
    }
}
