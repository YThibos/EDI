package io.github.ythibos.edi.web.report;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

import io.github.ythibos.edi.application.fleet.AskWaiting;
import io.github.ythibos.edi.application.fleet.BoxOfStepsWaiting;
import io.github.ythibos.edi.application.fleet.ErrorStoppedWorker;
import io.github.ythibos.edi.application.fleet.OpenDecision;
import io.github.ythibos.edi.application.fleet.ReadyForReview;
import io.github.ythibos.edi.application.fleet.WaitingBoard;
import io.github.ythibos.edi.application.fleet.WaitingOnTheCaptain;
import io.github.ythibos.edi.application.fleet.WorkerQuestion;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.decision.Decision;

final class WaitingEntries {

    private WaitingEntries() {
    }

    static List<DecisionZone.Entry> of(WaitingOnTheCaptain waiting) {
        return Stream.of(
                        waiting.decisions().stream().map(WaitingEntries::call),
                        waiting.boards().stream().map(WaitingEntries::boardQuestions),
                        waiting.reviews().stream().map(WaitingEntries::review),
                        waiting.boxesOfSteps().stream().map(WaitingEntries::stepsBox),
                        waiting.asksOnTheList().stream().map(WaitingEntries::ask),
                        waiting.workerQuestions().stream().map(WaitingEntries::workerWaiting),
                        waiting.errorStopped().stream().map(WaitingEntries::errorStopped))
                .flatMap(Function.identity())
                .toList();
    }

    private static DecisionZone.Entry call(OpenDecision open) {
        Decision decision = open.decision();
        return new DecisionZone.Call(decision.number(), ProjectSet.of(open.task()), decision.card());
    }

    private static DecisionZone.Entry boardQuestions(WaitingBoard waiting) {
        Board board = waiting.board();
        return new DecisionZone.BoardQuestions(ProjectSet.of(waiting.task()), waiting.task().intake().title(), board.openQuestions(), board.link(),
                waiting.decisions().stream().map(WaitingEntries::boardDecision).toList());
    }

    private static DecisionZone.BoardDecision boardDecision(OpenDecision open) {
        return new DecisionZone.BoardDecision(open.decision().number(), open.decision().card().title());
    }

    private static DecisionZone.Entry review(ReadyForReview ready) {
        return new DecisionZone.Review(ProjectSet.of(ready.task()), ready.task().intake().title(), ready.delivery().address().url(),
                ready.delivery().stackedOn(), ready.stepsAfterLanding());
    }

    private static DecisionZone.Entry stepsBox(BoxOfStepsWaiting box) {
        return new DecisionZone.StepsBox(ProjectSet.of(box.tasks()), box.title(), box.open(), box.call());
    }

    private static DecisionZone.Entry ask(AskWaiting asking) {
        return new DecisionZone.Ask(ProjectSet.of(asking.task()), asking.task().intake().title(), asking.ask().step().call());
    }

    private static DecisionZone.Entry workerWaiting(WorkerQuestion question) {
        return new DecisionZone.WorkerWaiting(ProjectSet.of(question.task()), question.task().intake().title(), question.question(),
                question.waited());
    }

    private static DecisionZone.Entry errorStopped(ErrorStoppedWorker stopped) {
        return new DecisionZone.ErrorStopped(ProjectSet.of(stopped.task()), stopped.task().intake().title(), stopped.stoppedFor());
    }
}
