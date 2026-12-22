package io.github.ythibos.edi.domain.delivery;

import java.util.regex.Pattern;

public sealed interface StepPiece {

    record Prose(String text) implements StepPiece {
    }

    record Code(String code) implements StepPiece {

        private static final Pattern PATH_ON_THE_MACHINE = Pattern.compile("~/[^\\s/]++(?:/[^\\s/]*+)*+|/[^\\s/]++(?:/[^\\s/]*+)++");

        public boolean namesAPathOnTheMachine() {
            return PATH_ON_THE_MACHINE.matcher(code).matches();
        }

        public StepReference.ToAPathOnTheMachine asAPathOnTheMachine() {
            return new StepReference.ToAPathOnTheMachine(code);
        }
    }

    record Link(String text, StepReference reference) implements StepPiece {
    }
}
