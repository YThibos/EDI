package io.github.ythibos.edi.web.console;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import io.github.ythibos.edi.application.fleet.TaskLinks;

public record ConsoleSitrep(
        String schema,
        Instant generated,
        String zone,
        String machine,
        String address,
        PresenceShown presence,
        LimitStop usageLimit,
        List<Card> decisions,
        List<Board> boards,
        List<Review> reviews,
        List<MergedDelivery> mergedDeliveries,
        List<Ticket> tickets,
        List<Ticket> quietTickets,
        List<Question> workerQuestions,
        DealtWithShown dealtWith,
        List<Ongoing> ongoing,
        List<OngoingPlan> plans,
        List<Finishing> finishing,
        List<Landed> landed,
        int landedTotal,
        List<Charted> charted,
        int chartedTotal,
        Map<String, TaskLinks> links) {

    public static final String EDI_SITREP_V1 = "edi-sitrep.v1";

    public ConsoleSitrep {
        decisions = List.copyOf(decisions);
        boards = List.copyOf(boards);
        reviews = List.copyOf(reviews);
        mergedDeliveries = List.copyOf(mergedDeliveries);
        tickets = List.copyOf(tickets);
        quietTickets = List.copyOf(quietTickets);
        workerQuestions = List.copyOf(workerQuestions);
        ongoing = List.copyOf(ongoing);
        plans = List.copyOf(plans);
        finishing = List.copyOf(finishing);
        landed = List.copyOf(landed);
        charted = List.copyOf(charted);
        links = Map.copyOf(links);
    }

    public record PresenceShown(String mode, boolean demo, String words) {
    }

    public record LimitStop(Instant resetsAt, List<String> tasks) {

        public LimitStop {
            tasks = List.copyOf(tasks);
        }
    }

    public record Card(String number, String task, List<String> projects, String title, String context, List<Option> options,
            Recommendation recommended, boolean urgent, Instant raisedAt, String stops) {
    }

    public record Option(String key, String text) {
    }

    public record Recommendation(String key, String why) {
    }

    public record Board(String call, String task, String title, List<String> projects, int questions, String link, List<BoardDecision> decisions) {

        public Board {
            decisions = List.copyOf(decisions);
        }
    }

    public record BoardDecision(String number, String title) {
    }

    public record Review(String task, String title, List<String> projects, String url, String stackedOn, AfterLanding afterLanding,
            Instant stoppedOnAnErrorAt) {
    }

    public record MergedDelivery(String call, String task, String title, List<String> projects, List<Step> steps, List<String> notes) {

        public MergedDelivery {
            steps = List.copyOf(steps);
            notes = List.copyOf(notes);
        }
    }

    public record Ticket(String call, String key, List<String> projects, List<Slice> slices, List<Step> steps) {

        public Ticket {
            projects = List.copyOf(projects);
            slices = List.copyOf(slices);
            steps = List.copyOf(steps);
        }
    }

    public record Slice(String task, String name, boolean stillToBeMerged, List<String> notes) {

        public Slice {
            notes = List.copyOf(notes);
        }
    }

    public record Step(String call, String task, int number, String kind, String text, List<Piece> pieces, List<String> checklist, boolean done) {

        public Step {
            pieces = List.copyOf(pieces);
            checklist = List.copyOf(checklist);
        }
    }

    public record Piece(String kind, String text, String href, String anchor, String address) {

        public static final String PROSE = "text";
        public static final String CODE = "code";
        public static final String LINK = "link";
        public static final String HEADING = "heading";
        public static final String PATH = "path";
    }

    public record AfterLanding(List<String> steps, String landingOrder) {

        public AfterLanding {
            steps = List.copyOf(steps);
        }
    }

    public record Question(String task, String title, List<String> projects, String question, Instant askedAt) {
    }

    public record DealtWithShown(List<Answer> decisions, List<SettledBoard> boards, List<SettledReview> reviews) {

        public DealtWithShown {
            decisions = List.copyOf(decisions);
            boards = List.copyOf(boards);
            reviews = List.copyOf(reviews);
        }
    }

    public record Answer(String call, String number, String task, List<String> projects, String title, String verbatim, String option, String channel,
            Instant answeredAt) {
    }

    public record SettledBoard(String call, String task, String title, List<String> projects, String link, String state) {
    }

    public record SettledReview(String call, String task, String title, List<String> projects, String url, String state, AfterLanding afterLanding) {
    }

    public record Ongoing(String task, String key, String title, String kind, List<String> projects, String state, String doing, String draft,
            String comingBack, Instant limitResetsAt, Instant stoppedOnAnErrorAt) {
    }

    public record OngoingPlan(String key, String title, String project, int total, List<StageCount> stages, List<PlanSlice> slices, NextSlice next) {

        public OngoingPlan {
            stages = List.copyOf(stages);
            slices = List.copyOf(slices);
        }
    }

    public record StageCount(String stage, long count) {
    }

    public record PlanSlice(int number, String task, String title, String stage, boolean ongoing, String comingBack, Instant stoppedOnAnErrorAt) {
    }

    public record NextSlice(int number, String title, String waitsFor) {
    }

    public record Finishing(String task, String key, String title, String kind, List<String> projects, String state, String note, String notLanded,
            String draft, Instant stoppedOnAnErrorAt) {
    }

    public record Landed(String task, String title, String kind, List<String> projects, Instant landedAt, String draft) {
    }

    public record Charted(String task, String title, String kind, List<String> projects, String waiting) {
    }
}
