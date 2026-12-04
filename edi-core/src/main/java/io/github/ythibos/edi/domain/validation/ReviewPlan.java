package io.github.ythibos.edi.domain.validation;

import java.util.Objects;

public record ReviewPlan(int round, ReviewScope scope, boolean keepsTheApproval) {

    public static final ReviewPlan FIRST_ROUND = new ReviewPlan(Validation.FIRST_ROUND, ReviewScope.WHOLE_CHANGE, false);

    public ReviewPlan {
        Objects.requireNonNull(scope, "A review plan says what the review reads.");
        if (keepsTheApproval && scope.isTheWholeChange()) {
            throw new IllegalArgumentException("A review of the whole change keeps no earlier approval.");
        }
    }

    public static ReviewPlan after(Validation reviewed, ReviewScope scope, boolean readsNothing) {
        return new ReviewPlan(reviewed.nextRound(), scope, readsNothing && !scope.isTheWholeChange() && reviewed.review().passed());
    }

    public ValidationStage reviewStage() {
        return keepsTheApproval ? ValidationStage.keepingTheReviewedApproval() : ValidationStage.reviewing();
    }
}
