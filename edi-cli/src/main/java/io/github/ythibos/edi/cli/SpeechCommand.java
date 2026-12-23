package io.github.ythibos.edi.cli;

import picocli.CommandLine.Command;

@Command(
        name = "speech",
        description = "Checks what speech needs on this machine.",
        synopsisSubcommandLabel = "COMMAND",
        subcommands = SpeechCheckCommand.class)
final class SpeechCommand extends CommandGroup {
}
