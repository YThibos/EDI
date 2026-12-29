package io.github.ythibos.edi.application.board;

import static java.util.function.Predicate.not;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.store.DecisionStore;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.board.BoardText;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.rule.Rule;

@Component
public class BoardDecisionNames {

    private final WorkersRoot workersRoot;
    private final DecisionStore decisions;

    public BoardDecisionNames(WorkersRoot workersRoot, DecisionStore decisions) {
        this.workersRoot = workersRoot;
        this.decisions = decisions;
    }

    public void requireEveryOpenDecisionItNamesBound(Board board) {
        List<DecisionNumber> unbound = openDecisionsNamedOn(board).stream().filter(not(board.bound()::contains)).toList();
        if (!unbound.isEmpty()) {
            String numbers = unbound.stream().map(DecisionNumber::toString).collect(Collectors.joining(","));
            throw new Refusal(Rule.NAMED_DECISION_BOUND, "The board names open decisions this round does not bind: " + numbers + "; only its scout's "
                    + "edi board arm --bind " + numbers + " binds them, with them left out of --questions, so the captain's answer on this board reaches "
                    + "them; otherwise take their numbers off the board and report the proposal to EDI with edi status needs-decision --key <question>.");
        }
    }

    private List<DecisionNumber> openDecisionsNamedOn(Board board) {
        return DecisionNumber.namedIn(BoardText.visibleIn(textOf(boardFileOf(board)))).stream()
                .flatMap(named -> decisions.numbered(named).stream())
                .filter(Decision::isOpen)
                .map(Decision::number)
                .toList();
    }

    private Path boardFileOf(Board board) {
        Path taskDirectory = realPathOf(workersRoot.taskDirectory(board.task()));
        Path file = taskDirectory.resolve(board.file()).normalize();
        if (!file.startsWith(taskDirectory)) {
            throw new Refusal(Rule.BOARD_FILE, "A research board lives in its task's directory, " + taskDirectory + "; " + board.file() + " does not.");
        }
        return file;
    }

    private static Path realPathOf(Path path) {
        try {
            return path.toRealPath();
        } catch (IOException unreadable) {
            throw new Refusal(Rule.BOARD_FILE, path + " cannot be read: " + unreadable.getMessage());
        }
    }

    private static String textOf(Path board) {
        try {
            return Files.readString(board);
        } catch (IOException unreadable) {
            throw new Refusal(Rule.BOARD_FILE, board + " cannot be read: " + unreadable.getMessage());
        }
    }
}
