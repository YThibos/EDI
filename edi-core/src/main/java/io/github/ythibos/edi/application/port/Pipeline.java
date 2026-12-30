package io.github.ythibos.edi.application.port;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.domain.branch.BranchName;
import io.github.ythibos.edi.domain.delivery.PipelineFinding;
import io.github.ythibos.edi.domain.delivery.PipelineReview;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.validation.PipelineRun;
import io.github.ythibos.edi.domain.worker.TokenUsage;

public interface Pipeline {

    Optional<PipelineRun> latestRunOf(ValidatedBranch branch);

    Optional<TokenUsage> tokensSpentOn(ValidatedBranch branch);

    Optional<PipelineReview> reviewOf(ValidatedBranch branch);

    Optional<List<PipelineFinding>> reviewFindingsAt(ValidatedBranch branch, String head);

    void runAgentOn(Route route);

    void keyCommitsPushedTo(String remoteUrl);

    record ValidatedBranch(Path copy, Path projectClone, BranchName branch) {
    }
}
