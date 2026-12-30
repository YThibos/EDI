package io.github.ythibos.edi.application.supervision;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.health.CoreMeters;
import io.github.ythibos.edi.application.decision.CloseDecisionRounds;
import io.github.ythibos.edi.application.dispatch.LaunchDeferredDispatches;
import io.github.ythibos.edi.application.plan.DispatchEligibleSlices;
import io.github.ythibos.edi.application.presence.FollowThePresence;
import io.github.ythibos.edi.application.presence.NoticeTheUnreadableCalendar;
import io.github.ythibos.edi.application.rule.TakeInSpooledFirings;
import io.github.ythibos.edi.application.tracker.TicketProposals;
import io.github.ythibos.edi.application.validation.PublishStage;
import io.github.ythibos.edi.application.validation.ReviewerLaunches;
import io.github.ythibos.edi.application.validation.SuperviseReviewers;
import io.github.ythibos.edi.application.validation.ValidationQueue;
import io.github.ythibos.edi.application.worker.CheckMechanicalChange;
import io.github.ythibos.edi.application.worker.NoticeFullContexts;
import io.github.ythibos.edi.application.worker.NoticeHeavyRunsAtOnce;
import io.github.ythibos.edi.application.worker.NoticeMissedLaunches;
import io.github.ythibos.edi.application.worker.NoticeMissedStops;
import io.github.ythibos.edi.application.worker.NoticeOverdueSteers;
import io.github.ythibos.edi.application.worker.RaiseWorkersAtAStandstill;
import io.github.ythibos.edi.application.worker.RemindOfUnansweredQuestions;
import io.github.ythibos.edi.domain.worker.WorkerId;

@Component
public class SupervisionRound implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(SupervisionRound.class);

    private final NoticeOverdueSteers overdueSteers;
    private final NoticeMissedLaunches missedLaunches;
    private final LaunchDeferredDispatches deferredDispatches;
    private final DispatchEligibleSlices eligibleSlices;
    private final CheckMechanicalChange mechanicalChanges;
    private final ValidationQueue validations;
    private final PublishStage publishStage;
    private final SuperviseReviewers reviewers;
    private final ReviewerLaunches reviewerLaunches;
    private final NoticeFullContexts fullContexts;
    private final NoticeMissedStops missedStops;
    private final JudgeWorkers judgeWorkers;
    private final ResumeAfterUsageLimits usageLimits;
    private final NoticeDueHolds dueHolds;
    private final TicketProposals ticketProposals;
    private final FollowThePresence presence;
    private final NoticeTheUnreadableCalendar unreadableCalendar;
    private final NoticeHeavyRunsAtOnce heavyRuns;
    private final RaiseWorkersAtAStandstill standstills;
    private final RemindOfUnansweredQuestions unansweredQuestions;
    private final CloseDecisionRounds decisionRounds;
    private final TakeInSpooledFirings spooledFirings;
    private final CoreMeters meters;
    private final ExecutorService checks = Executors.newVirtualThreadPerTaskExecutor();
    private final Set<WorkerId> checking = ConcurrentHashMap.newKeySet();

    public SupervisionRound(NoticeOverdueSteers overdueSteers, NoticeMissedLaunches missedLaunches,
            LaunchDeferredDispatches deferredDispatches, DispatchEligibleSlices eligibleSlices, CheckMechanicalChange mechanicalChanges,
            ValidationQueue validations, PublishStage publishStage, SuperviseReviewers reviewers, ReviewerLaunches reviewerLaunches, NoticeFullContexts fullContexts,
            NoticeMissedStops missedStops, JudgeWorkers judgeWorkers, ResumeAfterUsageLimits usageLimits,
            NoticeDueHolds dueHolds, TicketProposals ticketProposals,
            FollowThePresence presence, NoticeTheUnreadableCalendar unreadableCalendar, NoticeHeavyRunsAtOnce heavyRuns,
            RaiseWorkersAtAStandstill standstills, RemindOfUnansweredQuestions unansweredQuestions, CloseDecisionRounds decisionRounds, TakeInSpooledFirings spooledFirings,
            CoreMeters meters) {
        this.overdueSteers = overdueSteers;
        this.missedLaunches = missedLaunches;
        this.deferredDispatches = deferredDispatches;
        this.eligibleSlices = eligibleSlices;
        this.mechanicalChanges = mechanicalChanges;
        this.validations = validations;
        this.publishStage = publishStage;
        this.reviewers = reviewers;
        this.reviewerLaunches = reviewerLaunches;
        this.fullContexts = fullContexts;
        this.missedStops = missedStops;
        this.judgeWorkers = judgeWorkers;
        this.usageLimits = usageLimits;
        this.dueHolds = dueHolds;
        this.ticketProposals = ticketProposals;
        this.presence = presence;
        this.unreadableCalendar = unreadableCalendar;
        this.heavyRuns = heavyRuns;
        this.standstills = standstills;
        this.unansweredQuestions = unansweredQuestions;
        this.decisionRounds = decisionRounds;
        this.spooledFirings = spooledFirings;
        this.meters = meters;
    }

    @Scheduled(fixedDelayString = "${edi.supervision.round:PT30S}", initialDelayString = "${edi.supervision.round:PT30S}")
    public void run() {
        meters.supervisionRound(this::everyPart);
    }

    @Override
    public void close() {
        checks.shutdownNow();
    }

    private void everyPart() {
        attempt("notice overdue steers", overdueSteers::notice);
        attempt("notice missed launches", missedLaunches::notice);
        attempt("notice workers whose context is full", fullContexts::notice);
        attempt("wake workers whose stop was missed", missedStops::notice);
        attempt("judge the workers", judgeWorkers::judge);
        attempt("raise the workers at a standstill", standstills::raise);
        attempt("raise unanswered worker questions again", unansweredQuestions::remind);
        attempt("close the round of decisions that is due", decisionRounds::closeTheDueRound);
        attempt("resume a worker after its usage limit", usageLimits::resumeTheNextOneDue);
        attempt("notice holds whose date arrived", dueHolds::notice);
        attempt("launch deferred dispatches", deferredDispatches::launchWhereThereIsRoom);
        attempt("dispatch the eligible slices of the plans", eligibleSlices::dispatchWhereThePlansHaveRoom);
        attempt("check mechanical changes", this::startTheMechanicalChecks);
        attempt("resume the validations a stop cut short", validations::resumeTheUnfinished);
        attempt("publish the validated heads", publishStage::publishTheValidatedHeads);
        attempt("end the shadow validations left under way", reviewers::endTheShadowsLeftUnderWay);
        attempt("supervise the reviewers", reviewers::supervise);
        attempt("launch the next reviewer in turn", reviewerLaunches::launchTheNextInTurn);
        attempt("settle the tickets the captain chose", ticketProposals::settleEveryAnswered);
        attempt("follow the captain's presence", presence::follow);
        attempt("tell the captain the calendar cannot be read", unreadableCalendar::notice);
        attempt("notice heavy runs at once", heavyRuns::notice);
        attempt("take in the rule firings spooled while the core was out of reach", spooledFirings::takeIn);
    }

    private static void attempt(String part, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException failed) {
            LOG.warn("The supervision round could not {}: {}", part, failed.getMessage());
        }
    }

    private void startTheMechanicalChecks() {
        mechanicalChanges.awaitingTheirCheck().stream().filter(checking::add).forEach(this::checkInTheBackground);
    }

    private void checkInTheBackground(WorkerId worker) {
        checks.submit(() -> {
            try {
                mechanicalChanges.check(worker);
            } catch (RuntimeException failed) {
                LOG.warn("The mechanical check of {} could not finish: {}", worker, failed.getMessage());
            } finally {
                checking.remove(worker);
            }
        });
    }
}
