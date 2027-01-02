package io.github.ythibos.edi.web.delivery;

import java.util.List;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.delivery.CheckOnTheHead;
import io.github.ythibos.edi.domain.delivery.MergeRequestReading;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.web.text.Table;
import io.github.ythibos.edi.web.text.TextPresenter;
import io.github.ythibos.edi.web.text.Words;

@Component
class MergeRequestReadingText implements TextPresenter<MergeRequestReading> {

    private static final String INDENT = "  ";

    private final RemarksText remarks;

    MergeRequestReadingText(RemarksText remarks) {
        this.remarks = remarks;
    }

    @Override
    public Class<MergeRequestReading> presents() {
        return MergeRequestReading.class;
    }

    @Override
    public String text(MergeRequestReading reading) {
        MergeRequestView request = reading.request();
        return reading.text().title() + "\n"
                + request.address() + "\n"
                + "State: " + stateOf(request) + ", opened by " + reading.author() + "\n"
                + "From " + request.sourceBranch() + " at " + request.headCommit() + " into " + request.targetBranch() + "\n"
                + (request.labels().isEmpty() ? "" : "Labels: " + String.join(", ", request.labels()) + "\n")
                + RemarksText.description(reading.text().description()) + "\n"
                + checks(reading.checks()) + "\n"
                + remarks.of(reading.remarks());
    }

    private static String stateOf(MergeRequestView request) {
        return request.draft() ? request.state().word() + ", a draft" : request.state().word();
    }

    private static String checks(List<CheckOnTheHead> checks) {
        Table table = new Table(INDENT).line(Words.counted("Checks on its head", checks.size()));
        checks.forEach(check -> table.row(check.outcome(), check.name(), check.link()));
        return table.text();
    }
}
