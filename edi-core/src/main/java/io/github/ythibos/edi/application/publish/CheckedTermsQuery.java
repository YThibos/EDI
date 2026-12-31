package io.github.ythibos.edi.application.publish;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.application.publish.CheckedTerms.CheckedProject;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.project.ProjectName;

@Service
public class CheckedTermsQuery {

    private final ProjectRegistry registry;
    private final DenyLists denyLists;

    public CheckedTermsQuery(ProjectRegistry registry, DenyLists denyLists) {
        this.registry = registry;
        this.denyLists = denyLists;
    }

    public CheckedTerms current() {
        return new CheckedTerms(registry.entries().stream().map(this::checked).toList());
    }

    private CheckedProject checked(ProjectEntry entry) {
        ProjectName project = entry.project().name();
        try {
            return CheckedProject.against(project, denyLists.checkedFor(entry).terms().size());
        } catch (Refusal refused) {
            return CheckedProject.refused(project, refused.getMessage());
        }
    }
}
