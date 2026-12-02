package io.github.ythibos.edi.domain.validation;

import java.util.ArrayList;
import java.util.List;

public record VerifyPlan(boolean ciRuns, String quickChecks, String verify, String nativeBuild) {

    private static final String PUBLISH_CHECK = "edi publish-check --range ";

    public List<VerifyCommand> commands(Validation validation) {
        List<VerifyCommand> commands = new ArrayList<>(ciRuns ? quickChecksOnly() : fullLocalBuild());
        commands.add(new VerifyCommand(VerifyCheck.PUBLISH_CHECK, PUBLISH_CHECK + validation.outgoing()));
        return List.copyOf(commands);
    }

    private List<VerifyCommand> quickChecksOnly() {
        return named(VerifyCheck.QUICK_CHECKS, quickChecks);
    }

    private List<VerifyCommand> fullLocalBuild() {
        List<VerifyCommand> build = new ArrayList<>(named(VerifyCheck.VERIFY, verify));
        build.addAll(named(VerifyCheck.NATIVE_BUILD, nativeBuild));
        return build;
    }

    private static List<VerifyCommand> named(VerifyCheck check, String command) {
        return command == null ? List.of() : List.of(new VerifyCommand(check, command));
    }
}
