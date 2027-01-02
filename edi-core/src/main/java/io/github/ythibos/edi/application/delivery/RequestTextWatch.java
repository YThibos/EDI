package io.github.ythibos.edi.application.delivery;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.adapter.store.RuleFirings;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.publish.PublishCheck;
import io.github.ythibos.edi.application.worker.SteerWorker;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.RequestTextRefused;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.publish.TextVerdict;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.rule.RuleFired;

@Service
public class RequestTextWatch {

    private static final Logger LOG = LoggerFactory.getLogger(RequestTextWatch.class);

    private final WorkerContext context;
    private final Forges forges;
    private final PublishCheck publishCheck;
    private final DeliveryStore deliveries;
    private final EventLog events;
    private final RuleFirings firings;
    private final SteerWorker steer;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public RequestTextWatch(WorkerContext context, Forges forges, PublishCheck publishCheck, DeliveryStore deliveries, EventLog events,
            RuleFirings firings, SteerWorker steer, Clock clock, TransactionTemplate transaction) {
        this.context = context;
        this.forges = forges;
        this.publishCheck = publishCheck;
        this.deliveries = deliveries;
        this.events = events;
        this.firings = firings;
        this.steer = steer;
        this.clock = clock;
        this.transaction = transaction;
    }

    public void readAgain(Delivery seen) {
        if (!seen.isOpen()) {
            return;
        }
        try {
            checkedUnlessAlreadyRead(seen);
        } catch (Refusal | ProgramFailure unread) {
            LOG.warn("Could not read the text of the request of {}: {}", seen.task(), unread.getMessage());
        }
    }

    public boolean refusesTheTextOf(Delivery delivery) {
        ProjectEntry project = transaction.execute(_ -> context.of(delivery.task()).project());
        return !publishCheck.checkText(project.projectClone(), textOf(project.requireForge(), delivery)).allowsPosting();
    }

    private void checkedUnlessAlreadyRead(Delivery seen) {
        ProjectEntry project = transaction.execute(_ -> context.of(seen.task()).project());
        RequestText text = textOf(project.requireForge(), seen);
        String reading = readingOf(seen, text);
        if (seen.hasRead(reading)) {
            return;
        }
        TextVerdict verdict = publishCheck.checkText(project.projectClone(), text);
        if (keptAsANewReading(seen, reading, verdict) && !verdict.allowsPosting()) {
            refused(seen, verdict);
        }
    }

    private RequestText textOf(RegisteredForge forge, Delivery delivery) {
        return forges.serving(forge).textOf(forge, delivery.address());
    }

    private static String readingOf(Delivery seen, RequestText text) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            sha256.update(text.title().getBytes(StandardCharsets.UTF_8));
            sha256.update((byte) 0);
            return seen.headCommit() + ":" + HexFormat.of().formatHex(sha256.digest(text.description().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException("Every Java platform provides SHA-256.", absent);
        }
    }

    private boolean keptAsANewReading(Delivery seen, String reading, TextVerdict verdict) {
        return Boolean.TRUE.equals(transaction.execute(_ -> {
            Optional<Delivery> unread = deliveries.of(seen.task())
                    .filter(current -> current.address().equals(seen.address()) && !current.hasRead(reading));
            unread.ifPresent(current -> deliveries.save(current.withTextRead(reading, verdict)));
            return unread.isPresent();
        }));
    }

    private void refused(Delivery delivery, TextVerdict verdict) {
        transaction.executeWithoutResult(_ -> {
            Instant now = clock.now();
            events.record(new RequestTextRefused(delivery.task(), delivery.address(), verdict.places()), Actor.CORE, now);
            firings.record(RuleFired.refused(Rule.REQUEST_TEXT_CLEAN, Actor.CORE, delivery.task(), verdict.asAGapOf(delivery.address().toString())), now);
        });
        steer.steer(new TaskReference.ById(delivery.task()), verdict.afterAChangeTo(delivery.address().toString()), null, Actor.CORE);
    }
}
