package io.github.ythibos.edi.application.board;

import static java.util.function.Predicate.not;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.store.BoardStore;
import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.decision.RaiseDecision;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.board.BoardBinding;
import io.github.ythibos.edi.domain.board.BoardCard;
import io.github.ythibos.edi.domain.board.BoardRound;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.BoardArmed;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.worker.WorkerId;

@Service
public class ArmBoard {

    private static final String HTML = ".html";

    private final WorkersRoot workersRoot;
    private final TaskStore tasks;
    private final DecisionStore decisions;
    private final BoardStore boards;
    private final EventLog events;
    private final RaiseDecision raiseDecision;
    private final BoardListeners listeners;
    private final BoardDecisionNames decisionNames;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public ArmBoard(WorkersRoot workersRoot, TaskStore tasks, DecisionStore decisions, BoardStore boards, EventLog events, RaiseDecision raiseDecision,
            BoardListeners listeners, BoardDecisionNames decisionNames, Clock clock, TransactionTemplate transaction) {
        this.workersRoot = workersRoot;
        this.tasks = tasks;
        this.decisions = decisions;
        this.boards = boards;
        this.events = events;
        this.raiseDecision = raiseDecision;
        this.listeners = listeners;
        this.decisionNames = decisionNames;
        this.clock = clock;
        this.transaction = transaction;
    }

    public Board arm(WorkerId worker, TaskReference reference, Path file, BoardRound round) {
        Board armed = transaction.execute(_ -> armedOrPostedAgain(worker, tasks.get(reference), file, round));
        listeners.listenTo(armed);
        return armed;
    }

    private Board armedOrPostedAgain(WorkerId worker, Task task, Path file, BoardRound round) {
        Instant now = clock.now();
        requireItsOwnWorker(task, worker);
        String board = boardFileOf(task, file).toString();
        round.bound().forEach(this::requireOpen);
        Optional<Board> listening = boards.listeningAt(board);
        Optional<Board> earlier = listening.or(() -> endedByTheCaptainAt(board));
        BoardRound raised = withItsCardRaised(round, task, worker, earlier).carryingForward(openBindingsOf(earlier));
        Board armed = listening
                .map(posting -> postedAgain(posting, task, raised))
                .orElseGet(() -> boards.arm(task.id(), board, raised, now));
        decisionNames.requireEveryOpenDecisionItNamesBound(armed);
        events.record(new BoardArmed(task.id(), armed.id(), armed.file(), armed.bound()), Actor.worker(worker), now);
        return armed;
    }

    private static void requireItsOwnWorker(Task task, WorkerId worker) {
        if (!worker.task().equals(task.id())) {
            throw new Refusal(Rule.OWN_TASK_BOARD, worker + " arms boards for its own task, " + worker.task() + ", not for " + task.id() + ".");
        }
    }

    private Path boardFileOf(Task task, Path file) {
        Path taskDirectory = workersRoot.taskDirectory(task.id());
        if (!file.isAbsolute() || !file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(HTML) || !Files.isRegularFile(file)) {
            throw new Refusal(Rule.BOARD_FILE, "A research board is an HTML file that exists, named by its absolute path; " + file + " is not.");
        }
        Path real = realPathOf(file);
        if (!Files.isDirectory(taskDirectory) || !real.startsWith(realPathOf(taskDirectory))) {
            throw new Refusal(Rule.BOARD_FILE, "A research board lives in its task's directory, " + taskDirectory + "; " + file + " does not.");
        }
        return real;
    }

    private void requireOpen(DecisionNumber number) {
        if (!decisions.get(number).isOpen()) {
            throw new Refusal(Rule.ANSWERED_ONCE, number + " is already answered; a board answers only open decisions.");
        }
    }

    private Optional<Board> endedByTheCaptainAt(String board) {
        return boards.latestAt(board).filter(Board::wasEndedByTheCaptain);
    }

    private BoardRound withItsCardRaised(BoardRound round, Task task, WorkerId worker, Optional<Board> earlier) {
        return round.carriedCard().map(card -> round.withItsCardRaisedAs(raised(card, task, worker, earlier))).orElse(round);
    }

    private DecisionNumber raised(BoardCard card, Task task, WorkerId worker, Optional<Board> earlier) {
        requireNotYetAnswered(card, task);
        requireRaisedAgainOnlyFromItsOwnBoard(card, task, earlier);
        return raiseDecision.raise(raisedAgainOrNew(card, task, earlier), card.card(), Actor.worker(worker));
    }

    private void requireNotYetAnswered(BoardCard card, Task task) {
        answeredDecisionAsking(card, task).ifPresent(ArmBoard::refuseToAskAgain);
    }

    private Optional<Decision> answeredDecisionAsking(BoardCard card, Task task) {
        return decisions.everyOneOfTask(task.id()).stream()
                .filter(not(Decision::isOpen))
                .filter(answered -> answered.card().asksTheSameAs(card.card()))
                .findFirst();
    }

    private static void refuseToAskAgain(Decision answered) {
        throw new Refusal(Rule.ANSWERED_ONCE, answered.number() + " on " + answered.task() + " already holds the captain's answer to \""
                + answered.card().title() + "\" (\""
                + answered.answer().verbatim() + "\"), so a board round raises it no more; arm the round without --card, or give a new question its own "
                + "title.");
    }

    private void requireRaisedAgainOnlyFromItsOwnBoard(BoardCard card, Task task, Optional<Board> earlier) {
        List<Decision> open = task.holds().openDecisions().stream().map(decisions::get).toList();
        if (open.stream().noneMatch(waiting -> raisesAgain(card, waiting, earlier))) {
            open.stream().reduce((_, latest) -> latest).ifPresent(ArmBoard::refuseANewCardBeside);
        }
    }

    private static boolean raisesAgain(BoardCard card, Decision open, Optional<Board> earlier) {
        return open.card().equals(card.card()) || earlier.filter(board -> board.bindings().contains(card.raisedAs(open.number()))).isPresent();
    }

    private static void refuseANewCardBeside(Decision open) {
        throw new Refusal(Rule.OPEN_CARD, open.number() + " already waits on the captain on " + open.task() + " (\"" + open.card().title()
                + "\"); if the board answers it, arm the round with that very card under --card, or report the new question to EDI with "
                + "edi status needs-decision --key <question>.");
    }

    private static TaskReference raisedAgainOrNew(BoardCard card, Task task, Optional<Board> earlier) {
        return earlier.flatMap(board -> openDecisionItBinds(board, card, task))
                .<TaskReference>map(TaskReference.ByDecision::new)
                .orElseGet(() -> new TaskReference.ById(task.id()));
    }

    private static Optional<DecisionNumber> openDecisionItBinds(Board board, BoardCard card, Task task) {
        return task.holds().openDecisions().stream().filter(open -> board.bindings().contains(card.raisedAs(open))).findFirst();
    }

    private List<BoardBinding> openBindingsOf(Optional<Board> earlier) {
        return earlier.map(board -> board.bindingsOfOpenDecisions(decisions::get)).orElse(List.of());
    }

    private Board postedAgain(Board listening, Task task, BoardRound round) {
        if (!listening.task().equals(task.id())) {
            throw new Refusal(Rule.BOARD_FILE, listening.file() + " is already armed for " + listening.task() + ".");
        }
        Board posted = listening.posted(round);
        boards.postRound(posted);
        return posted;
    }

    private static Path realPathOf(Path path) {
        try {
            return path.toRealPath();
        } catch (IOException unreadable) {
            throw new Refusal(Rule.BOARD_FILE, path + " cannot be read: " + unreadable.getMessage());
        }
    }
}
