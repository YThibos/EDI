package io.github.ythibos.edi.application.publish;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.publish.DenyList;
import io.github.ythibos.edi.domain.publish.DenyListName;
import io.github.ythibos.edi.domain.rule.Rule;

@Component
public class DenyLists {

    private final EdiHome home;
    private final PublicationTargets targets;

    public DenyLists(EdiHome home, PublicationTargets targets) {
        this.home = home;
        this.targets = targets;
    }

    DenyList checkedIn(Path repository) {
        return targets.projectClonedTo(repository).map(this::checkedFor).orElseGet(() -> machineWideIn(home));
    }

    DenyList checkedFor(ProjectEntry project) {
        DenyList machineWide = machineWideIn(home).sparing(targets.ownNamesOf(project));
        return project.denyLists().stream().map(name -> requireFilled(name, project.project().name())).reduce(machineWide, DenyList::and);
    }

    static DenyList machineWideIn(EdiHome home) {
        return contentOf(home, home.publishDenyList()).map(DenyList::machineWide).orElseGet(DenyList::empty);
    }

    private DenyList requireFilled(DenyListName name, ProjectName project) {
        return contentOf(home, home.publishDenyList(name))
                .map(entries -> DenyList.named(name, entries))
                .filter(list -> !list.holdsNoTerm())
                .orElseThrow(() -> new Refusal(Rule.CONFIGURATION_VALID, "The deny-list " + name + ", which " + project
                        + " names in the project registry, is missing or holds no term, so nothing of " + project
                        + " is published; write its terms, one per line, in " + placeOf(home, home.publishDenyList(name)) + "."));
    }

    private static Optional<String> contentOf(EdiHome home, Path list) {
        try {
            return Optional.of(Files.readString(list));
        } catch (NoSuchFileException absent) {
            return Optional.empty();
        } catch (IOException unreadable) {
            throw new Refusal(Rule.CONFIGURATION_VALID, "The deny-list " + placeOf(home, list) + " cannot be read, so nothing it guards is published;"
                    + " make it a readable text file in UTF-8.");
        }
    }

    private static String placeOf(EdiHome home, Path list) {
        return home.root().relativize(list) + " in the EDI home";
    }
}
