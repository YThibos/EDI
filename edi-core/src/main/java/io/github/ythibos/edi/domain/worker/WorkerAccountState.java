package io.github.ythibos.edi.domain.worker;

public record WorkerAccountState(boolean userExists, boolean groupExists, boolean ownerInGroup, boolean serviceInstalled, boolean serviceRunning) {

    public boolean isComplete() {
        return userExists && groupExists && ownerInGroup && serviceInstalled && serviceRunning;
    }
}
