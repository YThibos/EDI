package io.github.ythibos.edi.application.publish;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.gitleaks.Gitleaks;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.delivery.SnapshotVersions;
import io.github.ythibos.edi.domain.publish.DenyList;
import io.github.ythibos.edi.domain.publish.EdiVocabulary;
import io.github.ythibos.edi.domain.publish.OutgoingChanges;
import io.github.ythibos.edi.domain.publish.PersonalPaths;
import io.github.ythibos.edi.domain.publish.PublishFinding;
import io.github.ythibos.edi.domain.publish.PublishVerdict;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.domain.publish.RevisionRange;
import io.github.ythibos.edi.domain.publish.SubjectLength;
import io.github.ythibos.edi.domain.publish.TextVerdict;
import io.github.ythibos.edi.domain.publish.VocabularyCheck;
import io.github.ythibos.edi.domain.rule.Rule;

@Service
public class PublishCheck {

    private final EdiHome home;
    private final Git git;
    private final Gitleaks gitleaks;
    private final PublicationTargets targets;
    private final ReadOutgoingWork outgoingWork;

    public PublishCheck(EdiHome home, Git git, Gitleaks gitleaks, PublicationTargets targets, ReadOutgoingWork outgoingWork) {
        this.home = home;
        this.git = git;
        this.gitleaks = gitleaks;
        this.targets = targets;
        this.outgoingWork = outgoingWork;
    }

    public PublishVerdict checkPush(Path repository, RevisionRange outgoing, String remoteUrl) {
        OutgoingWork work = outgoingWork.in(repository, outgoing);
        OutgoingChanges changes = git.outgoingChanges(work.repository(), work.outgoing());
        targets.requireRegistered(work.repository(), remoteUrl, changes);
        return verdictOn(work, changes);
    }

    public void requireACleanPush(Path repository, RevisionRange outgoing, String remoteUrl, String pushed) {
        PublishVerdict verdict = checkPush(repository, outgoing, remoteUrl);
        if (!verdict.allowsPush()) {
            throw new Refusal(Rule.OUTGOING_CLEAN, "The publish check refuses " + pushed + ": "
                    + String.join("; ", verdict.findings().stream().map(Object::toString).toList()) + ".");
        }
    }

    public TextVerdict checkText(Path repository, RequestText text) {
        TextVerdict verdict = TextVerdict.of(text, denyList().sparing(targets.ownNamesOf(repository)), gitleaks.secretsIn(text));
        return targets.publishesToAProjectsReaders(repository) ? verdict.andEdiVocabularyIn(text) : verdict;
    }

    public void requireACleanText(Path repository, RequestText text) {
        TextVerdict verdict = checkText(repository, text);
        if (!verdict.allowsPosting()) {
            throw new Refusal(Rule.REQUEST_TEXT_CLEAN, verdict.refusal());
        }
    }

    public PublishVerdict check(Path repository, RevisionRange outgoing) {
        OutgoingWork work = outgoingWork.in(repository, outgoing);
        return verdictOn(work, git.outgoingChanges(work.repository(), work.outgoing()));
    }

    private PublishVerdict verdictOn(OutgoingWork work, OutgoingChanges changes) {
        Path repository = work.repository();
        DenyList denyList = denyList().sparing(targets.ownNamesOf(repository));
        VocabularyCheck vocabularyCheck = vocabularyCheckOf(repository);
        return PublishVerdict.of(
                        vocabularyCheck,
                        gitleaks.secretsIn(repository, work.outgoing()),
                        denyList.findIn(changes),
                        personalPathsOf(repository).findIn(changes),
                        SnapshotVersions.findIn(changes, commit -> git.reactorAt(repository, commit)),
                        ediVocabularyIn(repository, changes, vocabularyCheck),
                        SubjectLength.findIn(git.outgoingSubjects(repository, work.outgoing())))
                .hidingPathsDeniedBy(denyList, changes);
    }

    private VocabularyCheck vocabularyCheckOf(Path repository) {
        return targets.publishesToAProjectsReaders(repository) ? VocabularyCheck.CHECKED : VocabularyCheck.SPARED;
    }

    private List<PublishFinding> ediVocabularyIn(Path repository, OutgoingChanges changes, VocabularyCheck vocabularyCheck) {
        return switch (vocabularyCheck) {
            case CHECKED -> EdiVocabulary.findIn(changes, (commit, path) -> git.contentAt(repository, commit, path));
            case SPARED -> List.of();
        };
    }

    private DenyList denyList() {
        return denyListIn(home);
    }

    static DenyList denyListIn(EdiHome home) {
        try {
            return DenyList.parse(Files.readString(home.publishDenyList()));
        } catch (NoSuchFileException absent) {
            return DenyList.empty();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private PersonalPaths personalPathsOf(Path repository) {
        Path topLevel = git.topLevel(repository);
        Path ediHome = canonical(home.root());
        PersonalPaths personalLayer = PersonalPaths.personalLayer();
        return ediHome.startsWith(topLevel)
                ? personalLayer.andEdiHomeAt(topLevel.relativize(ediHome) + "/")
                : personalLayer;
    }

    private static Path canonical(Path path) {
        try {
            return path.toRealPath();
        } catch (NoSuchFileException absent) {
            return path.toAbsolutePath().normalize();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }
}
