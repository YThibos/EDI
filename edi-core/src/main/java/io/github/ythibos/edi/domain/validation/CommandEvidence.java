package io.github.ythibos.edi.domain.validation;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public record CommandEvidence(VerifyCommand command, String log, Instant started, Integer exit, Duration duration) {

    private static final int SUCCESS = 0;
    private static final long SECONDS_IN_A_MINUTE = 60;

    public CommandEvidence {
        Objects.requireNonNull(command, "Evidence is the evidence of a command.");
        if (log == null || log.isBlank()) {
            throw new IllegalArgumentException("The evidence of " + command.check().words() + " names its log.");
        }
        if (exit != null && (started == null || duration == null)) {
            throw new IllegalArgumentException("The exit of " + command.check().words() + " is recorded with its start and duration.");
        }
    }

    public static CommandEvidence planned(VerifyCommand command, String log) {
        return new CommandEvidence(command, log, null, null, null);
    }

    public CommandEvidence startedAt(Instant at) {
        return new CommandEvidence(command, log, at, null, null);
    }

    public CommandEvidence exitedWith(int code, Instant at) {
        return new CommandEvidence(command, log, started, code, Duration.between(started, at));
    }

    public boolean isRecorded() {
        return exit != null;
    }

    public boolean passed() {
        return isRecorded() && exit == SUCCESS;
    }

    public Optional<Instant> endedAt() {
        return isRecorded() ? Optional.of(started.plus(duration)) : Optional.empty();
    }

    public String durationInWords() {
        if (duration == null) {
            return "";
        }
        long seconds = duration.toSeconds();
        return seconds < SECONDS_IN_A_MINUTE ? seconds + "s" : seconds / SECONDS_IN_A_MINUTE + "m " + seconds % SECONDS_IN_A_MINUTE + "s";
    }
}
