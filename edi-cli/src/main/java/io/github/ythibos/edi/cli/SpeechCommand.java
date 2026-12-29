package io.github.ythibos.edi.cli;

import picocli.CommandLine.Command;

@Command(
        name = "speech",
        description = "Switches speech on or off, sets how it sounds, speaks a sample, shows it, and checks what it needs on this machine.",
        synopsisSubcommandLabel = "COMMAND",
        subcommands = {SpeechOnCommand.class, SpeechOffCommand.class, SpeechSetCommand.class, SpeechSampleCommand.class, SpeechShowCommand.class,
            SpeechCheckCommand.class})
final class SpeechCommand extends CommandGroup {
}
