package io.github.ythibos.edi.web.access;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

@Tag("adapter")
class FirstHookOfALaunchTest {

    private static final int CORE_PORT = 5490;
    private static final String SESSION_START = "/api/hooks/session-start";

    @TempDir
    private Path directory;

    private TestHome fleet;
    private ApiTokenFilter filter;

    @BeforeEach
    void openAFleetBehindTheFilter() throws IOException {
        fleet = WorkerFixtures.homeWithProjects(directory.resolve("fleet"));
        filter = new ApiTokenFilter(ApiToken.issuedInto(directory.resolve("core.token")), PrimaryLaunchKey.keptIn(directory.resolve("primary-launch.key")),
                fleet.workerTokens(), fleet.reportReview(), fleet.primarySessions(), fleet.consoleAccess(),
                new CallerFirings(fleet.firedRules(), fleet.clock()));
    }

    @Test
    void admitsAWorkersFirstHookAsItsWorkerWhenTheHookComesBeforeTheLaunchIsRecorded() throws Exception {
        WorkerId worker = new WorkerId(new TaskId("fit-lamp"), 1);
        FutureTask<Optional<Caller>> firstHook = new FutureTask<>(() -> callerAdmittedWith(tokenIn(fleet.home().workerState(worker))));
        fleet.runtime().duringTheNextLaunch(() -> awaitHeldOrAnswered(Thread.ofPlatform().start(firstHook)));

        WorkerFixtures.dispatchedShip(fleet, "fit-lamp", "HRN-3");

        assertThat(answerTo(firstHook)).contains(new Caller.WorkerCaller(worker));
    }

    @Test
    void admitsAReviewersFirstHookAsItsReviewerWhenTheHookComesBeforeTheLaunchIsRecorded() throws Exception {
        Validation validation = validationQueuedForADispatchedShip();
        FutureTask<Optional<Caller>> firstHook = new FutureTask<>(() -> callerAdmittedWith(tokenIn(fleet.home().reviewerState(validation.id()))));
        fleet.runtime().duringTheNextLaunch(() -> awaitHeldOrAnswered(Thread.ofPlatform().start(firstHook)));

        fleet.reviewerLaunches().launchTheNextInTurn().orElseThrow();

        assertThat(answerTo(firstHook)).contains(new Caller.ReviewerCaller(validation.id(), ReviewerKind.READER));
    }

    private Optional<Caller> callerAdmittedWith(String token) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", SESSION_START);
        request.setServletPath(SESSION_START);
        request.setLocalPort(CORE_PORT);
        request.addHeader("Authorization", "Bearer " + token);
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        return Optional.ofNullable((Caller) request.getAttribute(Caller.ATTRIBUTE));
    }

    private static String tokenIn(Path stateDirectory) throws IOException {
        return Files.readString(stateDirectory.resolve("token")).strip();
    }

    private static void awaitHeldOrAnswered(Thread hook) {
        long deadline = System.nanoTime() + Patience.FOR_REAL_WORK.toNanos();
        while (!isHeldOrAnswered(hook)) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("The first hook was neither held nor answered within " + Patience.FOR_REAL_WORK.toSeconds() + " seconds.");
            }
            Thread.onSpinWait();
        }
    }

    private static boolean isHeldOrAnswered(Thread hook) {
        return hook.getState() == Thread.State.WAITING || hook.getState() == Thread.State.TERMINATED;
    }

    private static Optional<Caller> answerTo(FutureTask<Optional<Caller>> hook) throws Exception {
        return hook.get(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS);
    }

    private Validation validationQueuedForADispatchedShip() throws IOException {
        WorkerFixtures.harnessWith(fleet, "validation: edi").queueingValidationsByHand();
        Worker worker = WorkerFixtures.dispatchedShip(fleet, "fit-lamp", "HRN-3");
        FixtureRepository.at(fleet.workersRoot().copyOf(new ProjectName("harness"), worker.id().task())).write("lamp.txt", "brass\n").commit("HRN-3 Fit the lamp");
        return fleet.startValidation().validateTheCopyOf(worker.id().task(), Actor.worker(worker.id()));
    }
}
