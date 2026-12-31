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
            return !task.intake().projects().isEmpty() && task.intake().projects().getFirst().isEdiItself();
        }

        ChangeNotInstalled notInstalled() {
            return new ChangeNotInstalled(task.id(), task.intake().title());
        }
    }
}
