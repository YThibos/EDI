package io.github.ythibos.edi.domain.guard;

import java.util.Optional;
import java.util.Set;

import io.github.ythibos.edi.domain.rule.Rule;

final class WorkerIdentity {

    private static final Set<String> VARIABLES = Set.of("EDI_TOKEN_FILE", "EDI_ROLE", "EDI_WORKER", "EDI_TASK_ID");

    private WorkerIdentity() {
    }

    static Optional<GuardRefusal> refusalFor(ShellCommand command) {
        Set<String> touched = VariableChanges.madeBy(command, VARIABLES);
        return touched.isEmpty() ? Optional.empty() : refused(touched);
    }

    private static Optional<GuardRefusal> refused(Set<String> touched) {
        String variables = String.join(", ", touched);
        return Optional.of(new GuardRefusal(Rule.WORKER_IDENTITY, "a change to " + variables, "this command unsets or reassigns " + variables
                + ", which tells the edi command and the core which worker is calling; a worker calls the core only as itself, with its own token file,"
                + " and never with the primary's home token."));
    }
}
