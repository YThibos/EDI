package io.github.ythibos.edi.application.publish;

import java.util.List;

import io.github.ythibos.edi.domain.project.ProjectName;

public record CheckedTerms(List<CheckedProject> projects) {

    public CheckedTerms {
        projects = List.copyOf(projects);
    }

    public record CheckedProject(ProjectName project, int terms, String refusal) {

        static CheckedProject against(ProjectName project, int terms) {
            return new CheckedProject(project, terms, null);
        }

        static CheckedProject refused(ProjectName project, String refusal) {
            return new CheckedProject(project, 0, refusal);
        }
    }
}
