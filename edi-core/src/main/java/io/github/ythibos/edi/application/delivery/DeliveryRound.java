package io.github.ythibos.edi.application.delivery;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.supervision.NoticeUrgentWorkOnASmallerModel;
import io.github.ythibos.edi.application.validation.ChecksStage;

@Component
public class DeliveryRound {

    private static final Logger LOG = LoggerFactory.getLogger(DeliveryRound.class);

    private final FollowMerges merges;
    private final ChecksStage checks;
    private final JudgeStepsByTheirFacts facts;
    private final RetireFinishedWork finishedWork;
    private final NoticeUrgentWorkOnASmallerModel urgentWork;

    public DeliveryRound(FollowMerges merges, ChecksStage checks, JudgeStepsByTheirFacts facts, RetireFinishedWork finishedWork,
            NoticeUrgentWorkOnASmallerModel urgentWork) {
        this.merges = merges;
        this.checks = checks;
        this.facts = facts;
        this.finishedWork = finishedWork;
        this.urgentWork = urgentWork;
    }

    @Scheduled(fixedDelayString = "${edi.delivery.drafts:PT10M}", initialDelayString = "${edi.delivery.drafts:PT10M}")
    public void watchTheDrafts() {
        attempt("watch the open drafts", merges::watchTheOpenDrafts);
        attempt("read the checks of the published requests", checks::readThePublishedRequests);
        attempt("finish merges that waited for their clone", merges::finishEarlierMerges);
        attempt("judge the open steps after a merge by their facts", facts::judgeEveryOpenStep);
        attempt("raise the follow-up decisions held back", merges::raiseTheFollowUpsHeldBack);
        attempt("retire the finished work", finishedWork::retire);
        attempt("notice urgent work on a smaller model", urgentWork::notice);
    }

    private static void attempt(String part, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException failed) {
            LOG.warn("The delivery round could not {}: {}", part, failed.getMessage());
        }
    }
}
