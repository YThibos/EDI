package io.github.ythibos.edi.domain.tracker;

import java.util.List;

import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.rule.Rule;

public sealed interface TicketWalk {

    String from();

    List<String> through();

    Arrived arrivedAt(WorkKey key, String state);

    record Arrived(String from, List<String> through) implements TicketWalk {

        public Arrived {
            through = List.copyOf(through);
        }

        @Override
        public Arrived arrivedAt(WorkKey key, String state) {
            return this;
        }

        public boolean moved() {
            return !through.isEmpty();
        }

        public String to() {
            return moved() ? through.getLast() : from;
        }
    }

    record Stopped(String from, List<String> through, String because) implements TicketWalk {

        public Stopped {
            through = List.copyOf(through);
        }

        @Override
        public Arrived arrivedAt(WorkKey key, String state) {
            throw new Refusal(Rule.TRACKER_ANSWERED, key + " stopped " + progress() + " on its way to " + state + ": " + because + ".");
        }

        public String lastStatus() {
            return through.isEmpty() ? from : through.getLast();
        }

        private String progress() {
            return through.isEmpty()
                    ? "at " + from + " before taking a step"
                    : "at " + lastStatus() + " after the steps " + from + " -> " + String.join(" -> ", through);
        }
    }
}
