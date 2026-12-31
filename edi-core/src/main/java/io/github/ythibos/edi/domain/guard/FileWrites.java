package io.github.ythibos.edi.domain.guard;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

final class FileWrites {

    private static final Set<String> FILE_WRITERS = Set.of("tee", "touch", "truncate");
    private static final Set<String> FILE_COPIERS = Set.of("cp", "mv", "install", "ln", "rsync");
    private static final Set<String> CHECKOUTS = Set.of("checkout", "restore");
    private static final Set<String> TARGET_DIRECTORY = Set.of("-t", "--target-directory");
    private static final Set<String> GIT_OPTIONS_WITH_VALUES = Set.of("-C", "-c", "--git-dir", "--work-tree", "--namespace");
    private static final Set<String> CHECKOUT_OPTIONS_WITH_VALUES = Set.of("-b", "-B", "--orphan", "-s", "--source", "--conflict");
    private static final Set<String> TAR_EXTRACTIONS = Set.of("--extract", "--get");
    private static final Set<String> TAR_DIRECTORY = Set.of("-C", "--directory");
    private static final String TARGET_DIRECTORY_GIVEN = "--target-directory=";
    private static final String TAR_DIRECTORY_GIVEN = "--directory=";
    private static final String OUTPUT_FILE = "of=";
    private static final String SETTINGS_DIRECTORY = ".claude";
    private static final String CURRENT_DIRECTORY = ".";

    private FileWrites() {
    }

    static List<String> targetsOf(ShellCommand command) {
        List<String> targets = new ArrayList<>(command.filesWritten());
        List<String> arguments = command.argumentTexts();
        if (FILE_WRITERS.contains(command.program())) {
            targets.addAll(operands(arguments));
        }
        editorEditingInPlace(command).ifPresent(editor -> targets.addAll(editedBy(editor, command)));
        if (FILE_COPIERS.contains(command.program())) {
            targets.addAll(destinationsOf(command.program(), arguments));
        }
        if (command.runs("mv")) {
            operands(arguments).stream().filter(FileWrites::namesTheSettingsDirectory).forEach(targets::add);
        }
        if (command.runs("dd")) {
            arguments.stream().filter(argument -> argument.startsWith(OUTPUT_FILE)).map(argument -> argument.substring(OUTPUT_FILE.length()))
                    .forEach(targets::add);
        }
        if (command.runs("git")) {
            targets.addAll(checkedOutPaths(arguments));
        }
        if (command.runs("tar") && extracts(arguments)) {
            targets.add(inside(extractionDirectoryOf(arguments), SETTINGS_DIRECTORY));
        }
        return targets;
    }

    private static List<String> editedBy(InPlaceEditor editor, ShellCommand command) {
        return command.argumentsFromInput() ? operands(command.argumentTexts()) : editor.filesEditedIn(command.argumentWords());
    }

    private static Optional<InPlaceEditor> editorEditingInPlace(ShellCommand command) {
        return InPlaceEditor.named(command.program()).filter(editor -> editor.editsInPlace(command.argumentTexts()));
    }

    private static List<String> operands(List<String> arguments) {
        return arguments.stream().filter(argument -> !argument.startsWith("-")).toList();
    }

    private static List<String> destinationsOf(String copier, List<String> arguments) {
        List<String> directories = new ArrayList<>();
        for (int index = 0; index < arguments.size(); index++) {
            String argument = arguments.get(index);
            if (TARGET_DIRECTORY.contains(argument) && index + 1 < arguments.size()) {
                directories.add(arguments.get(index + 1));
            } else if (argument.startsWith(TARGET_DIRECTORY_GIVEN)) {
                directories.add(argument.substring(TARGET_DIRECTORY_GIVEN.length()));
            }
        }
        List<String> operands = operands(arguments).stream().filter(operand -> !directories.contains(operand)).toList();
        if (directories.isEmpty() && !operands.isEmpty()) {
            directories.add(operands.getLast());
            operands = operands.subList(0, operands.size() - 1);
        }
        List<String> destinations = new ArrayList<>(directories);
        for (String directory : directories) {
            operands.forEach(source -> destinations.add(inside(directory, copied(copier, source))));
        }
        return destinations;
    }

    private static String copied(String copier, String source) {
        boolean copiesItsContents = source.endsWith("/.") || copier.equals("rsync") && source.endsWith("/");
        return copiesItsContents ? SETTINGS_DIRECTORY : lastSegmentOf(source);
    }

    private static boolean namesTheSettingsDirectory(String operand) {
        return lastSegmentOf(operand).equals(SETTINGS_DIRECTORY);
    }

    private static List<String> checkedOutPaths(List<String> arguments) {
        int index = 0;
        String directory = null;
        while (index < arguments.size() && arguments.get(index).startsWith("-")) {
            if (arguments.get(index).equals("-C") && index + 1 < arguments.size()) {
                directory = arguments.get(index + 1);
            }
            index += GIT_OPTIONS_WITH_VALUES.contains(arguments.get(index)) ? 2 : 1;
        }
        if (index >= arguments.size() || !CHECKOUTS.contains(arguments.get(index))) {
            return List.of();
        }
        String from = directory;
        return pathsAfter(arguments.subList(index + 1, arguments.size())).stream().map(path -> from == null ? path : inside(from, path)).toList();
    }

    private static List<String> pathsAfter(List<String> arguments) {
        List<String> paths = new ArrayList<>();
        int index = 0;
        while (index < arguments.size()) {
            String argument = arguments.get(index);
            if (CHECKOUT_OPTIONS_WITH_VALUES.contains(argument)) {
                index += 2;
                continue;
            }
            if (!argument.startsWith("-")) {
                paths.add(argument);
            }
            index++;
        }
        return paths;
    }

    private static boolean extracts(List<String> arguments) {
        return arguments.stream().anyMatch(argument -> TAR_EXTRACTIONS.contains(argument)
                || argument.startsWith("-") && !argument.startsWith("--") && argument.indexOf('x') > 0)
                || !arguments.isEmpty() && !arguments.getFirst().startsWith("-") && arguments.getFirst().indexOf('x') >= 0;
    }

    private static String extractionDirectoryOf(List<String> arguments) {
        for (int index = 0; index < arguments.size(); index++) {
            String argument = arguments.get(index);
            if (TAR_DIRECTORY.contains(argument) && index + 1 < arguments.size()) {
                return arguments.get(index + 1);
            }
            if (argument.startsWith(TAR_DIRECTORY_GIVEN)) {
                return argument.substring(TAR_DIRECTORY_GIVEN.length());
            }
        }
        return CURRENT_DIRECTORY;
    }

    private static String inside(String directory, String name) {
        return (directory.endsWith("/") ? directory : directory + "/") + name;
    }

    private static String lastSegmentOf(String path) {
        String trimmed = path.endsWith("/") && path.length() > 1 ? path.substring(0, path.length() - 1) : path;
        return trimmed.substring(trimmed.lastIndexOf('/') + 1);
    }

}
