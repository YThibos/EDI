package io.github.ythibos.edi.application.primary;

import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.application.access.OpenConsole.ConsoleOpening;
import io.github.ythibos.edi.application.fleet.FleetSnapshot;
import io.github.ythibos.edi.application.memory.MemoryCheck;
import io.github.ythibos.edi.application.personality.PersonalityInForce;
import io.github.ythibos.edi.application.worker.WorkerList;
import io.github.ythibos.edi.domain.delivery.OpenAsk;
import io.github.ythibos.edi.domain.delivery.OpenCheck;
import io.github.ythibos.edi.domain.exchange.ExchangeStanding;
import io.github.ythibos.edi.domain.memory.WorkaroundCount;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.primary.PrimarySession;
import io.github.ythibos.edi.domain.primary.Standing;
import io.github.ythibos.edi.domain.recovery.OutageEntry;

public record SessionStartDigest(SessionAnchor anchor, Standing standing, PersonalityInForce personality, PrimarySession previousLimitStop,
        FleetSnapshot fleet, List<OpenCheck> openChecks, List<OpenAsk> asksToCarryOut, WorkerList workers, List<OutageEntry> outage, int wakesWaiting, Presence presence, MemoryCheck memory,
        WorkaroundCount workarounds, boolean gardeningDue, List<String> missingFromTheHome,
        Optional<ExchangeStanding> exchange, ConsoleOpening sitrep) {

    public SessionStartDigest {
        openChecks = List.copyOf(openChecks);
        asksToCarryOut = List.copyOf(asksToCarryOut);
        outage = List.copyOf(outage);
        missingFromTheHome = List.copyOf(missingFromTheHome);
    }

    public SessionStartDigest withSitrep(ConsoleOpening opening) {
        return new SessionStartDigest(anchor, standing, personality, previousLimitStop, fleet, openChecks, asksToCarryOut, workers, outage, wakesWaiting,
                presence, memory, workarounds, gardeningDue, missingFromTheHome, exchange, opening);
    }
}
