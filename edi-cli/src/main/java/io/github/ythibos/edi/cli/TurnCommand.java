package io.github.ythibos.edi.cli;

import picocli.CommandLine.Command;

@Command(
        name = "turn",
        description = "Records this turn's items as they happen; edi sitrep draws them under its done and next.",
        synopsisSubcommandLabel = "COMMAND",
        subcommands = {TurnDoneCommand.class, TurnNextCommand.class, TurnRecordCommand.class})
final class TurnCommand extends CommandGroup {

    static final String TURN = "/api/turn";
}
