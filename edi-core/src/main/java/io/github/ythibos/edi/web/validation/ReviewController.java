package io.github.ythibos.edi.web.validation;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.validation.ReportReview;
import io.github.ythibos.edi.web.Confirmation;
import io.github.ythibos.edi.web.access.Caller;
import io.github.ythibos.edi.web.access.NotPermitted;

@RestController
class ReviewController {

    private final ReportReview reports;

    ReviewController(ReportReview reports) {
        this.reports = reports;
    }

    @PostMapping("/api/reviews/report")
    Confirmation report(@RequestBody ReviewReportRequest request, Caller caller) {
        if (!(caller instanceof Caller.ReviewerCaller reviewer)) {
            throw new NotPermitted("edi review report is a reviewer's or an end-to-end session's: it runs under the token I give it at its launch.");
        }
        return new Confirmation.ReviewReported(reports.report(reviewer.validation(), request.findings()));
    }
}
