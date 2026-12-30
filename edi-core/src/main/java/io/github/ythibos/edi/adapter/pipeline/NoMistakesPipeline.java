package io.github.ythibos.edi.adapter.pipeline;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.adapter.process.Program;
import io.github.ythibos.edi.adapter.process.ProgramCall;
import io.github.ythibos.edi.application.port.Pipeline.ValidatedBranch;
import io.github.ythibos.edi.application.port.Pipeline;
import io.github.ythibos.edi.domain.delivery.PipelineFinding;
import io.github.ythibos.edi.domain.delivery.PipelineReview;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.validation.PipelineRun;
import io.github.ythibos.edi.domain.worker.TokenUsage;
import tools.jackson.databind.json.JsonMapper;

@Component
public class NoMistakesPipeline implements Pipeline {

    private static final String STATE_DATABASE = "state.sqlite";
    private static final String GLOBAL_CONFIGURATION = "config.yaml";

    private final ExternalPrograms programs;
    private final JsonMapper json;
    private final String executable;
    private final Path home;
    private final Path stateDatabase;
    private final Path globalConfiguration;
    private final EdiHome ediHome;

    public NoMistakesPipeline(ExternalPrograms programs, JsonMapper json, @Value("${edi.pipeline.no-mistakes:}") String executable,
            @Value("${edi.pipeline.home:${user.home}/.no-mistakes}") Path home, EdiHome ediHome) {
        this.programs = programs;
        this.ediHome = ediHome;
        this.json = json;
        this.executable = executable;
        this.home = home;
        this.stateDatabase = home.resolve(STATE_DATABASE);
        this.globalConfiguration = home.resolve(GLOBAL_CONFIGURATION);
    }

    @Override
    public Optional<PipelineRun> latestRunOf(ValidatedBranch branch) {
        return PipelineRuns.latestRecordedIn(stateDatabase, branch)
                .flatMap(run -> AxiStatus.currentRunIn(statusOf(run), branch.branch().toString()))
                .map(this::withItsChecksVerdict);
    }

    @Override
    public Optional<TokenUsage> tokensSpentOn(ValidatedBranch branch) {
        return PipelineSpend.recordedIn(stateDatabase, branch);
    }

    @Override
    public Optional<PipelineReview> reviewOf(ValidatedBranch branch) {
        return PipelineReviews.recordedIn(stateDatabase, branch, json);
    }

    @Override
    public Optional<List<PipelineFinding>> reviewFindingsAt(ValidatedBranch branch, String head) {
        return PipelineReviews.findingsAt(stateDatabase, branch, head, json);
    }

    @Override
    public synchronized void runAgentOn(Route route) {
        AgentArguments.routeClaudeCodeIn(globalConfiguration, route, PipelineAgentSettings.settingsWrittenFor(ediHome, json));
    }

    @Override
    public synchronized void keyCommitsPushedTo(String remoteUrl) {
        CommitKeys.keyCommitsPushedTo(globalConfiguration, remoteUrl);
    }

    private String statusOf(String run) {
        return programs.run(ProgramCall.of(Program.NO_MISTAKES, executable, home, List.of("axi", "status", "--run", run))).outputOfSuccess();
    }

    private PipelineRun withItsChecksVerdict(PipelineRun run) {
        return run.withChecksPassed(PassedChecks.recordedIn(stateDatabase, run.id()));
    }
}
