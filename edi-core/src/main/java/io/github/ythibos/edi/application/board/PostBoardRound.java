package io.github.ythibos.edi.application.board;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.BoardStore;
import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.application.dispatch.WorkerPlaces;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.board.BoardRound;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardArmed;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardRoundPosted;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.worker.Worker;

@Service
public class PostBoardRound {

    private final BoardStore boards;
    private final DecisionStore decisions;
    private final WorkerPlaces places;
    private final BoardListeners listeners;
    private final BoardDecisionNames decisionNames;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public PostBoardRound(BoardStore boards, DecisionStore decisions, WorkerPlaces places, BoardListeners listeners,
            BoardDecisionNames decisionNames, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.boards = boards;
        this.decisions = decisions;
        this.places = places;
        this.listeners = listeners;
        this.decisionNames = decisionNames;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public Board post(Path file, String link, int questions, Actor actor) {
        String board = realPathOf(file).toString();
        Board posted = transaction.execute(_ -> boards.listeningAt(board)
                .map(listening -> postedOn(listening, link, questions, actor))
                .orElseGet(() -> armedAgain(endedBoardAt(file, board), link, questions, actor)));
        listeners.listenTo(posted);
        return posted;
    }

    private Board postedOn(Board listening, String link, int questions, Actor actor) {
        Board posted = listening.posted(new BoardRound(link, questions, listening.bindings()));
        decisionNames.requireEveryOpenDecisionItNamesBound(posted);
        boards.postRound(posted);
        events.record(new BoardRoundPosted(posted.task(), posted.id(), posted.link(), posted.openQuestions()), actor, clock.now());
        return posted;
    }

    private Board endedBoardAt(Path file, String board) {
        return boards.latestAt(board).filter(Board::wasEndedByTheCaptain)
                .orElseThrow(() -> new Refusal(Rule.BOARD_FILE, "No research board listens at " + file + "; its scout arms it with edi board arm."));
    }

    private Board armedAgain(Board ended, String link, int questions, Actor actor) {
        places.liveWorkerOf(ended.task()).ifPresent(scout -> refuseToTakeTheBoardFrom(scout, ended));
        Instant now = clock.now();
        Board armed = boards.arm(ended.task(), ended.file(), new BoardRound(link, questions, ended.bindingsOfOpenDecisions(decisions::get)), now);
        decisionNames.requireEveryOpenDecisionItNamesBound(armed);
        events.record(new BoardArmed(armed.task(), armed.id(), armed.file(), armed.bound()), actor, now);
        return armed;
    }

    private static void refuseToTakeTheBoardFrom(Worker scout, Board ended) {
        throw new Refusal(Rule.OWN_TASK_BOARD, "The captain ended the session of the board " + ended.file() + ", and " + scout.id()
                + " still serves " + ended.task() + "; it arms the board again with edi board arm.");
    }

    private static Path realPathOf(Path file) {
        try {
            return file.toRealPath();
        } catch (IOException unreadable) {
            throw new Refusal(Rule.BOARD_FILE, "No research board listens at " + file + ": " + unreadable.getMessage());
        }
    }
}
