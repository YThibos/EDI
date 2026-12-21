package io.github.ythibos.edi.domain.guard;

import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.TaskId;

public sealed interface ChangedPlace {

    String inWords();

    record ProjectFolder(ProjectName project) implements ChangedPlace {

        @Override
        public String inWords() {
            return "the project " + project;
        }
    }

    record IsolatedCopy(ProjectName project, TaskId task) implements ChangedPlace {

        @Override
        public String inWords() {
            return "the isolated copy of " + task;
        }
    }
}
