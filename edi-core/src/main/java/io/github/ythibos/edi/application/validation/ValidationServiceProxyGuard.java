package io.github.ythibos.edi.application.validation;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.MachineProxies;
import io.github.ythibos.edi.adapter.pipeline.ValidationServiceDefinition;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.registry.UnreadableRegistry;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.validation.ServiceProxyCheck;
import io.github.ythibos.edi.domain.validation.ServiceProxyCheck.Agreeing;
import io.github.ythibos.edi.domain.validation.ServiceProxyCheck.Differing;
import io.github.ythibos.edi.domain.validation.ServiceProxyCheck.Unmade;

@Service
public class ValidationServiceProxyGuard {

    private final ValidationServiceDefinition service;
    private final MachineProxies machine;
    private final ProjectRegistry registry;
    private final AtomicBoolean saidItCouldNotCompare = new AtomicBoolean();

    public ValidationServiceProxyGuard(ValidationServiceDefinition service, MachineProxies machine, ProjectRegistry registry) {
        this.service = service;
        this.machine = machine;
        this.registry = registry;
    }

    public void requireAgreement() {
        if (check() instanceof Differing differing) {
            throw new Refusal(Rule.VALIDATION_SERVICE_PROXY, "No worker starts: " + differing.sentence());
        }
    }

    public List<String> notice() {
        if (!someProjectValidatesThroughNoMistakes()) {
            return List.of();
        }
        return switch (check()) {
            case Agreeing _ -> List.of();
            case Differing differing -> List.of(differing.sentence());
            case Unmade unmade -> saidOnce(unmade);
        };
    }

    private ServiceProxyCheck check() {
        return ServiceProxyCheck.of(service.read(), machine.current());
    }

    private List<String> saidOnce(Unmade unmade) {
        return saidItCouldNotCompare.compareAndSet(false, true) ? List.of(unmade.sentence()) : List.of();
    }

    private boolean someProjectValidatesThroughNoMistakes() {
        try {
            return registry.entries().stream().anyMatch(ProjectEntry::validatesThroughNoMistakes);
        } catch (UnreadableRegistry unreadable) {
            return false;
        }
    }
}
