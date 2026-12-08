package io.github.ythibos.edi.web.report;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.decision.DecisionCard;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.DecisionOption;
import io.github.ythibos.edi.domain.decision.Recommendation;
import io.github.ythibos.edi.web.text.WaitingWords;

final class DecisionZone {

    private static final String TOP_RULE = "╔══ NEEDS YOUR DECISION ══ ";
    private static final String DOUBLE_RULE = "═";
    private static final String BOTTOM_CORNER = "╚";
    private static final String RAIL = "║";
    private static final String ON_THE_RAIL = "║  ";
    private static final String NOTHING_WAITING = "║  Nothing waiting on you";
    private static final String GROUP_RULE = "╟── ";
    private static final String SINGLE_RULE = "─";
    private static final int GROUP_RULE_COLUMNS = 40;
    private static final int SHORTEST_GROUP_TAIL = 4;
    private static final int RAIL_COLUMNS = 3;
    private static final int NUMBER_COLUMNS = 6;
    private static final String CARD_INDENT = " ".repeat(NUMBER_COLUMNS);
    private static final String BOARD_DECISION_INDENT = " ".repeat(2 * NUMBER_COLUMNS);
    private static final String OPTION_INDENT = " ".repeat(11);
    private static final String MARKED_INDENT = " ".repeat(8);
    private static final String ASK_INDENT = " ".repeat(15);
    private static final String OPTION_RULE = "┄".repeat(40);

    private DecisionZone() {
    }

    static List<String> lines(List<Entry> waiting, int width) {
        List<String> lines = new ArrayList<>();
        lines.add(topRule(openAmong(waiting), width));
        groupsOf(waiting).forEach((title, group) -> lines.addAll(groupLines(title, group, width - RAIL_COLUMNS)));
        lines.add(waiting.isEmpty() ? NOTHING_WAITING : RAIL);
        lines.add(BOTTOM_CORNER + DOUBLE_RULE.repeat(width - 1));
        return lines;
    }

    private static int openAmong(List<Entry> waiting) {
        return waiting.stream().mapToInt(Entry::open).sum();
    }

    private static String topRule(int open, int width) {
        String top = TOP_RULE + (open > 0 ? open + " open " : "nothing open ");
        return top + DOUBLE_RULE.repeat(Math.max(0, width - WordWrap.columns(top)));
    }

    private static Map<String, List<Entry>> groupsOf(List<Entry> waiting) {
        return waiting.stream().collect(Collectors.groupingBy(entry -> entry.projects().title(), LinkedHashMap::new, Collectors.toList()));
    }

    private static List<String> groupLines(String title, List<Entry> group, int boxWidth) {
        List<String> lines = new ArrayList<>();
        lines.add(RAIL);
        lines.add(GROUP_RULE + title + " " + SINGLE_RULE.repeat(Math.max(SHORTEST_GROUP_TAIL, GROUP_RULE_COLUMNS - WordWrap.columns(title))));
        group.forEach(entry -> lines.addAll(entryLines(entry, boxWidth)));
        return lines;
    }

    private static List<String> entryLines(Entry entry, int boxWidth) {
        return switch (entry) {
            case Call call -> decisionLines(call, boxWidth);
            case Reminder reminder -> reminderLines(reminder, boxWidth);
            case InTheRound inTheRound -> inTheRoundLines(inTheRound, boxWidth);
            case BoardQuestions board -> boardLines(board, boxWidth);
            case Review review -> singleLine(WaitingWords.review(review.title(), review.url(), review.stackedOn(), review.stepsAfterLanding()), boxWidth);
            case AfterLanding step -> singleLine(WaitingWords.stepAfterLanding(step.title(), step.number(), step.text(), step.call()), boxWidth);
            case ChangingAgain changing -> singleLine(WaitingWords.changingAgain(changing.title(), changing.url(), changing.why(), changing.stackedOn()),
                    boxWidth);
            case WorkerWaiting worker -> workerLines(worker, boxWidth);
        };
    }

    private static List<String> decisionLines(Call call, int boxWidth) {
        DecisionCard card = call.card();
        List<String> lines = new ArrayList<>(titleLines(card.title(), call.number(), boxWidth));
        if (!card.context().isEmpty()) {
            lines.addAll(row(Glyphs.safe(card.context()), CARD_INDENT, CARD_INDENT, boxWidth));
        }
        lines.addAll(choiceLines(card, boxWidth));
        return lines;
    }

    private static List<String> reminderLines(Reminder reminder, int boxWidth) {
        List<String> lines = new ArrayList<>(titleLines(reminder.card().title(), reminder.number(), boxWidth));
        lines.addAll(choiceLines(reminder.card(), boxWidth));
        return lines;
    }

    private static List<String> inTheRoundLines(InTheRound inTheRound, int boxWidth) {
        List<String> lines = new ArrayList<>(titleLines(inTheRound.card().title(), inTheRound.number(), boxWidth));
        lines.addAll(row("» " + WaitingWords.inTheRound(inTheRound.closesAt()), CARD_INDENT, MARKED_INDENT, boxWidth));
        return lines;
    }

    private static List<String> boardLines(BoardQuestions board, int boxWidth) {
        List<String> lines = singleLine(WaitingWords.board(board.title(), board.questions(), board.link()), boxWidth);
        board.decisions().forEach(decision -> lines.addAll(boardDecisionLines(decision, boxWidth)));
        return lines;
    }

    private static List<String> singleLine(String text, int boxWidth) {
        return row(Glyphs.safe(text), "", CARD_INDENT, boxWidth);
    }

    private static List<String> workerLines(WorkerWaiting worker, int boxWidth) {
        List<String> lines = new ArrayList<>(row(Glyphs.safe(WaitingWords.waitingOnEdi(worker.title())), "", CARD_INDENT, boxWidth));
        lines.addAll(row(Glyphs.safe(WaitingWords.workerAsks(worker.question())), CARD_INDENT, ASK_INDENT, boxWidth));
        lines.addAll(row(WaitingWords.workerWaited(worker.waited()), CARD_INDENT, CARD_INDENT, boxWidth));
        return lines;
    }

    private static List<String> titleLines(String title, DecisionNumber number, int boxWidth) {
        return row(Glyphs.safe(title), numbered(number), CARD_INDENT, boxWidth);
    }

    private static String numbered(DecisionNumber number) {
        String written = number.toString();
        return written + " ".repeat(Math.max(0, NUMBER_COLUMNS - written.length()));
    }

    private static List<String> row(String text, String lead, String hangingIndent, int boxWidth) {
        List<String> lines = new ArrayList<>();
        lines.add(RAIL);
        lines.addAll(onTheRail(WordWrap.hanging(text, boxWidth, lead, hangingIndent)));
        return lines;
    }

    private static List<String> onTheRail(List<String> lines) {
        return lines.stream().map(line -> ON_THE_RAIL + line).toList();
    }

    private static List<String> choiceLines(DecisionCard card, int boxWidth) {
        List<String> lines = new ArrayList<>(optionsLines(card.options(), boxWidth));
        lines.addAll(recommendedLines(card.recommendation(), boxWidth));
        return lines;
    }

    private static List<String> optionsLines(List<DecisionOption> options, int boxWidth) {
        List<String> lines = new ArrayList<>();
        options.forEach(option -> {
            if (!lines.isEmpty()) {
                lines.addAll(optionSeparator());
            }
            lines.addAll(row(Glyphs.safe(option.text()), CARD_INDENT + "(" + option.key() + ")  ", OPTION_INDENT, boxWidth));
        });
        return lines;
    }

    private static List<String> optionSeparator() {
        return List.of(RAIL, ON_THE_RAIL + CARD_INDENT + OPTION_RULE);
    }

    private static List<String> recommendedLines(Recommendation recommendation, int boxWidth) {
        return row("» Recommended: " + recommendation.key() + " - " + Glyphs.safe(recommendation.why()), CARD_INDENT, MARKED_INDENT, boxWidth);
    }

    private static List<String> boardDecisionLines(BoardDecision decision, int boxWidth) {
        return onTheRail(WordWrap.hanging(Glyphs.safe(decision.title()), boxWidth, CARD_INDENT + numbered(decision.number()), BOARD_DECISION_INDENT));
    }

    sealed interface Entry {

        ProjectSet projects();

        default int open() {
            return 1;
        }
    }

    record Call(DecisionNumber number, ProjectSet projects, DecisionCard card) implements Entry {
    }

    record Reminder(DecisionNumber number, ProjectSet projects, DecisionCard card) implements Entry {
    }

    record InTheRound(DecisionNumber number, ProjectSet projects, DecisionCard card, String closesAt) implements Entry {
    }

    record BoardQuestions(ProjectSet projects, String title, int questions, String link, List<BoardDecision> decisions) implements Entry {

        BoardQuestions {
            decisions = List.copyOf(decisions);
        }
    }

    record BoardDecision(DecisionNumber number, String title) {
    }

    record Review(ProjectSet projects, String title, String url, String stackedOn, int stepsAfterLanding) implements Entry {
    }

    record AfterLanding(ProjectSet projects, String title, int number, String text, CallKey call) implements Entry {
    }

    record ChangingAgain(ProjectSet projects, String title, String url, String why, String stackedOn) implements Entry {

        @Override
        public int open() {
            return 0;
        }
    }

    record WorkerWaiting(ProjectSet projects, String title, String question, Duration waited) implements Entry {

        @Override
        public int open() {
            return 0;
        }
    }
}
