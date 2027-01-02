package io.github.ythibos.edi.web.worker;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.worker.WorkersBrowserReport;
import io.github.ythibos.edi.web.text.TextPresenter;

@Component
class WorkersBrowserReportText implements TextPresenter<WorkersBrowserReport> {

    @Override
    public Class<WorkersBrowserReport> presents() {
        return WorkersBrowserReport.class;
    }

    @Override
    public String text(WorkersBrowserReport report) {
        return report.whyNoneStarts().map(reason -> reason + "\n").orElse("");
    }
}
