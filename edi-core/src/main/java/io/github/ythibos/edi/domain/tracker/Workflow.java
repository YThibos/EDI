package io.github.ythibos.edi.domain.tracker;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public record Workflow(List<String> forward) {

    public Workflow {
        forward = forward.stream().map(status -> Objects.requireNonNullElse(status, "").strip()).toList();
        if (forward.isEmpty() || forward.contains("")) {
            throw new IllegalArgumentException("A workflow lists the statuses a ticket moves through, in their forward order.");
        }
        if (new HashSet<>(forward.stream().map(Workflow::comparable).toList()).size() < forward.size()) {
            throw new IllegalArgumentException("A workflow names each status once: " + forward);
        }
    }

    public void requireStatus(String status) {
        if (!lists(status)) {
            throw new IllegalArgumentException(status + " is not a status of the workflow " + forward + ".");
        }
    }

    public boolean lists(String status) {
        return positionOf(status) >= 0;
    }

    public int separation(String status, String target) {
        int now = positionOf(status);
        int goal = positionOf(target);
        return now < 0 || goal < 0 ? Integer.MAX_VALUE : Math.abs(goal - now);
    }

    public boolean isAt(String status, String target) {
        return comparable(status).equals(comparable(target));
    }

    public boolean hasReached(String status, String target) {
        int now = positionOf(status);
        return now >= 0 && now >= positionOf(target);
    }

    private int positionOf(String status) {
        String wanted = comparable(status);
        for (int position = 0; position < forward.size(); position++) {
            if (comparable(forward.get(position)).equals(wanted)) {
                return position;
            }
        }
        return -1;
    }

    private static String comparable(String status) {
        return Objects.requireNonNullElse(status, "").strip().toLowerCase(Locale.ROOT);
    }
}
