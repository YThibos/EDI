package io.github.ythibos.edi.application.update;

import java.util.Objects;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.task.Task;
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
        return installed.commit().map(this::changesBeyond).orElse(UpdateWorth.nothing());
    }

    private UpdateWorth changesBeyond(String build) {
        return new UpdateWorth(deliveries.inState(MergeRequestState.MERGED).stream()
                .filter(Delivery::isLanded)
                .filter(delivery -> Objects.nonNull(delivery.landedCommit()))
                .map(delivery -> new Landed(tasks.get(delivery.task()), delivery.landedCommit()))
                .filter(Landed::isOfEdiItself)
                .filter(landed -> !installed.holds(build, landed.commit()))
                .map(Landed::notInstalled)
                .toList());
    }

    private record Landed(Task task, String commit) {

        boolean isOfEdiItself() {
            return task.intake().projects().contains(ProjectName.EDI);
        }

        ChangeNotInstalled notInstalled() {
            return new ChangeNotInstalled(task.id(), task.intake().title());
        }
    }
}
