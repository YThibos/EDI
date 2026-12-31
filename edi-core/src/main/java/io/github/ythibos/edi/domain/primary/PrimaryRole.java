package io.github.ythibos.edi.domain.primary;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

public record PrimaryRole(Optional<PrimarySession> holder) {

    public static PrimaryRole among(List<PrimarySession> sessions, Predicate<SessionProcess> stillRuns) {
        return new PrimaryRole(sessions.stream()
                .filter(session -> !session.isEnded() && session.hasClaimedTheRole())
                .filter(session -> session.process() == null || stillRuns.test(session.process()))
                .max(Comparator.comparing(PrimarySession::claimedAt)));
    }

    public Standing standingOf(UUID session) {
        if (holder.isEmpty()) {
            return Standing.UNCLAIMED;
        }
        return holder.get().id().equals(session) ? Standing.PRIMARY : Standing.STANDBY;
    }

    public boolean isVacant() {
        return holder.isEmpty();
    }

    public boolean wasTakenFromAfter(UUID session, Instant at) {
        return holder.filter(taker -> !taker.id().equals(session)).map(PrimarySession::claimedAt).filter(claimed -> claimed.isAfter(at)).isPresent();
    }

    public Instant claimMomentAt(Instant now) {
        return holder.map(PrimarySession::claimedAt).filter(held -> !now.isAfter(held)).map(held -> held.plusNanos(1)).orElse(now);
    }
}
