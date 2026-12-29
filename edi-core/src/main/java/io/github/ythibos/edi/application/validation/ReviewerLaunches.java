package io.github.ythibos.edi.application.validation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.home.DispatchRulesFile;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.home.WorkerSettings;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.machine.MachineBoot;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.ReviewerStore;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.adapter.store.WorkerStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.WorkerRuntime;
import io.github.ythibos.edi.application.port.WorkerRuntime.Launch;
import io.github.ythibos.edi.application.port.WorkerRuntime.Login;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.application.worker.WorkerTokens;
import io.github.ythibos.edi.application.worker.WorkerTokens.IssuedToken;
import io.github.ythibos.edi.domain.OperationalText;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.ReviewerLaunched;
import io.github.ythibos.edi.domain.validation.KeyedFinding;
import io.github.ythibos.edi.domain.validation.ReviewBrief;
import io.github.ythibos.edi.domain.validation.ReviewHistory;
import io.github.ythibos.edi.domain.validation.ReviewRules;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.worker.LaunchKind;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerWindow;

@Service
public class ReviewerLaunches {

    private static final Logger LOG = LoggerFactory.getLogger(ReviewerLaunches.class);
    private static final String BRIEF_FILE = "review.md";

    private final ValidationStore validations;
    private final ReviewerStore reviewers;
    private final WorkerStore workers;
    private final WorkerContext context;
    private final PinnedWorktrees worktrees;
    private final EndReview endReview;
    private final MachineProfile machine;
    private final DispatchRulesFile rulesFile;
    private final WorkerTokens tokens;
    private final WorkerRuntime runtime;
    private final Git git;
    private final ReviewScopes reviewScopes;
    private final EdiHome home;
    private final WorkersRoot workersRoot;
    private final MachineBoot boot;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public ReviewerLaunches(ValidationStore validations, ReviewerStore reviewers, WorkerStore workers, WorkerContext context, PinnedWorktrees worktrees,
            EndReview endReview, MachineProfile machine, DispatchRulesFile rulesFile, WorkerTokens tokens, WorkerRuntime runtime, Git git,
            ReviewScopes reviewScopes, EdiHome home, WorkersRoot workersRoot, MachineBoot boot, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.validations = validations;
        this.reviewers = reviewers;
        this.workers = workers;
        this.context = context;
        this.worktrees = worktrees;
        this.endReview = endReview;
        this.machine = machine;
        this.rulesFile = rulesFile;
        this.tokens = tokens;
        this.runtime = runtime;
        this.git = git;
        this.reviewScopes = reviewScopes;
        this.home = home;
        this.workersRoot = workersRoot;
        this.boot = boot;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public synchronized Optional<Reviewer> launchTheNextInTurn() {
        if (aReviewerIsReviewing() || aWorkerStandsOnTheUsageLimit()) {
            return Optional.empty();
        }
        return nextAwaitingItsReviewer().flatMap(this::launchedOrRefused);
    }

    private boolean aReviewerIsReviewing() {
        return !transaction.execute(_ -> reviewers.reviewing()).isEmpty();
    }

    private boolean aWorkerStandsOnTheUsageLimit() {
        Instant now = clock.now();
        return transaction.execute(_ -> workers.serving()).stream().map(Worker::limitPark)
                .anyMatch(park -> park != null && park.limit().holdsAt(now));
    }

    private Optional<Validation> nextAwaitingItsReviewer() {
        return transaction.execute(_ -> reviewers.awaitingTheirReviewer().stream().findFirst().map(validations::get));
    }

    private Optional<Reviewer> launchedOrRefused(Validation validation) {
        try {
            return Optional.of(launched(validation));
        } catch (RuntimeException refused) {
            LOG.warn("No reviewer could start for {}: {}", validation.id(), refused.getMessage());
            endReview.reviewCouldNotRun(validation.id(), refused.getMessage());
            return Optional.empty();
        }
    }

    private Reviewer launched(Validation validation) {
        ProjectEntry project = transaction.execute(_ -> context.of(validation.task())).project();
        Login login = machine.claudeLogins().named(project.login());
        runtime.requireReady(login);
        Path worktree = worktrees.pinnedAtTheHeadOf(validation);
        ReviewRules rules = rulesAtTheHeadOf(project.projectClone(), validation);
        Path brief = writtenBrief(validation, new ReviewBrief(validation, reviewScopes.pathsIn(worktree, validation), rules,
                answersToJudgeBefore(validation)));
        Path stateDirectory = home.reviewerState(validation.id());
        UUID session = UUID.randomUUID();
        return tokens.launchedWithATokenIn(stateDirectory, token -> {
            WorkerWindow window = runtime.launch(launchOf(validation, session, login, worktree, project, brief, stateDirectory, token));
            return transaction.execute(_ -> recorded(validation, Reviewer.launched(validation, session, login.name(), window, clock.now(), boot.current(),
                    rules), token));
        });
    }

    private ReviewRules rulesAtTheHeadOf(Path clone, Validation validation) {
        return git.lastCommitTouching(clone, validation.head(), ReviewRules.FILE)
                .map(commit -> ReviewRules.read(git.contentAt(clone, validation.head(), ReviewRules.FILE), commit))
                .orElse(ReviewRules.NONE);
    }

    private List<KeyedFinding> answersToJudgeBefore(Validation validation) {
        if (!validation.isOfRecord()) {
            return List.of();
        }
        return transaction.execute(_ -> ReviewHistory.before(validation.id(), validations.of(validation.task()))).answersToJudge();
    }

    private Path writtenBrief(Validation validation, ReviewBrief brief) {
        Path file = workersRoot.validationDirectory(validation.task(), validation.id()).resolve(BRIEF_FILE);
        try {
            Files.createDirectories(file.getParent());
            return Files.writeString(file, brief.text(), StandardCharsets.UTF_8);
        } catch (IOException unwritable) {
            throw new UncheckedIOException(unwritable);
        }
    }

    private Launch launchOf(Validation validation, UUID session, Login login, Path worktree, ProjectEntry project, Path brief, Path stateDirectory,
            IssuedToken token) {
        WorkerSettings settings = machine.workers();
        Map<String, String> environment = Map.of(
                "EDI_HOME", home.root().toString(),
                "EDI_ROLE", "reviewer",
                "EDI_TOKEN_FILE", token.file().toString());
        return new Launch(validation.task(), LaunchKind.REVIEW, session, pipelineRoute(settings), login, worktree, project.projectClone(),
                brief.getParent(), stateDirectory, environment, settings.disallowedTools(), settings.permissionMode(), firstPromptNaming(brief));
    }

    private Route pipelineRoute(WorkerSettings settings) {
        return rulesFile.validatedAgainst(settings.models()).pipelineAgent().route();
    }

    private static String firstPromptNaming(Path brief) {
        return OperationalText.marked("review waiting: read " + brief + " and follow it");
    }

    private Reviewer recorded(Validation validation, Reviewer launched, IssuedToken token) {
        reviewers.insert(launched, token.digest());
        events.record(new ReviewerLaunched(validation, launched), Actor.CORE, launched.launchedAt());
        return launched;
    }
}
