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
        SpeechShown speech,
        LimitStop usageLimit,
        List<Card> decisions,
        List<Board> boards,
        List<Review> reviews,
        List<MergedDelivery> mergedDeliveries,
        List<Ticket> tickets,
        List<Ticket> quietTickets,
        List<Ask> asks,
        List<Ask> asksPutOff,
        int checkedForYouTotal,
        UpdateLine update,
        List<Question> workerQuestions,
        List<Ongoing> atWork,
        List<OngoingPlan> plansAtWork,
        List<OutsideWait> waitingOnOthers,
        List<StandingStill> standingStill,
        List<OngoingPlan> plansStandingStill,
        List<ResearchDone> researchDone,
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
        asks = List.copyOf(asks);
        asksPutOff = List.copyOf(asksPutOff);
        workerQuestions = List.copyOf(workerQuestions);
        atWork = List.copyOf(atWork);
        plansAtWork = List.copyOf(plansAtWork);
        waitingOnOthers = List.copyOf(waitingOnOthers);
        standingStill = List.copyOf(standingStill);
        plansStandingStill = List.copyOf(plansStandingStill);
        researchDone = List.copyOf(researchDone);
        landed = List.copyOf(landed);
        charted = List.copyOf(charted);
        links = Map.copyOf(links);
    }

    public record PresenceShown(String mode, boolean demo, String words) {
    }

    public record SpeechShown(String state, Instant since, String words) {
    }

    public record LimitStop(Instant resetsAt, List<String> tasks) {

        public LimitStop {
            tasks = List.copyOf(tasks);
        }
    }

    public record UpdateLine(String headline, List<String> titles) {

        public UpdateLine {
            titles = List.copyOf(titles);
        }
    }

    public record Card(String number, String task, List<String> projects, String title, String context, List<Option> options,
            Recommendation recommended, boolean urgent, Instant raisedAt, String stops) {
    }

    public record Option(String key, String text) {
    }

    public record Recommendation(String key, String why) {
    }

    public record Board(String number, String task, String title, List<String> projects, int questions, String link, List<BoardDecision> decisions) {

        public Board {
            decisions = List.copyOf(decisions);
        }
    }

    public record BoardDecision(String number, String title) {
    }

    public record Review(String task, String title, List<String> projects, String url, String stackedOn, AfterLanding afterLanding,
            Instant stoppedOnAnErrorAt) {
    }

    public record MergedDelivery(String call, String task, String title, List<String> projects, List<Step> steps, List<String> notes,
            List<Proof> proven) {

        public MergedDelivery {
            steps = List.copyOf(steps);
            notes = List.copyOf(notes);
            proven = List.copyOf(proven);
        }
    }

    public record Ticket(String call, String key, List<String> projects, List<Slice> slices, List<Step> steps) {

        public Ticket {
            projects = List.copyOf(projects);
            slices = List.copyOf(slices);
            steps = List.copyOf(steps);
        }
    }

    public record Slice(String task, String name, boolean stillToBeMerged, List<String> notes, List<Proof> proven) {

        public Slice {
            notes = List.copyOf(notes);
            proven = List.copyOf(proven);
        }
    }

    public record Proof(List<Piece> pieces) {

        public Proof {
            pieces = List.copyOf(pieces);
        }
    }

    public record Step(String call, String task, int number, String kind, String reason, String text, List<Piece> pieces, List<String> checklist,
            boolean done, StepCheckShown check, String factUnreadable, Instant waitsSince) {

        public Step {
            pieces = List.copyOf(pieces);
            checklist = List.copyOf(checklist);
        }
    }

    public record Ask(String title, List<String> projects, Step step, List<Piece> where, List<Piece> undo, String answer, List<String> notes) {

        public Ask {
            where = List.copyOf(where);
            undo = List.copyOf(undo);
            notes = List.copyOf(notes);
        }
    }

    public record StepCheckShown(String outcome, String command, String answer, String because, Instant at) {

        public static final String PASSED = "passed";
        public static final String FAILED = "failed";
        public static final String MET = "met";
        public static final String NOT_CHECKED = "not-checked";
        public static final String PUT_BACK = "put-back";
    }

    public record CheckedStep(String title, List<String> projects, Step step) {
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

    public record WaitsOnShown(String party, String name, Instant since, boolean stale) {
    }

    public record Ongoing(String task, String key, String title, String kind, List<String> projects, String state, String doing, String draft,
            String comingBack, Instant limitResetsAt, Instant stoppedOnAnErrorAt, WaitsOnShown waitsOn) {
    }

    public record OngoingPlan(String key, String title, String project, int total, List<StageCount> stages, List<PlanSlice> slices, NextSlice next,
            WaitsOnShown waitsOn) {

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

    public record StandingStill(String task, String key, String title, String kind, List<String> projects, String state, String doing,
            String comingBack, String note, String notLanded, String draft, Instant limitResetsAt, Instant stoppedOnAnErrorAt, WaitsOnShown waitsOn) {
    }

    public record OutsideWait(String task, String key, String title, String kind, List<String> projects, String slice, String why,
            WaitsOnShown waitsOn) {
    }

    public record ResearchDone(String task, String key, String title, List<String> projects, String nextStep, WaitsOnShown waitsOn) {
    }

    public record Landed(String task, String title, String kind, List<String> projects, Instant landedAt, String draft, String outcome) {
    }

    public record Charted(String task, String title, String kind, List<String> projects, String waiting, WaitsOnShown waitsOn) {
    }
}
