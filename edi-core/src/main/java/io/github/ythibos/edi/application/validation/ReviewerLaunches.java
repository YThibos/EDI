package io.github.ythibos.edi.application.validation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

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
import io.github.ythibos.edi.domain.guard.NothingToPublishWith;
import io.github.ythibos.edi.domain.validation.EndToEndBrief;
import io.github.ythibos.edi.domain.validation.KeyedFinding;
import io.github.ythibos.edi.domain.validation.ReviewBrief;
import io.github.ythibos.edi.domain.validation.ReviewHistory;
import io.github.ythibos.edi.domain.validation.ReviewRules;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerWindow;

@Service
public class ReviewerLaunches {

    private static final Logger LOG = LoggerFactory.getLogger(ReviewerLaunches.class);
    private static final String NO_LOGINS = "no-forge-logins";
    private static final Comparator<AwaitedReviewer> IN_TURN = Comparator
            .<AwaitedReviewer>comparingLong(awaited -> awaited.validation().id().value()).thenComparing(AwaitedReviewer::kind);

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
        return nextInTurn().flatMap(this::launchedOrRefused);
    }

    private boolean aReviewerIsReviewing() {
        return !transaction.execute(_ -> reviewers.reviewing()).isEmpty();
    }

    private boolean aWorkerStandsOnTheUsageLimit() {
        Instant now = clock.now();
        return transaction.execute(_ -> workers.serving()).stream().map(Worker::limitPark)
                .anyMatch(park -> park != null && park.limit().holdsAt(now));
    }

    private Optional<AwaitedReviewer> nextInTurn() {
        return transaction.execute(_ -> Stream.concat(awaitingAReader(), awaitingAnEndToEndSession()).min(IN_TURN));
    }

    private Stream<AwaitedReviewer> awaitingAReader() {
        return reviewers.awaitingTheirReviewer().stream().map(validations::get)
                .map(validation -> new AwaitedReviewer(validation, ReviewerKind.READER));
    }

    private Stream<AwaitedReviewer> awaitingAnEndToEndSession() {
        return validations.verifying().stream().map(validations::get)
                .filter(validation -> validation.verify().awaitsItsEndToEndSession())
                .filter(validation -> reviewers.latestOf(validation.id(), ReviewerKind.END_TO_END).isEmpty())
                .map(validation -> new AwaitedReviewer(validation, ReviewerKind.END_TO_END));
    }

    private Optional<Reviewer> launchedOrRefused(AwaitedReviewer awaited) {
        try {
            return Optional.of(launched(awaited));
        } catch (RuntimeException refused) {
            LOG.warn("No {} could start for {}: {}", awaited.kind().words(), awaited.validation().id(), refused.getMessage());
            endReview.couldNotRun(awaited.validation().id(), awaited.kind(), refused.getMessage());
            return Optional.empty();
        }
    }

    private Reviewer launched(AwaitedReviewer awaited) {
        Validation validation = awaited.validation();
        ProjectEntry project = transaction.execute(_ -> context.of(validation.task())).project();
        Login login = machine.claudeLogins().named(project.login());
        runtime.requireReady(login);
        Path worktree = worktrees.pinnedAtTheHeadOf(validation);
        ReviewRules rules = rulesFor(awaited, project.projectClone());
        Path brief = writtenBrief(awaited, briefFor(awaited, project.projectClone(), worktree, rules));
        Path stateDirectory = stateDirectoryOf(awaited);
        UUID session = UUID.randomUUID();
        return tokens.launchedWithATokenIn(stateDirectory, token -> {
            WorkerWindow window = runtime.launch(launchOf(awaited, session, login, worktree, project, brief, stateDirectory, token));
            return recorded(validation, Reviewer.launched(validation, awaited.kind(), session, login.name(), window, clock.now(), boot.current(),
                    rules), token);
        });
    }

    private ReviewRules rulesFor(AwaitedReviewer awaited, Path clone) {
        return switch (awaited.kind()) {
            case READER -> rulesAtTheHeadOf(clone, awaited.validation());
            case END_TO_END -> ReviewRules.NONE;
        };
    }

    private ReviewRules rulesAtTheHeadOf(Path clone, Validation validation) {
        return git.lastCommitTouching(clone, validation.head(), ReviewRules.FILE)
                .map(commit -> ReviewRules.read(git.contentAt(clone, validation.head(), ReviewRules.FILE), commit))
                .orElse(ReviewRules.NONE);
    }

    private String briefFor(AwaitedReviewer awaited, Path clone, Path worktree, ReviewRules rules) {
        return switch (awaited.kind()) {
            case READER -> reviewBrief(awaited.validation(), worktree, rules);
            case END_TO_END -> endToEndBrief(awaited.validation(), clone);
        };
    }

    private String reviewBrief(Validation validation, Path worktree, ReviewRules rules) {
        return new ReviewBrief(validation, reviewScopes.pathsIn(worktree, validation), rules, answersToJudgeBefore(validation)).text();
    }

    private String endToEndBrief(Validation validation, Path clone) {
        return new EndToEndBrief(validation, git.pathsChangedBetween(clone, validation.baseCommit(), validation.head()),
                answersToJudgeBefore(validation), directoryOf(validation).toString()).text();
    }

    private List<KeyedFinding> answersToJudgeBefore(Validation validation) {
        if (!validation.isOfRecord()) {
            return List.of();
        }
        return transaction.execute(_ -> ReviewHistory.before(validation.id(), validations.of(validation.task()))).answersToJudge();
    }

    private Path directoryOf(Validation validation) {
        return workersRoot.validationDirectory(validation.task(), validation.id());
    }

    private Path writtenBrief(AwaitedReviewer awaited, String brief) {
        Path file = directoryOf(awaited.validation()).resolve(awaited.kind().word() + ".md");
        try {
            Files.createDirectories(file.getParent());
            return Files.writeString(file, brief, StandardCharsets.UTF_8);
        } catch (IOException unwritable) {
            throw new UncheckedIOException(unwritable);
        }
    }

    private Path stateDirectoryOf(AwaitedReviewer awaited) {
        return switch (awaited.kind()) {
            case READER -> home.reviewerState(awaited.validation().id());
            case END_TO_END -> home.endToEndState(awaited.validation().id());
        };
    }

    private Launch launchOf(AwaitedReviewer awaited, UUID session, Login login, Path worktree, ProjectEntry project, Path brief, Path stateDirectory,
            IssuedToken token) {
        WorkerSettings settings = machine.workers();
        return new Launch(awaited.validation().task(), awaited.kind().launch(), session, pipelineRoute(settings), login, worktree,
                project.projectClone(), brief.getParent(), stateDirectory, environmentOf(awaited, stateDirectory, token), settings.disallowedTools(),
                settings.permissionMode(), firstPromptNaming(awaited, brief));
    }

    private Map<String, String> environmentOf(AwaitedReviewer awaited, Path stateDirectory, IssuedToken token) {
        Map<String, String> environment = new HashMap<>(Map.of(
                "EDI_HOME", home.root().toString(),
                "EDI_ROLE", awaited.kind().role(),
                "EDI_TOKEN_FILE", token.file().toString()));
        environment.putAll(whatKeepsFromPublishing(awaited, stateDirectory));
        return environment;
    }

    private static Map<String, String> whatKeepsFromPublishing(AwaitedReviewer awaited, Path stateDirectory) {
        return switch (awaited.kind()) {
            case READER -> Map.of();
            case END_TO_END -> NothingToPublishWith.environmentWithLoginsIn(stateDirectory.resolve(NO_LOGINS).toString());
        };
    }

    private Route pipelineRoute(WorkerSettings settings) {
        return rulesFile.validatedAgainst(settings.models()).pipelineAgent().route();
    }

    private static String firstPromptNaming(AwaitedReviewer awaited, Path brief) {
        return OperationalText.marked(awaited.kind().work() + " waiting: read " + brief + " and follow it");
    }

    private Reviewer recorded(Validation validation, Reviewer launched, IssuedToken token) {
        transaction.executeWithoutResult(_ -> {
            reviewers.insert(launched, token.digest());
            events.record(new ReviewerLaunched(validation, launched), Actor.CORE, launched.launchedAt());
        });
        return launched;
    }

    private record AwaitedReviewer(Validation validation, ReviewerKind kind) {
    }
}
