package io.github.ythibos.edi.application.validation;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.MachineProxies;
import io.github.ythibos.edi.adapter.pipeline.ValidationServiceDefinition;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.domain.validation.ServiceProxyCheck;
import io.github.ythibos.edi.domain.validation.ServiceProxyCheck.Agreeing;
import io.github.ythibos.edi.domain.validation.ServiceProxyCheck.Differing;
import io.github.ythibos.edi.domain.validation.ServiceProxyCheck.Unmade;

@Service
public class ValidationServiceProxyGuard {

    private final ValidationServiceDefinition service;
    private final MachineProxies machine;
    private final AtomicBoolean saidItCouldNotCompare = new AtomicBoolean();

    public ValidationServiceProxyGuard(ValidationServiceDefinition service, MachineProxies machine) {
        this.service = service;
        this.machine = machine;
    }

    public void requireAgreementFor(Task task, ProjectEntry project) {
        if (isAShipValidatedThroughTheService(task, project) && check() instanceof Differing differing) {
            throw new Refusal(Rule.VALIDATION_SERVICE_PROXY, "No worker starts: " + differing.sentence());
        }
    }

    public List<String> notice() {
        return switch (check()) {
            case Agreeing _ -> List.of();
            case Differing differing -> List.of(differing.sentence());
            case Unmade unmade -> saidOnce(unmade);
        };
    }

    private static boolean isAShipValidatedThroughTheService(Task task, ProjectEntry project) {
        return task.intake().kind() == TaskKind.SHIP && project.validatesThroughNoMistakes();
    }

    private ServiceProxyCheck check() {
        return ServiceProxyCheck.of(service.read(), machine.current());
    }

    private List<String> saidOnce(Unmade unmade) {
        return saidItCouldNotCompare.compareAndSet(false, true) ? List.of(unmade.sentence()) : List.of();
    }
}
