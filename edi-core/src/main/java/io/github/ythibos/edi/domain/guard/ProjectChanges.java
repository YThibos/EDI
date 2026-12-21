package io.github.ythibos.edi.domain.guard;

import java.util.Collection;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.rule.Rule;

public final class ProjectChanges {

    private ProjectChanges() {
    }

    public static GuardRefusal refusalFor(Collection<ProjectName> changed) {
        return new GuardRefusal(Rule.PRIMARY_PROJECT_CHANGE, "a change to " + projectsNamed(changed),
                "the primary changes no project itself, so dispatch a worker for it; only when the captain said in so many words, in this session,"
                + " that the primary does the task itself, record that on the open task with edi captain said --task <task> --for do-it-yourself"
                + " --message <n>.");
    }

    private static String projectsNamed(Collection<ProjectName> changed) {
        String names = changed.stream().map(ProjectName::toString).sorted().collect(Collectors.joining(" and "));
        return (changed.size() == 1 ? "the project " : "the projects ") + names;
    }
}
