package io.github.ythibos.edi.cli;

import java.util.UUID;

record OpenCopy(UUID session, long process, String commandReachingIt) {

    String refusalOfASecondOne() {
        return "Session " + session + " is already open in process " + process + ", so edi up opens no second copy of it. " + wayToReachIt()
                + ", or close it there and run edi up --resume " + session + " again.";
    }

    private String wayToReachIt() {
        return commandReachingIt == null
                ? "No tmux session this terminal sees holds it: type in the terminal it was opened in"
                : "Reach it with " + commandReachingIt;
    }
}
