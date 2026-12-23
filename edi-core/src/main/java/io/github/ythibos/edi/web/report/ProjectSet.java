package io.github.ythibos.edi.web.report;

import java.util.List;

import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.Task;

record ProjectSet(List<String> names) {

    static final String FLEET = "Fleet";
    private static final String JOINER = " + ";

    ProjectSet {
        names = names.stream().map(Glyphs::safe).toList();
    }

    static ProjectSet of(Task task) {
        return new ProjectSet(task.intake().projects().stream().map(ProjectName::value).toList());
    }

    static ProjectSet of(List<Task> tasks) {
        return new ProjectSet(tasks.stream().flatMap(task -> task.intake().projects().stream()).map(ProjectName::value).distinct().toList());
    }

    String title() {
        return names.isEmpty() ? FLEET : String.join(JOINER, names);
    }
}
