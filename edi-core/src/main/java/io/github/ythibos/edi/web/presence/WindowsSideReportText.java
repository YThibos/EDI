package io.github.ythibos.edi.web.presence;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.presence.WindowsSideReport;
import io.github.ythibos.edi.web.text.TextPresenter;

@Component
class WindowsSideReportText implements TextPresenter<WindowsSideReport> {

    @Override
    public Class<WindowsSideReport> presents() {
        return WindowsSideReport.class;
    }

    @Override
    public String text(WindowsSideReport report) {
        return report.missingPowershell().map(missing -> missing + "\n").orElse("");
    }
}
