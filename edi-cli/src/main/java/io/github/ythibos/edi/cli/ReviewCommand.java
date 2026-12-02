package io.github.ythibos.edi.cli;

import picocli.CommandLine.Command;

@Command(
        name = "review",
        description = "A reviewer's commands: reports the findings of the review EDI launched it for.",
        synopsisSubcommandLabel = "COMMAND",
        subcommands = {ReviewReportCommand.class})
final class ReviewCommand extends CommandGroup {
}
