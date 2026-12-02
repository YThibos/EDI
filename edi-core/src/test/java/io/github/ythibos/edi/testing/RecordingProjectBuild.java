package io.github.ythibos.edi.testing;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.ythibos.edi.adapter.build.ProjectBuild;
import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.adapter.process.ProgramFailure;

public final class RecordingProjectBuild extends ProjectBuild {

    private static final Duration EACH_RUN = Duration.ofMinutes(3);

    private final ManualClock clock;
    private final Map<String, Integer> exits = new ConcurrentHashMap<>();
    private final Set<String> stoppingTheCore = ConcurrentHashMap.newKeySet();
    private final List<Run> runs = new CopyOnWriteArrayList<>();
    private final AtomicInteger running = new AtomicInteger();
    private final AtomicInteger mostAtOnce = new AtomicInteger();
    private final CountDownLatch held = new CountDownLatch(1);
    private final CountDownLatch released = new CountDownLatch(1);
    private volatile CountDownLatch expected = new CountDownLatch(0);
    private volatile boolean holdingTheFirstRun;

    public RecordingProjectBuild(ManualClock clock) {
        super(new ExternalPrograms());
        this.clock = clock;
    }

    public RecordingProjectBuild exiting(String command, int exit) {
        exits.put(command, exit);
        return this;
    }

    public RecordingProjectBuild stoppingTheCoreDuring(String command) {
        stoppingTheCore.add(command);
        return this;
    }

    public RecordingProjectBuild holdingTheFirstRun() {
        holdingTheFirstRun = true;
        return this;
    }

    public RecordingProjectBuild expectingRuns(int count) {
        expected = new CountDownLatch(count);
        return this;
    }

    @Override
    public int exitOf(Path worktree, String command, Path log) {
        mostAtOnce.accumulateAndGet(running.incrementAndGet(), Math::max);
        try {
            runs.add(new Run(worktree, command));
            logged(log, command);
            awaitReleaseOfTheFirstRun();
            stopTheCoreWhenAsked(command);
            clock.advance(EACH_RUN);
            return exits.getOrDefault(command, 0);
        } finally {
            running.decrementAndGet();
            expected.countDown();
        }
    }

    public List<String> commandsRun() {
        return runs.stream().map(Run::command).toList();
    }

    public List<Path> worktreesRunIn() {
        return runs.stream().map(Run::worktree).toList();
    }

    public int mostRunsAtOnce() {
        return mostAtOnce.get();
    }

    public void awaitTheHeldRun() throws InterruptedException {
        awaited(held, "the held run to start");
    }

    public void releaseTheHeldRun() {
        released.countDown();
    }

    public void awaitTheExpectedRuns() throws InterruptedException {
        awaited(expected, "the expected runs");
    }

    private void awaitReleaseOfTheFirstRun() {
        if (holdingTheFirstRun && held.getCount() > 0) {
            held.countDown();
            try {
                awaited(released, "the held run's release");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new ProgramFailure("sh was interrupted.", interrupted);
            }
        }
    }

    private void stopTheCoreWhenAsked(String command) {
        if (stoppingTheCore.remove(command)) {
            Thread.currentThread().interrupt();
            throw new ProgramFailure("sh was interrupted.");
        }
    }

    private static void logged(Path log, String command) {
        try {
            Files.createDirectories(log.getParent());
            Files.writeString(log, "ran " + command + "\n");
        } catch (IOException unwritable) {
            throw new UncheckedIOException(unwritable);
        }
    }

    private static void awaited(CountDownLatch latch, String what) throws InterruptedException {
        if (!latch.await(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS)) {
            throw new AssertionError("Waited " + Patience.FOR_REAL_WORK.toSeconds() + " seconds for " + what + ".");
        }
    }

    private record Run(Path worktree, String command) {
    }
}
