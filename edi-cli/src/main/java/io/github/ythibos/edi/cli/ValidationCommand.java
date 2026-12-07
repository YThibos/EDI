package io.github.ythibos.edi.cli;

import picocli.CommandLine.Command;

@Command(
        name = "validation",
        description = "Shows a task's validations, and answers the findings of its latest one.",
        synopsisSubcommandLabel = "COMMAND",
        subcommands = {ValidationStatusCommand.class, ValidationAnswerCommand.class})
final class ValidationCommand extends CommandGroup {
}
