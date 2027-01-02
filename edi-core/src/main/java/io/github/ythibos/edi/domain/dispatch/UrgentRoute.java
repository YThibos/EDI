package io.github.ythibos.edi.domain.dispatch;

import java.util.Objects;

public record UrgentRoute(Route route, String why) {

    public UrgentRoute {
        Objects.requireNonNull(route, "The urgent entry names the model urgent work runs on.");
        why = Objects.requireNonNullElse(why, "").strip();
    }

    public boolean statesWhy() {
        return !why.isEmpty();
    }

    public ChosenRoute chosenFor(CategoryId category) {
        return ChosenRoute.chosenBy(route, "the rule for urgent work on " + category);
    }
}
