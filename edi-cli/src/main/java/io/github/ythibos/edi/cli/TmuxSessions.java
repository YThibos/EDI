package io.github.ythibos.edi.cli;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

record TmuxSessions(Map<String, String> environment) {

    private static final List<String> EVERY_PANE = List.of("tmux", "list-panes", "-a", "-F", "#{pane_pid} #{session_name}");

    Optional<String> holding(long process) {
        Set<String> ancestry = ancestryOf(process);
        return panes().map(pane -> pane.split(" ", 2))
                .filter(pane -> pane.length == 2 && ancestry.contains(pane[0]))
                .map(pane -> pane[1])
                .findFirst();
    }

    List<String> clientJoining(String session) {
        return List.of("tmux", isInsideOne() ? "switch-client" : "attach-session", "-t", session);
    }

    String commandJoining(String session) {
        return String.join(" ", clientJoining(session));
    }

    private static Set<String> ancestryOf(long process) {
        return Stream.iterate(ProcessHandle.of(process), Optional::isPresent, handle -> handle.flatMap(ProcessHandle::parent))
                .flatMap(Optional::stream)
                .map(handle -> Long.toString(handle.pid()))
                .collect(Collectors.toSet());
    }

    private Stream<String> panes() {
        try {
            return LocalPrograms.outputUnder(environment, EVERY_PANE).lines();
        } catch (CommandFailure noServer) {
            return Stream.empty();
        }
    }

    private boolean isInsideOne() {
        String server = environment.get("TMUX");
        return server != null && !server.isBlank();
    }
}
