package io.github.ythibos.edi.application.delivery;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.validation.ChecksStage;

@Component
public class DeliveryRound {

    private static final Logger LOG = LoggerFactory.getLogger(DeliveryRound.class);

    private final ObservePipelines pipelines;
    private final FollowMerges merges;
    private final ChecksStage checks;
    private final RetireFinishedWork finishedWork;

    public DeliveryRound(ObservePipelines pipelines, FollowMerges merges, ChecksStage checks, RetireFinishedWork finishedWork) {
        this.pipelines = pipelines;
        this.merges = merges;
        this.checks = checks;
        this.finishedWork = finishedWork;
    }

    @Scheduled(fixedDelayString = "${edi.delivery.pipelines:PT60S}", initialDelayString = "${edi.delivery.pipelines:PT60S}")
    public void watchThePipelines() {
        attempt("watch the pipelines", pipelines::observe);
    }

    @Scheduled(fixedDelayString = "${edi.delivery.drafts:PT10M}", initialDelayString = "${edi.delivery.drafts:PT10M}")
    public void watchTheDrafts() {
        attempt("watch the open drafts", merges::watchTheOpenDrafts);
        attempt("read the checks of the published requests", checks::readThePublishedRequests);
        attempt("finish merges that waited for their clone", merges::finishEarlierMerges);
        attempt("raise the follow-up decisions held back", merges::raiseTheFollowUpsHeldBack);
        attempt("retire the finished work", finishedWork::retire);
    }

    private static void attempt(String part, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException failed) {
            LOG.warn("The delivery round could not {}: {}", part, failed.getMessage());
        }
    }
}
