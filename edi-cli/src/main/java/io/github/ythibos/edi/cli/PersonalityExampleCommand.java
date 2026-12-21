package io.github.ythibos.edi.cli;

import picocli.CommandLine.Command;

@Command(
        name = "example",
        description = "Keeps the captain's own exchanges as examples of the register that fits, up to 20 per trait, lists them and forgets one;"
                + " the reminder on the captain's messages shows one now and then.",
        synopsisSubcommandLabel = "COMMAND",
        subcommands = {PersonalityExampleAddCommand.class, PersonalityExampleListCommand.class, PersonalityExampleForgetCommand.class})
final class PersonalityExampleCommand extends CommandGroup {
}
