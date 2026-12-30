package io.github.ythibos.edi.application.validation;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.store.ValidationStore;
import io.github.ythibos.edi.application.delivery.DeliveryRecords;
import io.github.ythibos.edi.application.delivery.Forges;
import io.github.ythibos.edi.application.port.Forge;
import io.github.ythibos.edi.application.publish.PublishCheck;
import io.github.ythibos.edi.application.worker.WorkerContext;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.delivery.DraftProposal;
import io.github.ythibos.edi.domain.delivery.LabelChange;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftOpened;
import io.github.ythibos.edi.domain.event.DomainEvent.DraftRecorded;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.publish.RevisionRange;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.AcceptanceCriteria;
import io.github.ythibos.edi.domain.validation.PersonsRepairs;
import io.github.ythibos.edi.domain.validation.Publication;
import io.github.ythibos.edi.domain.validation.RequestDescription;
import io.github.ythibos.edi.domain.validation.StageName;
import io.github.ythibos.edi.domain.validation.Validation;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.validation.ValidationStage;

@Service
public class PublishStage {

    private static final Logger LOG = LoggerFactory.getLogger(PublishStage.class);
    private static final String ORIGIN = "origin";

    private final ValidationStore validations;
    private final WorkerContext context;
    private final Git git;
    private final PublishCheck publishCheck;
    private final Forges forges;
    private final DeliveryRecords records;
    private final FinishedStages finishedStages;
    private final PinnedWorktrees worktrees;
    private final TransactionTemplate transaction;

    public PublishStage(ValidationStore validations, WorkerContext context, Git git, PublishCheck publishCheck, Forges forges, DeliveryRecords records,
            FinishedStages finishedStages, PinnedWorktrees worktrees, TransactionTemplate transaction) {
        this.validations = validations;
        this.context = context;
        this.git = git;
        this.publishCheck = publishCheck;
        this.forges = forges;
        this.records = records;
        this.finishedStages = finishedStages;
        this.worktrees = worktrees;
        this.transaction = transaction;
    }

    public void publishTheValidatedHeads() {
        transaction.execute(_ -> validations.publishing()).forEach(this::publishOrLogWhyNot);
    }

    private void publishOrLogWhyNot(ValidationId id) {
        try {
            publish(id);
        } catch (RuntimeException failed) {
            LOG.warn("Could not finish publishing validation {}: {}", id.value(), failed.getMessage());
        }
    }

    private void publish(ValidationId id) {
        Validation validation = transaction.execute(_ -> validations.get(id));
        if (!validation.isPublishing()) {
            return;
        }
        ValidationStage published = publishedOrRefused(validation);
        transaction.executeWithoutResult(_ -> finished(validations.get(id), published));
        worktrees.discardOnceNoLongerRead(id);
    }

    private ValidationStage publishedOrRefused(Validation validation) {
        try {
            Workplace workplace = transaction.execute(_ -> context.of(validation.task()));
            if (validation.isOfRecord()) {
                publishOnTheForge(workplace, validation);
            } else {
                composeInShadow(workplace, validation);
            }
            return validation.publish().published();
        } catch (Refusal refused) {
            return validation.publish().refused(refused.getMessage());
        } catch (RuntimeException failed) {
            return validation.publish().couldNotRun(failed.getMessage());
        }
    }

    private void publishOnTheForge(Workplace workplace, Validation validation) {
        Path clone = workplace.project().projectClone();
        RequestText text = composedFor(workplace, validation);
        Publication composed = recorded(validation, Publication.composed(text, releaseLabelOf(workplace)));
        publishCheck.requireACleanText(clone, text);
        DraftProposal proposal = new DraftProposal(workplace.dispatch().branch(), validation.target(), text.title(), text.description(),
                composed.releaseLabel());
        publishCheck.requireACleanPush(clone, new RevisionRange(validation.outgoing()), git.pushUrlOf(clone, ORIGIN), validation.head());
        requireTheBoundAccountOf(workplace);
        Optional<OpenRequest> open = records.openRequestFrom(workplace).map(request -> repairedBefore(workplace, request, text));
        open.map(OpenRequest::text).filter(kept -> !kept.equals(text)).ifPresent(kept -> publishCheck.requireACleanText(clone, kept));
        git.publishHead(clone, validation.head(), proposal.branch());
        recorded(validation, composed.pushedAt(validation.head()));
        delivered(workplace, proposal, open);
    }

    private RequestText composedFor(Workplace workplace, Validation validation) {
        RequestDescription description = new RequestDescription(acceptanceCriteriaOf(workplace), validation,
                deliveryNoteOf(workplace).map(note -> asItsReadersSeeIt(workplace, note)));
        return new RequestText(DraftProposal.titleOf(workplace.dispatch().branch(), workplace.task().intake().title()), description.text());
    }

    private static Optional<String> releaseLabelOf(Workplace workplace) {
        return workplace.project().labelsForItsRelease().map(labels -> labels.chosenBy(deliveryNoteOf(workplace).orElse("")));
    }

    private OpenRequest repairedBefore(Workplace workplace, MergeRequestView request, RequestText composed) {
        RegisteredForge forge = workplace.project().requireForge();
        PersonsRepairs repairs = new PersonsRepairs(transaction.execute(_ -> validations.lastPublishedOf(workplace.task().id())));
        return new OpenRequest(request, repairs.keptIn(composed, forges.serving(forge).textOf(forge, request.address())), repairs);
    }

    private static Optional<AcceptanceCriteria> acceptanceCriteriaOf(Workplace workplace) {
        return AcceptanceCriteria.inTheTasksRecord(workplace.task().notes(), workplace.dispatch().spec());
    }

    private static Optional<String> deliveryNoteOf(Workplace workplace) {
        try {
            return Optional.of(Files.readString(workplace.report(), StandardCharsets.UTF_8));
        } catch (NoSuchFileException absent) {
            return Optional.empty();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private static String asItsReadersSeeIt(Workplace workplace, String note) {
        return workplace.project().project().name().isEdiItself() ? note : DeliveryNote.withTheAdditionsInPlainWords(note);
    }

    private Publication recorded(Validation validation, Publication publication) {
        transaction.executeWithoutResult(_ -> validations.savePublication(validation.id(), publication));
        return publication;
    }

    private void requireTheBoundAccountOf(Workplace workplace) {
        RegisteredForge forge = workplace.project().requireForge();
        forges.serving(forge).requireTheBoundAccount(forge);
    }

    private void delivered(Workplace workplace, DraftProposal proposal, Optional<OpenRequest> open) {
        RegisteredForge forge = workplace.project().requireForge();
        Forge serving = forges.serving(forge);
        MergeRequestView request = open.map(posted -> updated(workplace, serving, posted, proposal.releaseLabel()))
                .orElseGet(() -> serving.openDraft(forge, proposal));
        TaskId task = workplace.task().id();
        DomainEvent event = open.isPresent() ? new DraftRecorded(task, request.address()) : new DraftOpened(task, request.address());
        transaction.executeWithoutResult(_ -> records.recorded(task, request, event, Actor.CORE));
    }

    private static MergeRequestView updated(Workplace workplace, Forge serving, OpenRequest open, Optional<String> releaseLabel) {
        RegisteredForge forge = workplace.project().requireForge();
        MergeRequestView request = open.request();
        serving.update(forge, request, open.text(), workplace.project().labelsForItsRelease()
                .flatMap(labels -> releaseLabel.map(composed -> open.repairs().labelChange(labels, composed, request.labels())))
                .orElse(LabelChange.NONE));
        return serving.view(forge, request.address());
    }

    private void composeInShadow(Workplace workplace, Validation validation) {
        RequestText text = composedFor(workplace, validation);
        Publication composed = recorded(validation, Publication.composed(text, releaseLabelOf(workplace)));
        recorded(validation, composed.besideThePosted(postedTextOf(workplace)));
        publishCheck.requireACleanText(workplace.project().projectClone(), text);
    }

    private Optional<RequestText> postedTextOf(Workplace workplace) {
        RegisteredForge forge = workplace.project().requireForge();
        return records.requestFrom(workplace).map(request -> forges.serving(forge).textOf(forge, request.address()));
    }

    private void finished(Validation validation, ValidationStage published) {
        if (validation.isPublishing()) {
            finishedStages.recorded(validation.withStage(published), StageName.PUBLISH);
        }
    }

    private record OpenRequest(MergeRequestView request, RequestText text, PersonsRepairs repairs) {
    }
}
