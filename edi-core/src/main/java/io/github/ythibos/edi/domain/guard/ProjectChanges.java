package io.github.ythibos.edi.domain.guard;

import java.util.Collection;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.rule.Rule;

public final class ProjectChanges {

    private ProjectChanges() {
    }

    public static GuardRefusal refusalFor(Collection<ChangedPlace> changed) {
        return new GuardRefusal(Rule.PRIMARY_PROJECT_CHANGE, "a change to " + placesNamed(changed),
                "the primary changes no project itself, so dispatch a worker for it; only when the captain said in so many words, in this session,"
                + " that the primary does the task itself, record that with edi captain said --task <task> --for do-it-yourself --message <n>,"
                + " take the task with edi task take <task> --category <category>, and change its isolated copy alone.");
    }

    private static String placesNamed(Collection<ChangedPlace> changed) {
        return changed.stream().map(ChangedPlace::inWords).sorted().collect(Collectors.joining(" and "));
    }
}
