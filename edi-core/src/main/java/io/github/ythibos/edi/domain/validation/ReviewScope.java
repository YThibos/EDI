package io.github.ythibos.edi.domain.validation;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public record ReviewScope(Kind kind, String from, String mergingCommit) {

    public static final ReviewScope WHOLE_CHANGE = new ReviewScope(Kind.WHOLE_CHANGE, null, null);

    public ReviewScope {
        Objects.requireNonNull(kind, "A review scope says what the review reads.");
        if ((kind == Kind.WHOLE_CHANGE) != (from == null)) {
            throw new IllegalArgumentException("A review scope reads from the head reviewed before exactly when it is not the whole change.");
        }
        if ((kind == Kind.CONFLICT_FIX) != (mergingCommit != null)) {
            throw new IllegalArgumentException("A review scope names a merge of the target exactly when it is the conflict-fix scope.");
        }
    }

    public static ReviewScope deltaFrom(String reviewed) {
        return new ReviewScope(Kind.DELTA, reviewed, null);
    }

    public static ReviewScope conflictFix(String reviewed, String mergingCommit) {
        return new ReviewScope(Kind.CONFLICT_FIX, reviewed, mergingCommit);
    }

    public static ReviewScope after(String reviewed, List<NewCommit> commits) {
        if (commits.stream().noneMatch(NewCommit::mergesTheTarget)) {
            return deltaFrom(reviewed);
        }
        NewCommit first = commits.getFirst();
        if (first.mergesTheTarget() && first.followsDirectly(reviewed) && commits.stream().skip(1).noneMatch(NewCommit::isAMerge)) {
            return conflictFix(reviewed, first.id());
        }
        return WHOLE_CHANGE;
    }

    public boolean isTheWholeChange() {
        return kind == Kind.WHOLE_CHANGE;
    }

    public enum Kind {
        WHOLE_CHANGE("whole change"),
        DELTA("delta"),
        CONFLICT_FIX("conflict fix");

        private final String words;

        Kind(String words) {
            this.words = words;
        }

        public static Kind named(String words) {
            return Arrays.stream(values())
                    .filter(kind -> kind.words.equals(words))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("A review scope is the whole change, a delta or a conflict fix, not " + words
                            + "."));
        }

        public String words() {
            return words;
        }
    }
}
