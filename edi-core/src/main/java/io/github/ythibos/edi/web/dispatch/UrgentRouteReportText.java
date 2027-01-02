package io.github.ythibos.edi.web.dispatch;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.dispatch.UrgentRouteReport;
import io.github.ythibos.edi.web.text.TextPresenter;

@Component
class UrgentRouteReportText implements TextPresenter<UrgentRouteReport> {

    @Override
    public Class<UrgentRouteReport> presents() {
        return UrgentRouteReport.class;
    }

    @Override
    public String text(UrgentRouteReport report) {
        return report.named() ? "" : "The dispatch rules name no route for urgent work, so an urgent item runs on the model any other item would;"
                + " add an urgent entry with its use and its why to " + report.rules() + ".\n";
    }
}
