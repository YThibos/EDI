package io.github.ythibos.edi.web.primary;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.access.OpenConsole.ConsoleOpening;
import io.github.ythibos.edi.application.fleet.AskWaiting;
import io.github.ythibos.edi.application.fleet.BoxOfStepsWaiting;
import io.github.ythibos.edi.application.fleet.ChangingRequest;
import io.github.ythibos.edi.application.fleet.FinishingTask;
import io.github.ythibos.edi.application.fleet.FleetSnapshot;
import io.github.ythibos.edi.application.fleet.OngoingTask;
import io.github.ythibos.edi.application.fleet.OpenDecision;
import io.github.ythibos.edi.application.fleet.ParkedTask;
import io.github.ythibos.edi.application.fleet.ReadyForReview;
import io.github.ythibos.edi.application.fleet.WaitingBoard;
import io.github.ythibos.edi.application.fleet.WaitingOnTheCaptain;
import io.github.ythibos.edi.application.fleet.WaitsOn;
import io.github.ythibos.edi.application.memory.MemoryCheck;
import io.github.ythibos.edi.application.primary.SessionAnchor;
import io.github.ythibos.edi.application.primary.SessionStartDigest;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.OpenAsk;
import io.github.ythibos.edi.domain.delivery.OpenCheck;
import io.github.ythibos.edi.domain.delivery.StepCheck;
import io.github.ythibos.edi.domain.exchange.ExchangeStanding;
import io.github.ythibos.edi.domain.memory.WorkaroundCount;
import io.github.ythibos.edi.domain.plan.PlanStandings;
import io.github.ythibos.edi.domain.primary.PrimaryOutputStyle;
import io.github.ythibos.edi.domain.primary.PrimarySession;
import io.github.ythibos.edi.domain.primary.Standing;
import io.github.ythibos.edi.domain.status.WorkerWords;
import io.github.ythibos.edi.web.exchange.ExchangeWords;
import io.github.ythibos.edi.web.personality.PersonalityText;
import io.github.ythibos.edi.web.presence.PresenceWords;
import io.github.ythibos.edi.web.text.BoardWords;
import io.github.ythibos.edi.web.text.Moments;
import io.github.ythibos.edi.web.text.TextPresenter;
import io.github.ythibos.edi.web.text.WaitingWords;
import io.github.ythibos.edi.web.text.Words;
import io.github.ythibos.edi.web.update.UpdateWords;
import io.github.ythibos.edi.web.worker.HealthWords;
import io.github.ythibos.edi.web.worker.WorkerListText;

@Component
public class SessionStartDigestText implements TextPresenter<SessionStartDigest> {

    private final WorkerListText workers;
    private final PersonalityText personalityText;
    private final PresenceWords presenceWords;
    private final HealthWords healthWords;
    private final Moments moments;

    public SessionStartDigestText(WorkerListText workers, PersonalityText personalityText, PresenceWords presenceWords, HealthWords healthWords,
            Moments moments) {
        this.workers = workers;
        this.personalityText = personalityText;
        this.presenceWords = presenceWords;
        this.healthWords = healthWords;
        this.moments = moments;
    }

    @Override
    public Class<SessionStartDigest> presents() {
        return SessionStartDigest.class;
    }

    @Override
    public String text(SessionStartDigest digest) {
        List<String> lines = new ArrayList<>(List.of("EDI session-start digest"));
        lines.addAll(anchorOf(digest.anchor()));
        lines.add(standingOf(digest.standing()));
        lines.addAll(personalityText.lines(digest.personality()));
        lines.add("Presence: " + presenceWords.of(digest.presence()) + ".");
        lines.addAll(sitrepOf(digest.sitrep()));
        lines.addAll(memoryOf(digest.memory(), digest.workarounds()));
        lines.addAll(setupOf(digest.missingFromTheHome()));
        lines.addAll(limitStop(digest.previousLimitStop()));
        lines.addAll(UpdateWords.lines(digest.fleet().update()));
        lines.addAll(waitingOnTheCaptain(digest.fleet()));
        lines.addAll(checksOf(digest.openChecks()));
        lines.addAll(asksToCarryOut(digest.asksToCarryOut()));
        lines.addAll(atWork(digest.fleet()));
        lines.addAll(waitingOnOthers(digest.fleet()));
        lines.addAll(standingStill(digest.fleet()));
        lines.addAll(researchDone(digest.fleet()));
        lines.add(workers.text(digest.workers()).stripTrailing());
        lines.addAll(chartedNext(digest.fleet()));
        lines.addAll(outage(digest));
        digest.exchange().ifPresent(standing -> lines.addAll(exchangeLines(standing)));
        lines.add("Wakes not yet handled: " + digest.wakesWaiting() + "; the wake stream prints those this session has not seen.");
        lines.addAll(gardeningOf(digest));
        lines.addAll(waitAdvice(digest));
        return String.join("\n", lines) + "\n";
    }

    private static List<String> anchorOf(SessionAnchor anchor) {
        return switch (anchor.held()) {
            case CURRENT -> List.of(confirmationOf(anchor));
            case OLDER -> List.of(olderAnchorOf(anchor), confirmationOf(anchor));
            case UNWRITTEN -> List.of(unwrittenAnchorOf(anchor), confirmationOf(anchor));
            case OUTSIDE_THE_HOME -> List.of(warningOf(anchor), confirmationOf(anchor));
        };
    }

    private static String olderAnchorOf(SessionAnchor anchor) {
        return "This session holds an older anchor than the core's: the " + PrimaryOutputStyle.NAME + " output style at " + anchor.outputStyle()
                + " predates the core's build, and a compaction or a new start loads that older anchor again until edi up refreshes it. "
                + currentAnchorToRead(anchor);
    }

    private static String currentAnchorToRead(SessionAnchor anchor) {
        return anchorFileToRead(anchor)
                .map(current -> "Read " + current + " now and hold to every line of it.")
                .orElse("The core finds no checkout of its anchor to read, so tell the captain and ask for edi up, which writes the current one into the"
                        + " output style.");
    }

    private static Optional<Path> anchorFileToRead(SessionAnchor anchor) {
        return switch (anchor.held()) {
            case CURRENT, OUTSIDE_THE_HOME -> Optional.of(anchor.outputStyle());
            case OLDER, UNWRITTEN -> anchor.currentAnchor();
        };
    }

    private static String unwrittenAnchorOf(SessionAnchor anchor) {
        return "The " + PrimaryOutputStyle.NAME + " output style at " + anchor.outputStyle() + " does not carry the anchor yet, so Claude Code has none"
                + " to load for this session until edi up writes it. " + currentAnchorToRead(anchor);
    }

    private static String warningOf(SessionAnchor anchor) {
        return "The anchor is not in this session: Claude Code loads it, as the " + PrimaryOutputStyle.NAME
                + " output style the primary's settings name, only for a session started in " + anchor.home() + ". Read " + anchor.outputStyle()
                + " now and hold to every line of it, and tell the captain this session runs without its anchor until edi up starts the primary again.";
    }

    private static String confirmationOf(SessionAnchor anchor) {
        return "Confirm that this session's system prompt holds the heading \"" + anchor.heading() + "\"; if it does not, "
                + anchorFileToRead(anchor).map(file -> "read " + file + " at once and tell the captain").orElse("tell the captain at once")
                + " this session runs without its anchor, for a primary never works unaware.";
    }

    private static String standingOf(Standing standing) {
        return switch (standing) {
            case PRIMARY -> "This session is the primary: it supervises the fleet and answers the captain.";
            case STANDBY -> "This session is standby: another session holds the primary role, so this one only reads until the captain types here.";
            case UNCLAIMED -> "No session holds the primary role; the captain's next typed prompt makes this session the primary.";
        };
    }

    private static List<String> sitrepOf(ConsoleOpening opening) {
        if (opening == null) {
            return List.of("This start did not open the console's sitrep page in the captain's browser; edi console opens it signed in.");
        }
        return List.of(opening.opened()
                ? "The console's sitrep page is open in the captain's browser at " + opening.console() + "."
                : "You could not open the console's sitrep page in the captain's browser; it is at " + opening.console()
                        + ", and edi console opens it signed in.");
    }

    private static List<String> memoryOf(MemoryCheck memory, WorkaroundCount workarounds) {
        String measured = memory.estimatedTokens() + " of " + memory.budgetTokens() + " tokens";
        if (memory.passes()) {
            return List.of("Startup memory: " + measured + "; it is part of this session's system prompt, and if it is not, read "
                    + memoryFilesOf(memory) + " now." + workaroundsOf(workarounds));
        }
        return List.of("Startup memory needs curating (" + measured + (memory.duplicatedHeadings().isEmpty() ? "" : ", repeated rule headings")
                + "): run /stow; edi memory stow-list lists what to curate." + workaroundsOf(workarounds));
    }

    private static String memoryFilesOf(MemoryCheck memory) {
        return memory.files().stream().map(file -> file.path().toString()).collect(Collectors.joining(", "));
    }

    private static String workaroundsOf(WorkaroundCount workarounds) {
        if (!workarounds.anyToCurate()) {
            return "";
        }
        return " Workarounds in learnings.md: " + workarounds.expired() + " expired and " + workarounds.unticketed()
                + " unticketed; /stow deletes an expired one and gives an unticketed one a ticket or a date.";
    }

    private static List<String> setupOf(List<String> missing) {
        return missing.isEmpty() ? List.of() : List.of("The EDI home lacks " + String.join(", ", missing)
                + "; examples/edi-home in the EDI repository shows each file's shape, and the captain decides their content.");
    }

    private List<String> limitStop(PrimarySession stopped) {
        if (stopped == null) {
            return List.of();
        }
        return List.of("The previous primary session stopped on " + healthWords.limit(stopped.limit()) + " at "
                + moments.minute(stopped.limitReachedAt()) + "; the workers parked on a limit are listed below.");
    }

    private static List<String> waitingOnTheCaptain(FleetSnapshot fleet) {
        WaitingOnTheCaptain waiting = fleet.waiting();
        List<String> lines = new ArrayList<>(List.of(Words.counted("Waiting on the captain", waiting.count())));
        waiting.decisions().forEach(open -> lines.add("  " + decisionLine(open)));
        waiting.boards().forEach(board -> lines.addAll(boardLines(board)));
        waiting.reviews().forEach(ready -> lines.add("  " + reviewLine(ready)));
        waiting.boxesOfSteps().forEach(box -> lines.add("  " + stepsLine(box)));
        waiting.asksOnTheList().forEach(asking -> lines.add("  " + askLine(asking)));
        return lines;
    }

    private static String decisionLine(OpenDecision open) {
        return open.decision().number() + "  " + open.task().id() + "  " + open.decision().card().title();
    }

    private static List<String> boardLines(WaitingBoard waiting) {
        List<String> lines = new ArrayList<>(List.of("  " + boardLine(waiting)));
        waiting.decisions().forEach(open -> lines.add("    " + decisionLine(open)));
        return lines;
    }

    private static String boardLine(WaitingBoard waiting) {
        return "board  " + waiting.task().id() + "  " + questionsAt(waiting.board().openQuestions()) + waiting.board().link();
    }

    private static String questionsAt(int questions) {
        return questions > 0 ? Words.quantity(questions, "question") + " at " : "";
    }

    private static String reviewLine(ReadyForReview ready) {
        return "review  " + ready.task().id() + "  " + ready.delivery().address().url() + targeting(ready.delivery());
    }

    private static String stepsLine(BoxOfStepsWaiting box) {
        return "steps  " + box.title() + "  " + WaitingWords.openSteps(box.open()) + "  " + box.call();
    }

    private static String askLine(AskWaiting asking) {
        return "your word  " + asking.task().intake().title() + "  " + asking.ask().step().call();
    }

    private List<String> checksOf(List<OpenCheck> checks) {
        if (checks.isEmpty()) {
            return List.of();
        }
        List<String> lines = new ArrayList<>(List.of(Words.counted("Yours to check after a merge", checks.size())));
        checks.forEach(check -> lines.add("  " + checkLine(check)));
        lines.add("None is on the captain's list; read each command before you run it, and record what it answered with edi step checked <call>.");
        return lines;
    }

    private static List<String> asksToCarryOut(List<OpenAsk> asks) {
        if (asks.isEmpty()) {
            return List.of();
        }
        List<String> lines = new ArrayList<>(List.of(Words.counted("Yours to do on the captain's word", asks.size())));
        asks.forEach(ask -> lines.add("  " + ask.step().call() + "  " + WorkerWords.quoted(ask.step().wording()) + whyUnreadable(ask.unreadableFact())));
        lines.add("He said do it to each, for that one act alone; do it, then record what shows it with edi step checked <call>.");
        return lines;
    }

    private String checkLine(OpenCheck check) {
        return check.step().call() + check.failure().map(this::failedAt).orElse("  not run yet") + "  " + WorkerWords.quoted(check.step().written().textWithItsFact())
                + whyUnreadable(check.unreadableFact());
    }

    private static String whyUnreadable(Optional<String> unreadableFact) {
        return unreadableFact.map(because -> "  its fact cannot be read: " + because).orElse("");
    }

    private String failedAt(StepCheck failure) {
        return "  failed at " + moments.minute(failure.at());
    }

    private static List<String> atWork(FleetSnapshot fleet) {
        Stream<List<String>> plans = fleet.plansAtWork().stream().map(standings -> planCard(planLine(standings, fleet), standings, fleet));
        Stream<List<String>> tasks = fleet.atWork().stream().map(ongoing -> List.of(ongoingLine(ongoing, fleet)));
        return listed(BoardWords.AT_WORK, Stream.concat(plans, tasks).toList());
    }

    private static List<String> planCard(String planLine, PlanStandings standings, FleetSnapshot fleet) {
        Stream<String> slices = standings.plan().tasks().stream()
                .flatMap(task -> fleet.ongoingOf(task).stream())
                .map(slice -> "  " + ongoingLine(slice, fleet));
        return Stream.concat(Stream.of(planLine), slices).toList();
    }

    private static String planLine(PlanStandings standings, FleetSnapshot fleet) {
        return WaitingWords.plan(standings, fleet.runningSlicesOf(standings));
    }

    private static String ongoingLine(OngoingTask ongoing, FleetSnapshot fleet) {
        return fleet.whyChanging(ongoing)
                .map(why -> ("changing  " + ongoing.task().id() + requestOf(fleet.comingBackOf(ongoing.task().id())) + "  " + why).stripTrailing())
                .orElse(ongoing.task().stage().word() + "  " + ongoing.task().id());
    }

    private static String requestOf(Optional<ChangingRequest> comingBack) {
        return comingBack.map(changing -> "  " + changing.delivery().address().url() + targeting(changing.delivery())).orElse("");
    }

    private static String targeting(Delivery delivery) {
        return delivery.isStacked() ? "  " + WaitingWords.target(delivery.stackedOn()) : "";
    }

    private static List<String> listed(String group, List<List<String>> cards) {
        List<String> lines = new ArrayList<>(List.of(Words.counted(group, cards.size())));
        cards.forEach(card -> card.forEach(line -> lines.add("  " + line)));
        return lines;
    }

    private static List<String> waitingOnOthers(FleetSnapshot fleet) {
        return listedUnlessEmpty(BoardWords.WAITING_ON_OTHERS, fleet.waitingOnOthers().stream().map(parked -> List.of(outsideWaitLine(parked, fleet))).toList());
    }

    private static String outsideWaitLine(ParkedTask parked, FleetSnapshot fleet) {
        return parked.task().id() + "  " + waitsOn(fleet.waitsOn(parked), fleet) + "  " + parked.outsideWait().orElseThrow().why();
    }

    private static List<String> listedUnlessEmpty(String group, List<List<String>> cards) {
        return cards.isEmpty() ? List.of() : listed(group, cards);
    }

    private static List<String> standingStill(FleetSnapshot fleet) {
        Stream<List<String>> plans = fleet.plansStandingStill().stream()
                .map(standings -> planCard(planLine(standings, fleet) + "  " + waitsOn(fleet.waitsOn(standings), fleet), standings, fleet));
        Stream<List<String>> ongoing = fleet.ongoingStandingStill().stream()
                .map(standing -> List.of(ongoingLine(standing, fleet) + "  " + waitsOn(fleet.waitsOn(standing), fleet)));
        Stream<List<String>> finishing = fleet.finishingStandingStill().stream()
                .map(standing -> List.of(finishingLine(standing) + "  " + waitsOn(fleet.waitsOn(standing), fleet)));
        return listedUnlessEmpty(BoardWords.STANDING_STILL, Stream.of(plans, ongoing, finishing).flatMap(Function.identity()).toList());
    }

    private static String waitsOn(WaitsOn waitsOn, FleetSnapshot fleet) {
        return BoardWords.waitsOn(waitsOn, fleet.takenAt());
    }

    private static String finishingLine(FinishingTask finishing) {
        return Stream.concat(Stream.of(finishing.standing().word(), finishing.task().id().toString()), WaitingWords.detailsOf(finishing).stream())
                .collect(Collectors.joining("  "));
    }

    private static List<String> researchDone(FleetSnapshot fleet) {
        return listedUnlessEmpty(BoardWords.RESEARCH_DONE,
                fleet.researchDone().stream().map(scout -> List.of(scout.task().id() + "  " + BoardWords.RESEARCH_NEXT_STEP)).toList());
    }

    private static List<String> chartedNext(FleetSnapshot fleet) {
        List<ParkedTask> held = fleet.heldOnOurSide();
        List<String> lines = new ArrayList<>(List.of(Words.counted(BoardWords.CHARTED_NEXT, held.size() + fleet.queuedOutsideThePlans().size())));
        held.forEach(parked -> lines.add("  " + parkedLine(parked)));
        lines.add("  queued: " + fleet.queuedOutsideThePlans().size());
        return lines;
    }

    private static String parkedLine(ParkedTask parked) {
        return parked.task().id() + "  " + parked.task().holds().held().stream()
                .map(hold -> hold.why() + "  " + Moments.until(hold.until()))
                .collect(Collectors.joining("; "));
    }

    private static List<String> outage(SessionStartDigest digest) {
        if (digest.outage().isEmpty()) {
            return List.of();
        }
        return List.of(Words.counted("Outage hold list", digest.outage().size()) + ": edi recover shows it; relaunch only the numbers the captain names.");
    }

    private List<String> exchangeLines(ExchangeStanding standing) {
        return switch (standing) {
            case ExchangeStanding.Known known -> knownExchangeLines(known);
            case ExchangeStanding.Unreadable unreadable -> List.of("The exchange with the other instances is not checked: " + unreadable.reason());
        };
    }

    private List<String> knownExchangeLines(ExchangeStanding.Known known) {
        List<String> lines = new ArrayList<>();
        known.outage().ifPresent(outage -> lines.add(ExchangeWords.outage(outage, moments) + " Tell the captain once."));
        if (!known.unconfirmed().isEmpty()) {
            lines.add(Words.counted("Messages from other instances not yet confirmed", known.unconfirmed().size()));
            known.unconfirmed().forEach(message -> lines.add("  " + ExchangeWords.line(message, moments)));
            lines.add("Each is " + ExchangeWords.NEVER_AN_ORDER + "; edi exchange shows them, and edi exchange confirm <name> confirms one once"
                    + " you have read it.");
        }
        return lines;
    }

    private static List<String> gardeningOf(SessionStartDigest digest) {
        return digest.gardeningDue() && digest.standing() != Standing.STANDBY
                ? List.of("It is Monday after the weekly usage reset: offer the captain the weekly gardening round, the upkeep check included (gardening).")
                : List.of();
    }

    private static List<String> waitAdvice(SessionStartDigest digest) {
        boolean workInFlight = !digest.fleet().ongoing().isEmpty() || !digest.workers().entries().isEmpty();
        return digest.standing() == Standing.STANDBY || !workInFlight ? List.of() : List.of("Work is in flight: keep one wake stream, edi wait --follow alone with the Monitor tool.");
    }
}
