package io.github.ythibos.edi.web.presence;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.fleet.ErrorStoppedWorker;
import io.github.ythibos.edi.application.fleet.FinishingTask;
import io.github.ythibos.edi.application.fleet.OngoingTask;
import io.github.ythibos.edi.application.fleet.OpenDecision;
import io.github.ythibos.edi.application.fleet.ReadyForReview;
import io.github.ythibos.edi.application.fleet.StepAfterLandingWaiting;
import io.github.ythibos.edi.application.fleet.WaitingBoard;
import io.github.ythibos.edi.application.fleet.WaitingOnTheCaptain;
import io.github.ythibos.edi.application.presence.ReturnBrief;
import io.github.ythibos.edi.application.presence.Setback;
import io.github.ythibos.edi.domain.status.WorkerWords;
import io.github.ythibos.edi.web.text.TextPresenter;
import io.github.ythibos.edi.web.text.WaitingWords;
import io.github.ythibos.edi.web.text.Words;

@Component
public class ReturnBriefText implements TextPresenter<ReturnBrief> {

    static final String INSTRUCTION = "EDI return brief: show the captain the lines below verbatim, in one fenced block, before you answer their message.";
    private static final int MOST_SHOWN = 10;

    private final PresenceWords presenceWords;

    public ReturnBriefText(PresenceWords presenceWords) {
        this.presenceWords = presenceWords;
    }

    @Override
    public Class<ReturnBrief> presents() {
        return ReturnBrief.class;
    }

    @Override
    public String text(ReturnBrief brief) {
        List<String> lines = new ArrayList<>(List.of(INSTRUCTION, "While you were away (" + presenceWords.of(brief.left()) + "):"));
        lines.addAll(section("Needs your decision", waitingItems(brief.waiting()), Function.identity()));
        lines.addAll(section("Landed", brief.landed(), oneLine(landed -> landed.task().intake().title())));
        lines.addAll(section("Failed", failuresOf(brief), Function.identity()));
        lines.addAll(section("Running", brief.running(), oneLine(ongoing -> runningLine(ongoing, brief))));
        lines.addAll(finishingSection(brief.finishing()));
        return String.join("\n", lines) + "\n";
    }

    private static <T> List<String> section(String heading, List<T> items, Function<T, List<String>> linesOfItem) {
        List<String> lines = new ArrayList<>(List.of(Words.counted(heading, items.size())));
        items.stream().limit(MOST_SHOWN).flatMap(item -> linesOfItem.apply(item).stream()).forEach(line -> lines.add("  " + line));
        if (items.size() > MOST_SHOWN) {
            lines.add("  (+" + (items.size() - MOST_SHOWN) + " more; edi sitrep shows them)");
        }
        return lines;
    }

    private static List<List<String>> waitingItems(WaitingOnTheCaptain waiting) {
        return Stream.of(
                        waiting.decisions().stream().map(open -> List.of(decisionLine(open))),
                        waiting.boards().stream().map(ReturnBriefText::boardWithItsDecisions),
                        waiting.reviews().stream().map(ready -> List.of(reviewLine(ready))),
                        waiting.stepsAfterLanding().stream().map(step -> List.of(stepLine(step))))
                .flatMap(Function.identity())
                .toList();
    }

    private static <T> Function<T, List<String>> oneLine(Function<T, String> line) {
        return line.andThen(List::of);
    }

    private static String decisionLine(OpenDecision open) {
        return open.decision().number() + "  " + open.decision().card().title();
    }

    private static List<String> boardWithItsDecisions(WaitingBoard waiting) {
        return Stream.concat(Stream.of(boardLine(waiting)), waiting.decisions().stream().map(open -> "  " + decisionLine(open))).toList();
    }

    private static String boardLine(WaitingBoard waiting) {
        return WaitingWords.board(waiting.task().intake().title(), waiting.board().openQuestions(), waiting.board().link());
    }

    private static String reviewLine(ReadyForReview ready) {
        return WaitingWords.review(ready.task().intake().title(), ready.delivery().address().url(), ready.delivery().stackedOn(),
                ready.stepsAfterLanding());
    }

    private static String stepLine(StepAfterLandingWaiting waiting) {
        return WaitingWords.stepAfterLanding(waiting.task().intake().title(), waiting.step().number(), waiting.step().text(), waiting.step().call());
    }

    private static List<List<String>> failuresOf(ReturnBrief brief) {
        return Stream.concat(
                        brief.waiting().errorStopped().stream().map(ReturnBriefText::errorStoppedLine),
                        brief.setbacks().stream().map(ReturnBriefText::setbackLine))
                .map(List::of)
                .toList();
    }

    private static String errorStoppedLine(ErrorStoppedWorker stopped) {
        return stopped.task().intake().title() + ": its worker stopped on an error and needs me; I stop and relaunch it";
    }

    private static String setbackLine(Setback setback) {
        return setback.title() + ": " + switch (setback.event()) {
            case "StatusReported" -> "failed, " + WorkerWords.quoted(setback.detail());
            case "WorkerDied" -> "its worker stopped unexpectedly";
            case "LostInOutage" -> "its worker was lost in an outage and waits on the recovery list";
            case "WorkerLaunchFailed", "DeferredLaunchFailed" -> "its worker did not start";
            case "BranchDeliveryFailed", "ChangeNotApplied" -> "its delivery to your local copy failed: " + setback.detail();
            case "CleanupRefused" -> "its cleanup found work that has not landed: " + setback.detail();
            case "RecoveryFailed" -> "its relaunch failed: " + setback.detail();
            default -> "the tracker refused an update: " + setback.detail();
        };
    }

    private static String runningLine(OngoingTask ongoing, ReturnBrief brief) {
        String title = WaitingWords.ongoing(ongoing.task().intake().title(), ongoing);
        return brief.whyChanging(ongoing).map(why -> title + ": " + WaitingWords.changing(why, brief.comingBackOf(ongoing))).orElse(title);
    }

    private static List<String> finishingSection(List<FinishingTask> finishing) {
        return finishing.isEmpty() ? List.of() : section("Finishing", finishing, oneLine(ReturnBriefText::finishingLine));
    }

    private static String finishingLine(FinishingTask finishing) {
        return WaitingWords.finishing(finishing.task().intake().title(), finishing);
    }
}
