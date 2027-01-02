package io.github.ythibos.edi.application.delivery;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersClones;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;

@Component
public class ProjectOrigins {

    private final Git git;
    private final WorkersClones clones;
    private final WorkersRoot workersRoot;

    public ProjectOrigins(Git git, WorkersClones clones, WorkersRoot workersRoot) {
        this.git = git;
        this.clones = clones;
        this.workersRoot = workersRoot;
    }

    public void fetch(ProjectEntry project) {
        git.fetchOrigin(project.projectClone());
        shareWithTheCopiesOf(project);
    }

    public void shareWithTheCopiesOf(ProjectEntry project) {
        clones.bringUpToDate(workersRoot.objectsOf(project.project().name()), project.projectClone());
    }
}
