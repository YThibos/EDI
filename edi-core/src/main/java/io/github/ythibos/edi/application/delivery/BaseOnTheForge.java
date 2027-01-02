package io.github.ythibos.edi.application.delivery;

import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.BaseBranch;

@Component
public class BaseOnTheForge {

    private static final String ORIGIN = "origin";

    private final ProjectOrigins origins;
    private final Git git;

    public BaseOnTheForge(ProjectOrigins origins, Git git) {
        this.origins = origins;
        this.git = git;
    }

    public String fetchedFor(ProjectEntry project, BaseBranch base) {
        String forge = git.pushUrlOf(project.projectClone(), ORIGIN);
        project.requireForge().requirePublicationAt(forge);
        origins.fetch(project);
        return Stream.of(base, project.requireBase())
                .filter(branch -> git.headPublishedAt(project.projectClone(), forge, branch.name()).isPresent())
                .findFirst()
                .map(held -> ORIGIN + "/" + held)
                .orElseThrow(() -> new Refusal(Rule.OUTGOING_CLEAN, "The forge holds neither " + base + " nor the base of " + project.project().name()
                        + ", so I cannot tell what a push would add to it, and push nothing."));
    }
}
