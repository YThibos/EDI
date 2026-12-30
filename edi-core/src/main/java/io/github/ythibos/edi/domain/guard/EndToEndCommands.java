package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import io.github.ythibos.edi.domain.rule.Rule;

public final class EndToEndCommands {

    private static final String GIT = "git";
    private static final String GIT_SUBCOMMAND_PROGRAM = "git-";
    private static final Set<String> FORGE_CLIENTS = Set.of("gh", "glab", "gh-axi", "glab-axi", "hub");
    private static final Set<String> TESTS = Set.of("[", "[[");
    private static final Set<String> PATH_LOOKUPS = Set.of("=", "~");

    private EndToEndCommands() {
    }

    public static Optional<GuardRefusal> refusalFor(String script) {
        return commandsIn(script).stream().map(EndToEndCommands::refusalFor).flatMap(Optional::stream).findFirst();
    }

    public static GuardRefusal refusalForTheTool(String tool) {
        return refused("the tool " + tool, "an end-to-end session works with its shell and its file tools alone.");
    }

    public static GuardRefusal refusalForWritingOutside(String worktree, String validationDirectory) {
        return refused("a file write outside the session's own places", "an end-to-end session writes files only inside its pinned worktree "
                + worktree + " and its validation's directory " + validationDirectory + ".");
    }

    private static List<ShellCommand> commandsIn(String script) {
        try {
            return ShellScript.commandsIn(script);
        } catch (UnreadableCommand refusedByTheShellGuard) {
            return List.of();
        }
    }

    private static Optional<GuardRefusal> refusalFor(ShellCommand command) {
        return refusalForAHiddenProgram(command)
                .or(() -> refusalForChangedVariables(command))
                .or(() -> refusalForGit(command))
                .or(() -> refusalForAForgeClient(command))
                .or(() -> refusalForEdi(command));
    }

    private static Optional<GuardRefusal> refusalForAHiddenProgram(ShellCommand command) {
        return isNamedByTheShell(command) || CommandWrappers.leaveTheirCommandToTheShell(command) || CommandsFromInput.nameTheProgramOf(command)
                ? Optional.of(refused("a program the shell names", "write the program's own name or path, and any option before it, without a"
                        + " variable, a pattern or input that fills it in, and quote the value env gives a variable, so the guard can tell what the command runs."))
                : Optional.empty();
    }

    private static boolean isNamedByTheShell(ShellCommand command) {
        String program = command.programAsWritten();
        if (program.isEmpty() || TESTS.contains(program)) {
            return false;
        }
        return !command.programWord().isLiteral() || PATH_LOOKUPS.stream().anyMatch(command.program()::startsWith);
    }

    private static Optional<GuardRefusal> refusalForChangedVariables(ShellCommand command) {
        Set<String> changed = VariableChanges.madeBy(command, NothingToPublishWith.VARIABLES);
        return changed.isEmpty() ? Optional.empty()
                : Optional.of(refused("a change to " + String.join(", ", changed), "these variables keep git from every remote and hold no forge"
                        + " login, so an end-to-end session runs everything with them as they are."));
    }

    private static Optional<GuardRefusal> refusalForGit(ShellCommand command) {
        return changesARepository(command)
                ? Optional.of(refused("a git command that is more than a read", "an end-to-end session writes no ref, commits nothing and pushes"
                        + " nothing; it only reads the repository, with a variable before the subcommand quoted."))
                : Optional.empty();
    }

    private static boolean changesARepository(ShellCommand command) {
        if (command.program().startsWith(GIT_SUBCOMMAND_PROGRAM)) {
            return true;
        }
        return command.runs(GIT) && (command.argumentsFromInput() || !GitReads.areMadeBy(command));
    }

    private static Optional<GuardRefusal> refusalForAForgeClient(ShellCommand command) {
        return FORGE_CLIENTS.contains(command.program())
                ? Optional.of(refused("the forge client " + command.program(), "an end-to-end session reaches no forge; what it finds goes into its"
                        + " report."))
                : Optional.empty();
    }

    private static Optional<GuardRefusal> refusalForEdi(ShellCommand command) {
        return callsEdiForMoreThanTheReport(command)
                ? Optional.of(refused("an edi command other than the report", "an end-to-end session calls edi only to report, with edi review"
                        + " report --findings -."))
                : Optional.empty();
    }

    private static boolean callsEdiForMoreThanTheReport(ShellCommand command) {
        return command.runs(ReviewReports.PROGRAM) && (command.argumentsFromInput() || !ReviewReports.areSentBy(command));
    }

    private static GuardRefusal refused(String act, String reason) {
        return new GuardRefusal(Rule.END_TO_END_PUBLISHES_NOTHING, act, reason);
    }
}
