package io.github.ythibos.edi.cli;

import picocli.CommandLine.Command;

@Command(
        name = "forge",
        description = "Reads the forge for a worker, which holds no login to it: an issue, a merge or pull request, or the failed log of its own request.",
        synopsisSubcommandLabel = "COMMAND",
        subcommands = {ForgeIssueCommand.class, ForgeRequestCommand.class, ForgeFailedLogCommand.class})
final class ForgeCommand extends CommandGroup {
}
