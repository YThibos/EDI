package io.github.ythibos.edi.application.validation;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.validation.ReviewHistory;
import io.github.ythibos.edi.domain.validation.ReviewPlan;
import io.github.ythibos.edi.domain.validation.ReviewScope;
import io.github.ythibos.edi.domain.validation.Validation;

@Component
public class ReviewScopes {

    private final Git git;

    public ReviewScopes(Git git) {
        this.git = git;
    }

    public ReviewPlan planFor(Path clone, ReviewHistory history, String head, BaseBranch target) {
        Optional<Validation> judged = history.lastJudged();
        if (judged.isEmpty()) {
            return ReviewPlan.FIRST_ROUND;
        }
        Validation reviewed = judged.get();
        ReviewScope scope = ReviewScope.after(reviewed.head(), git.commitsSince(clone, reviewed.head(), head, "origin/" + target));
        return ReviewPlan.after(reviewed, scope, readsNothing(clone, scope, head));
    }

    public List<String> pathsIn(Path repository, Validation validation) {
        if (validation.scope().isTheWholeChange()) {
            return git.pathsChangedBetween(repository, validation.baseCommit(), validation.head());
        }
        return pathsSinceTheReview(repository, validation.scope(), validation.head());
    }

    private boolean readsNothing(Path clone, ReviewScope scope, String head) {
        return !scope.isTheWholeChange() && pathsSinceTheReview(clone, scope, head).isEmpty();
    }

    private List<String> pathsSinceTheReview(Path repository, ReviewScope scope, String head) {
        if (scope.mergingCommit() == null) {
            return git.pathsChangedBetween(repository, scope.from(), head);
        }
        return Stream.concat(git.pathsResolvedIn(repository, scope.mergingCommit()).stream(), git.pathsChangedBetween(repository, scope.mergingCommit(), head).stream())
                .distinct().sorted().toList();
    }
}
