package io.github.ythibos.edi.application.statusline;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.statusline.ClaudeSessionStatus;
import io.github.ythibos.edi.domain.statusline.ContextUse;
import io.github.ythibos.edi.domain.statusline.UsageReading;
import io.github.ythibos.edi.domain.worker.WorkerId;

@Component
public class StatusLineReadings {

    private final Clock clock;
    private final AtomicReference<UsageReading> usage = new AtomicReference<>();
    private final Map<WorkerId, ContextUse> contexts = new ConcurrentHashMap<>();

    public StatusLineReadings(Clock clock) {
        this.clock = clock;
    }

    public void keepTheUsageIn(ClaudeSessionStatus session) {
        UsageReading.in(session, clock.now()).ifPresent(usage::set);
    }

    public void keepTheContextOf(WorkerId worker, ClaudeSessionStatus session) {
        session.contextUsed().ifPresentOrElse(used -> contexts.put(worker, new ContextUse(used)), () -> contexts.remove(worker));
    }

    public Optional<UsageReading> latestUsage() {
        return Optional.ofNullable(usage.get());
    }

    public Optional<ContextUse> contextOf(WorkerId worker) {
        return Optional.ofNullable(contexts.get(worker));
    }
}
