package io.github.ythibos.edi.cli;

import picocli.CommandLine.Command;

@Command(
        name = "task",
        description = "Adds, shows, lists, notes, retitles, keys, promotes, drops, takes, finishes and adopts tasks, and recounts their costs.",
        synopsisSubcommandLabel = "COMMAND",
        subcommands = {TaskAddCommand.class, TaskShowCommand.class, TaskListCommand.class, TaskNoteCommand.class, TaskTitleCommand.class, TaskKeyCommand.class,
            TaskPromoteCommand.class, TaskDropCommand.class, TaskTakeCommand.class, TaskFinishCommand.class, TaskAdoptCommand.class,
            TaskRecountCostsCommand.class})
final class TaskCommand extends CommandGroup {
}
