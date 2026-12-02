package io.github.ythibos.edi.cli;

import picocli.CommandLine.Command;

@Command(
        name = "validation",
        description = "Shows a task's validations: their stages, their state and their evidence.",
        synopsisSubcommandLabel = "COMMAND",
        subcommands = {ValidationStatusCommand.class})
final class ValidationCommand extends CommandGroup {
}
