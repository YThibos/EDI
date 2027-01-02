package io.github.ythibos.edi.web.delivery;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.delivery.Issue;
import io.github.ythibos.edi.web.text.TextPresenter;

@Component
class IssueText implements TextPresenter<Issue> {

    private final RemarksText remarks;

    IssueText(RemarksText remarks) {
        this.remarks = remarks;
    }

    @Override
    public Class<Issue> presents() {
        return Issue.class;
    }

    @Override
    public String text(Issue issue) {
        return issue.title() + "\n"
                + issue.url() + "\n"
                + "State: " + issue.state() + ", opened by " + issue.author() + "\n"
                + (issue.labels().isEmpty() ? "" : "Labels: " + String.join(", ", issue.labels()) + "\n")
                + RemarksText.description(issue.description()) + "\n"
                + remarks.of(issue.remarks());
    }
}
