package io.github.ythibos.edi.web.report;

import static java.util.function.Predicate.not;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.fleet.DealtWith;
import io.github.ythibos.edi.application.fleet.FinishingTask;
import io.github.ythibos.edi.application.fleet.FleetSnapshot;
import io.github.ythibos.edi.application.fleet.OngoingTask;
import io.github.ythibos.edi.application.fleet.ParkedTask;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.plan.PlanStandings;
import io.github.ythibos.edi.domain.plan.SliceStanding;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.HeavyRuns;
import io.github.ythibos.edi.web.presence.PresenceWords;
import io.github.ythibos.edi.web.text.TextPresenter;
import io.github.ythibos.edi.web.text.WaitingWords;

@Component
public class CaptainReportPresenter implements TextPresenter<CaptainReport> {

    private static final int BACKLOG_SHOWN = 5;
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
        lines.addAll(dealtWithSection(fleet.dealtWith(), fleet.waiting().tasksInBoxesOfSteps(), width));
        lines.addAll(countedSection("ONGOING", ongoingItems(fleet), "Nothing running", width));
        lines.addAll(finishingSection(fleet, width));
        lines.addAll(parkedSection(fleet, width));
        lines.addAll(backlogSection(fleet, width));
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

    private static List<String> dealtWithSection(DealtWith dealtWith, Set<TaskId> tasksInABox, int width) {
        List<ReportItem> items = Stream.of(
                        dealtWith.decisions().stream().map(CaptainReportPresenter::answeredItem),
                        dealtWith.boards().stream().map(CaptainReportPresenter::settledBoardItem),
                        dealtWith.reviews().stream().filter(settled -> !tasksInABox.contains(settled.task().id()))
                                .map(CaptainReportPresenter::settledRequestItem))
                .flatMap(Function.identity())
                .toList();
        return items.isEmpty() ? List.of() : countedSection("DEALT WITH, WAITING FOR YOUR TICK", items, "", width);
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

    private static List<ReportItem> ongoingItems(FleetSnapshot fleet) {
        return Stream.concat(fleet.plans().stream().map(standings -> planItem(standings, fleet)), ongoingTaskItems(fleet)).toList();
    }

    private static ReportItem planItem(PlanStandings standings, FleetSnapshot fleet) {
        return new ReportItem(new ProjectSet(List.of(standings.plan().heading().project().value())),
                WaitingWords.plan(standings, runningSlices(standings, fleet)) + errorStopsOf(standings, fleet) + changingSlices(standings, fleet));
    }

    private static List<Integer> runningSlices(PlanStandings standings, FleetSnapshot fleet) {
        List<Integer> errorStopped = errorStoppedSlices(standings, fleet);
        return standings.workingSlices().stream().filter(not(errorStopped::contains)).toList();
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

    private static Stream<ReportItem> ongoingTaskItems(FleetSnapshot fleet) {
        return fleet.runningOutsideThePlans().stream()
                .map(ongoing -> new ReportItem(ProjectSet.of(ongoing.task()),
                        WaitingWords.ongoing(ongoing.task().intake().title(), ongoing) + comingBack(fleet, ongoing)));
    }

    private static String comingBack(FleetSnapshot fleet, OngoingTask ongoing) {
        return fleet.whyChanging(ongoing).map(why -> " - " + WaitingWords.changing(why, fleet.comingBackOf(ongoing.task().id()))).orElse("");
    }

    private static List<String> finishingSection(FleetSnapshot fleet, int width) {
        if (fleet.finishing().isEmpty()) {
            return List.of();
        }
        return countedSection("FINISHING", fleet.finishing().stream().map(CaptainReportPresenter::finishingItem).toList(), "", width);
    }

    private static ReportItem finishingItem(FinishingTask finishing) {
        return new ReportItem(ProjectSet.of(finishing.task()), WaitingWords.finishing(finishing.task().intake().title(), finishing));
    }

    private static List<String> parkedSection(FleetSnapshot fleet, int width) {
        if (fleet.parked().isEmpty()) {
            return List.of();
        }
        return countedSection("PARKED", fleet.parked().stream().map(CaptainReportPresenter::parkedItem).toList(), "", width);
    }

    private static List<String> backlogSection(FleetSnapshot fleet, int width) {
        if (!fleet.isQuiet() || fleet.queued().isEmpty()) {
            return List.of();
        }
        List<Task> newestFirst = fleet.queued().stream().sorted(NEWEST_FILED_FIRST).toList();
        List<ReportItem> shown = newestFirst.stream().limit(BACKLOG_SHOWN).map(CaptainReportPresenter::queuedItem).toList();
        List<String> body = new ArrayList<>(ProjectColumn.lines(shown, "", width));
        if (newestFirst.size() > shown.size()) {
            body.add(ProjectColumn.unlabelled("(+" + (newestFirst.size() - shown.size()) + " more queued)"));
        }
        return section(ReportLines.counted("BACKLOG", newestFirst.size()), body);
    }

    private static List<String> section(String heading, List<String> body) {
        return afterABlankLine(ReportLines.headed(heading, body));
    }

    private static List<String> afterABlankLine(List<String> section) {
        List<String> lines = new ArrayList<>(List.of(""));
        lines.addAll(section);
        return lines;
    }

    private static ReportItem parkedItem(ParkedTask parked) {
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
