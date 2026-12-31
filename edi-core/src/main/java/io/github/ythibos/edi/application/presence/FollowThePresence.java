package io.github.ythibos.edi.application.presence;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.home.InvalidConfiguration;
import io.github.ythibos.edi.adapter.home.PersonalConfiguration;
import io.github.ythibos.edi.adapter.home.PresenceSettings;
import io.github.ythibos.edi.adapter.store.PresenceStore;
import io.github.ythibos.edi.adapter.store.PrimarySessionStore;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.presence.CalendarEntry;
import io.github.ythibos.edi.domain.presence.Presence;
import io.github.ythibos.edi.domain.primary.PrimarySession;

@Component
public class FollowThePresence {

    private static final Logger LOG = LoggerFactory.getLogger(FollowThePresence.class);

    private final PresenceStore presence;
    private final PrimarySessionStore sessions;
    private final MeetingCalendar calendar;
    private final PersonalConfiguration personal;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public FollowThePresence(PresenceStore presence, PrimarySessionStore sessions, MeetingCalendar calendar, PersonalConfiguration personal,
            Clock clock, TransactionTemplate transaction) {
        this.presence = presence;
        this.sessions = sessions;
        this.calendar = calendar;
        this.personal = personal;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void follow() {
        Instant now = clock.now();
        List<CalendarEntry> meetings = calendar.meetingInProgressAt(now).stream().toList();
        transaction.executeWithoutResult(_ -> {
            Optional<Presence> stored = presence.current();
            Presence current = stored.orElseGet(() -> Presence.presentSince(lastTypedPrompt().orElse(now)));
            Presence followed = followed(current, meetings, now);
            if (stored.isEmpty() || !followed.equals(current)) {
                presence.save(followed);
            }
        });
    }

    public void messageSettledAsTypedAt(Instant typedAt) {
        Instant now = clock.now();
        transaction.executeWithoutResult(_ -> {
            Presence current = presence.current().orElseGet(() -> Presence.presentSince(typedAt));
            Presence settled = current.standsOverAMessageTypedAt(typedAt) ? current : followedSince(typedAt, current, now);
            if (!settled.equals(current)) {
                presence.save(settled);
            }
        });
    }

    private Presence followed(Presence current, List<CalendarEntry> meetings, Instant now) {
        Presence demoEnded = current.demoEndedBy(now);
        Instant lastSign = lastSignOfTheCaptain(demoEnded);
        Presence afterAMeeting = meetings.isEmpty() ? demoEnded : demoEnded.quietForAMeeting(meetings.getFirst().start(), lastSign, now);
        PresenceSettings settings = personal.presence();
        return settings.quietsOnSilence() ? afterAMeeting.quietAfterSilence(lastSign, settings.autoQuietAfter(), now) : afterAMeeting;
    }

    private Instant lastSignOfTheCaptain(Presence current) {
        return lastTypedPrompt().filter(typed -> typed.isAfter(current.since())).orElse(current.since());
    }

    private Optional<Instant> lastTypedPrompt() {
        return sessions.all().stream().map(PrimarySession::typedAt).filter(Objects::nonNull).max(Instant::compareTo);
    }

    private Presence followedSince(Instant typedAt, Presence current, Instant now) {
        Presence typed = current.captainTyped(typedAt);
        try {
            return followed(typed, meetingsNoRoundCouldCount(typedAt, current, now), now);
        } catch (InvalidConfiguration unreadable) {
            LOG.warn("Presence follows the message the captain typed alone, without meetings or silence: {}", unreadable.getMessage());
            return typed;
        }
    }

    private List<CalendarEntry> meetingsNoRoundCouldCount(Instant typedAt, Presence current, Instant now) {
        return calendar.latestMeetingKnownToHaveBegunBetween(typedAt, now)
                .filter(meeting -> !current.isPresent() || now.isBefore(meeting.end()))
                .stream()
                .toList();
    }
}
