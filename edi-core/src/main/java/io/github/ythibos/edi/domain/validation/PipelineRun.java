package io.github.ythibos.edi.domain.validation;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import io.github.ythibos.edi.domain.delivery.Delivery;

public record PipelineRun(String id, String status, String step, boolean stoppedByThePipelineService, String headCommit, String mergeRequestUrl,
        boolean checksPassed) implements RunOfRecord {

    private static final Set<String> FINISHED =
            Set.of("completed", "failed", "cancelled", "canceled", "aborted", "checks_passed", "handed_off", "ci_monitor_interrupted");
    private static final String COMPLETED = "completed";
    private static final String CI_WATCH = "ci";

    public PipelineRun {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("A pipeline run has the id the pipeline gave it.");
        }
        Objects.requireNonNull(status, () -> "Pipeline run " + id + " has a status.");
        step = step == null || step.isBlank() ? null : step;
        mergeRequestUrl = mergeRequestUrl == null || mergeRequestUrl.isBlank() ? null : mergeRequestUrl;
    }

    public PipelineRun withChecksPassed(boolean passed) {
        return new PipelineRun(id, status, step, stoppedByThePipelineService, headCommit, mergeRequestUrl, passed);
    }

    @Override
    public boolean isRunning() {
        return !FINISHED.contains(status);
    }

    @Override
    public boolean isUnderWay() {
        return isAtWork();
    }

    @Override
    public boolean stillChanges(Delivery request) {
        return isRunning() ? isAtWork() : failedInAStepOfItsOwn() && !request.checksPassed();
    }

    @Override
    public String whatStillChanges(Delivery request) {
        if (!isRunning()) {
            return "its pipeline failed in its " + step + " step";
        }
        if (awaitsGreenChecks()) {
            return "its checks are not green yet";
        }
        return step == null ? "its pipeline is still at work" : "its pipeline is still at work in its " + step + " step";
    }

    @Override
    public Optional<String> whatHoldsTheReview(Delivery request) {
        return stillChanges(request) ? Optional.of("its latest pipeline run has not passed") : Optional.empty();
    }

    @Override
    public Optional<String> whatHoldsTheDone() {
        return isAtWork() ? Optional.of("its pipeline run is still running") : Optional.empty();
    }

    @Override
    public Optional<String> stepAtWork() {
        return isRunning() ? Optional.ofNullable(step) : Optional.empty();
    }

    @Override
    public Optional<String> activityInTheSitrep() {
        return isRunning() ? Optional.of("pipeline " + currentStep()) : Optional.empty();
    }

    @Override
    public String headingInTheHandover() {
        return "The pipeline";
    }

    @Override
    public String inTheHandover() {
        String atItsStep = step == null ? "" : ", at its " + step + " step";
        String forItsRequest = mergeRequestUrl == null ? "" : ", for " + mergeRequestUrl;
        return "The latest pipeline run, " + id + ", is " + status + atItsStep + forItsRequest + ".";
    }

    @Override
    public String inTheTaskDetail() {
        return "Pipeline: run " + id + " " + status + (step == null ? "" : " at " + step);
    }

    @Override
    public String inTheWorkerDetail() {
        String atItsStep = step == null ? "" : " at its " + step + " step";
        return "Pipeline: run " + id + atItsStep + ", " + status + ".";
    }

    private boolean isAtWork() {
        return isRunning() && !onlyWatchesPassedChecks();
    }

    private boolean onlyWatchesPassedChecks() {
        return CI_WATCH.equals(step) && checksPassed;
    }

    private boolean failedInAStepOfItsOwn() {
        return !COMPLETED.equals(status) && step != null && !CI_WATCH.equals(step) && !stoppedByThePipelineService;
    }

    private boolean awaitsGreenChecks() {
        return isRunning() && CI_WATCH.equals(step) && !checksPassed;
    }

    private String currentStep() {
        return step == null ? status : step;
    }
}
