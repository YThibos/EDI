package io.github.ythibos.edi.application.port;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.RecordedSource;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.worker.ErrorStop;
import io.github.ythibos.edi.domain.worker.Keystroke;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.LimitStop;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.PaneState;
import io.github.ythibos.edi.domain.worker.PermissionMode;
import io.github.ythibos.edi.domain.worker.TokenUsage;
import io.github.ythibos.edi.domain.worker.WindowCheck;
import io.github.ythibos.edi.domain.worker.WorkerWindow;

public interface WorkerRuntime {

    String socket();

    void requireReady(Login login);

    WorkerWindow launch(Launch launch);

    WindowCheck check(WorkerWindow window);

    default boolean isRunning(WorkerWindow window) {
        return check(window).isOpen();
    }

    PaneReading peek(WorkerWindow window);

    List<String> mirror(WorkerWindow window);

    void press(WorkerWindow window, Keystroke keystroke);

    void close(WorkerWindow window);

    boolean hasATranscriptOf(UUID session, Login login);

    Optional<LoginMismatch> loginMismatchOf(String transcript, Login login);

    Path credentialsOf(Login login);

    Optional<LimitStop> usageLimitStopIn(String transcript, Instant since);

    Optional<Instant> contextLimitStopIn(String transcript, Instant since);

    Optional<Instant> missedStopIn(String transcript, Instant since);

    Optional<ErrorStop> errorStopIn(String transcript, Instant since);

    Optional<Instant> lastWrittenIn(String transcript);

    TokenUsage tokensSpentIn(String transcript, Instant since);

    RecordedSource sourceRecordedOf(String transcript, PromptId prompt, String text);

    RecordedSource sourceRecordedOfTheMessage(String transcript, PromptId prompt, String text, Instant sentAt);

    Optional<List<String>> scheduledPromptsIn(String transcript);

    Optional<String> transcriptOnTheDefaultLoginOf(UUID session);

    record Launch(
            TaskId task,
            LaunchKind kind,
            UUID session,
            Route route,
            Login login,
            Path worktree,
            Path projectClone,
            Path taskDirectory,
            Path stateDirectory,
            Map<String, String> environment,
            List<String> disallowedTools,
            PermissionMode permissionMode,
            String firstPrompt) {

        public Launch {
            Objects.requireNonNull(task, "A launch is for a task.");
            Objects.requireNonNull(kind, () -> task + " is launched by a dispatch, a resume, a fresh start, a review or an end-to-end run.");
            Objects.requireNonNull(session, () -> task + " is launched with the session id chosen for it.");
            Objects.requireNonNull(route, () -> task + " is launched with an explicit model and effort.");
            Objects.requireNonNull(login, () -> task + " is launched on a named Claude login.");
            Objects.requireNonNull(worktree, () -> task + " is launched in its isolated copy or its validation's pinned worktree.");
            Objects.requireNonNull(projectClone, () -> task + " is launched in a worktree of a known clone.");
            environment = Map.copyOf(environment);
            disallowedTools = List.copyOf(disallowedTools);
            Objects.requireNonNull(permissionMode, () -> task + " is launched with a named permission mode.");
            Objects.requireNonNull(firstPrompt, () -> task + " is launched with its first prompt.");
        }

        public boolean resumesTheSession() {
            return kind == LaunchKind.RESUME;
        }

        public String sessionName() {
            return kind.judgesAValidation() ? task.value() + "-" + kind.word() : task.value();
        }
    }

    record Login(LoginName name, Path configDirectory) {

        public Login {
            Objects.requireNonNull(name, "A Claude login has a name.");
        }

        public boolean keepsClaudeCodesOwnDirectory() {
            return configDirectory == null;
        }
    }

    record LoginMismatch(Path ranIn, Path shouldHaveRunIn) {

        public LoginMismatch {
            Objects.requireNonNull(ranIn, "A login mismatch names the directory the session ran in.");
            Objects.requireNonNull(shouldHaveRunIn, "A login mismatch names the directory of the recorded login.");
        }
    }

    record PaneReading(PaneState state, List<String> lines, Optional<String> directoryToTrust) {

        public PaneReading {
            Objects.requireNonNull(state, "A pane reading classifies the pane.");
            lines = List.copyOf(lines);
            Objects.requireNonNull(directoryToTrust, "A pane reading says which directory a trust question names, if the pane asks one.");
        }
    }
}
