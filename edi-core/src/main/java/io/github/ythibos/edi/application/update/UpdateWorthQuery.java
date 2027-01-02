package io.github.ythibos.edi.application.update;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.FactReading;
import io.github.ythibos.edi.domain.delivery.FactReading.Met;
import io.github.ythibos.edi.domain.delivery.FactReading.NotYet;
import io.github.ythibos.edi.domain.delivery.FactReading.Unreadable;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.update.ChangeNotInstalled;
import io.github.ythibos.edi.domain.update.UpdateWorth;

@Service
public class UpdateWorthQuery {

    private final InstalledBuild installed;
    private final DeliveryStore deliveries;
    private final TaskStore tasks;

    public UpdateWorthQuery(InstalledBuild installed, DeliveryStore deliveries, TaskStore tasks) {
        this.installed = installed;
        this.deliveries = deliveries;
        this.tasks = tasks;
    }

    public UpdateWorth update() {
        return lackingAmong(mergedChangesOfEdi());
    }

    public void judgeWhatTheInstalledBuildHolds() {
        update();
    }

    public boolean canJudgeWhatTheInstalledBuildHoldsOf(Collection<TaskId> taskIds) {
        List<Landed> changes = changesOf(taskIds);
        return changes.isEmpty() || !installed.isRecorded() || installed.lacking(commitsOf(changes)).isPresent();
    }

    public UpdateWorth lackingOf(Collection<TaskId> taskIds) {
        List<Landed> changes = changesOf(taskIds);
        List<String> commits = commitsOf(changes);
        return notInstalledAmong(changes, installed.lacking(commits).orElseGet(() -> installed.lackingAsJudged(commits)));
    }

    public UpdateWorth lackingAsJudged(Collection<TaskId> taskIds) {
        List<Landed> changes = changesOf(taskIds);
        return notInstalledAmong(changes, installed.lackingAsJudged(commitsOf(changes)));
    }

    public FactReading installReadingOf(TaskId id) {
        return deliversToEdiItself(tasks.get(id))
                ? deliveries.of(id).flatMap(this::changeOf).map(this::installReadingOf).orElseGet(NotYet::new)
                : new Unreadable(id + " changes another project than EDI, so no installed build holds it.");
    }

    private FactReading installReadingOf(Landed change) {
        return installed.lacking(List.of(change.commit())).map(lacking -> lacking.isEmpty() ? heldByTheInstalledBuild(change) : new NotYet())
                .orElseGet(() -> new Unreadable("the installed build is not recorded or the checkout of EDI cannot say what it holds"));
    }

    private static FactReading heldByTheInstalledBuild(Landed change) {
        return new Met("the installed build holds " + change.commit() + ", the commit " + change.task().id() + " landed as");
    }

    private static boolean deliversToEdiItself(Task task) {
        return !task.intake().projects().isEmpty() && task.intake().projects().getFirst().isEdiItself();
    }

    private List<Landed> mergedChangesOfEdi() {
        return deliveries.inState(MergeRequestState.MERGED).stream().flatMap(delivery -> changeOf(delivery).stream()).toList();
    }

    private Optional<Landed> changeOf(Delivery delivery) {
        return Optional.of(delivery)
                .filter(Delivery::isLanded)
                .filter(landed -> Objects.nonNull(landed.landedCommit()))
                .map(landed -> new Landed(tasks.get(landed.task()), landed.landedCommit()))
                .filter(Landed::isDeliveredToEdiItself);
    }

    private UpdateWorth lackingAmong(List<Landed> changes) {
        return installed.lacking(commitsOf(changes)).map(lacking -> notInstalledAmong(changes, lacking)).orElse(UpdateWorth.nothing());
    }

    private static List<String> commitsOf(List<Landed> changes) {
        return changes.stream().map(Landed::commit).toList();
    }

    private static UpdateWorth notInstalledAmong(List<Landed> changes, Set<String> lacking) {
        return new UpdateWorth(changes.stream().filter(change -> lacking.contains(change.commit())).map(Landed::notInstalled).toList());
    }

    private List<Landed> changesOf(Collection<TaskId> taskIds) {
        return taskIds.stream().flatMap(task -> deliveries.of(task).flatMap(this::changeOf).stream()).toList();
    }

    private record Landed(Task task, String commit) {

        boolean isDeliveredToEdiItself() {
            return deliversToEdiItself(task);
        }

        ChangeNotInstalled notInstalled() {
            return new ChangeNotInstalled(task.id(), task.intake().title());
        }
    }
}
