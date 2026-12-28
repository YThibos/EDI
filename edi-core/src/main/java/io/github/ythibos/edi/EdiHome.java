package io.github.ythibos.edi;

import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.primary.PrimaryOutputStyle;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.worker.WorkerId;

@Component
public final class EdiHome {

    private final Path root;

    public EdiHome(@Value("${edi.home}") Path root) {
        this.root = root;
    }

    public Path root() {
        return root;
    }

    public Path store() {
        return root.resolve("data").resolve("edi.db");
    }

    public Path corePortFile() {
        return root.resolve("state").resolve("core.port");
    }

    public Path coreTokenFile() {
        return root.resolve("state").resolve("core.token");
    }

    public Path primaryLaunchKeyFile() {
        return root.resolve("state").resolve("primary-launch.key");
    }

    public Path primaryLaunchHandOverFile() {
        return root.resolve("state").resolve("primary-launch.handover");
    }

    public Path spooledRuleFirings() {
        return root.resolve("state").resolve("rules-fired.jsonl");
    }

    public Path corePidFile() {
        return root.resolve("state").resolve("core.pid");
    }

    public Path pipelineAgentSettings() {
        return root.resolve("state").resolve("pipeline").resolve("settings.json");
    }

    public Path primaryState() {
        return root.resolve("state").resolve("primary");
    }

    public Path primaryOutputStyle() {
        return root.resolve(".claude").resolve("output-styles").resolve(PrimaryOutputStyle.FILE_NAME);
    }

    public Path visorState() {
        return root.resolve("state").resolve("visor");
    }

    public Path fleetLedger() {
        return root.resolve("state").resolve("fleet-ledger.jsonl");
    }

    public Path projectRegistry() {
        return root.resolve("config").resolve("projects.yaml");
    }

    public Path publishDenyList() {
        return root.resolve("config").resolve("publish-denylist");
    }

    public Path machineProfile() {
        return root.resolve("config").resolve("machine.yaml");
    }

    public Path speech() {
        return root.resolve("speech");
    }

    public Path speechSocket() {
        return root.resolve("state").resolve("speech.socket");
    }

    public Path speechLog() {
        return root.resolve("state").resolve("logs").resolve("speech.log");
    }

    public Path dispatchRules() {
        return root.resolve("config").resolve("dispatch-rules.json");
    }

    public Path personalConfiguration() {
        return root.resolve("config").resolve("personal.yaml");
    }

    public Path craftRules() {
        return memory().resolve("craft-rules.md");
    }

    public Path memory() {
        return root.resolve("memory");
    }

    public Path worktrees() {
        return root.resolve("worktrees");
    }

    public Path worktreeOf(ProjectName project, TaskId task) {
        return worktrees().resolve(project.value()).resolve(task.value());
    }

    public Path taskDirectory(TaskId task) {
        return root.resolve("data").resolve("tasks").resolve(task.value());
    }

    public Path validationDirectory(TaskId task, ValidationId validation) {
        return taskDirectory(task).resolve("validations").resolve(String.valueOf(validation.value()));
    }

    public Path pinnedWorktreeOf(ValidationId validation) {
        return root.resolve("validations").resolve(String.valueOf(validation.value()));
    }

    public Path workerState(WorkerId worker) {
        return root.resolve("state").resolve("workers").resolve(worker.task().value() + "-" + worker.incarnation());
    }

    public Path reviewerState(ValidationId validation) {
        return root.resolve("state").resolve("reviewers").resolve(String.valueOf(validation.value()));
    }
}
