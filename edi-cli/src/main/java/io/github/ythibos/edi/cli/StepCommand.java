package io.github.ythibos.edi.cli;

import picocli.CommandLine.Command;

@Command(
        name = "step",
        description = "Records what the primary found when it checked a step after a merge itself.",
        synopsisSubcommandLabel = "COMMAND",
        subcommands = {StepCheckedCommand.class, StepNotCheckedCommand.class})
final class StepCommand extends CommandGroup {
}
