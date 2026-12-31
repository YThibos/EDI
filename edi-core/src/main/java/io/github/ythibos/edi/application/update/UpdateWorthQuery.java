package io.github.ythibos.edi.application.update;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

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
        return lackingAmong(deliveries.inState(MergeRequestState.MERGED).stream().flatMap(delivery -> changeOf(delivery).stream()).toList());
    }

    public UpdateWorth lackingOf(Collection<TaskId> taskIds) {
        return lackingAmong(taskIds.stream().flatMap(task -> deliveries.of(task).flatMap(this::changeOf).stream()).toList());
    }

    private UpdateWorth lackingAmong(List<Landed> changes) {
        if (changes.isEmpty()) {
            return UpdateWorth.nothing();
        }
        return installed.lacking(changes.stream().map(Landed::commit).toList())
                .map(lacking -> new UpdateWorth(changes.stream().filter(change -> lacking.contains(change.commit())).map(Landed::notInstalled).toList()))
                .orElse(UpdateWorth.nothing());
    }

    private Optional<Landed> changeOf(Delivery delivery) {
        return Optional.of(delivery)
                .filter(Delivery::isLanded)
                .filter(landed -> Objects.nonNull(landed.landedCommit()))
                .map(landed -> new Landed(tasks.get(landed.task()), landed.landedCommit()))
                .filter(Landed::isDeliveredToEdiItself);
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
