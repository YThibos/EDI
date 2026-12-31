package io.github.ythibos.edi.web.publish;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.publish.CheckedTerms;
import io.github.ythibos.edi.application.publish.CheckedTerms.CheckedProject;
import io.github.ythibos.edi.web.text.Table;
import io.github.ythibos.edi.web.text.TextPresenter;

@Component
class CheckedTermsText implements TextPresenter<CheckedTerms> {

    private static final String NO_PROJECT = "No project is registered, so no push is checked against a deny-list.\n";

    @Override
    public Class<CheckedTerms> presents() {
        return CheckedTerms.class;
    }

    @Override
    public String text(CheckedTerms checked) {
        if (checked.projects().isEmpty()) {
            return NO_PROJECT;
        }
        Table projects = new Table("  ").line("Deny-list terms each project's pushes are checked against:");
        checked.projects().forEach(project -> projects.row(project.project().value(), termsOf(project)));
        return projects.text();
    }

    private static String termsOf(CheckedProject project) {
        if (project.refusal() != null) {
            return "every push refused: " + project.refusal();
        }
        return project.terms() + (project.terms() == 1 ? " term" : " terms");
    }
}
