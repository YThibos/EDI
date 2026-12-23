package io.github.ythibos.edi.domain.worker;

import java.time.Instant;

public sealed interface WorkerHealth {

    default boolean isDead() {
        return this instanceof Dead;
    }

    default boolean stillServes() {
        return switch (this) {
            case Starting _, Busy _, Idle _, Waiting _, LimitParked _, ContextFull _, StoppedOnAnError _ -> true;
            case Stopped _, LaunchFailed _, Finished _, Dead _ -> false;
        };
    }

    record Starting(Instant since) implements WorkerHealth {
    }

    record Busy(Instant since) implements WorkerHealth {
    }

    record Idle(Instant since) implements WorkerHealth {
    }

    record Waiting(Instant until) implements WorkerHealth {
    }

    record LimitParked(UsageLimit limit) implements WorkerHealth {
    }

    record ContextFull(Instant since) implements WorkerHealth {
    }

    record StoppedOnAnError(ErrorStop stop) implements WorkerHealth {
    }

    record Stopped(Instant at) implements WorkerHealth {
    }

    record LaunchFailed(Instant at) implements WorkerHealth {
    }

    record Finished() implements WorkerHealth {
    }

    record Dead(DeathCause cause) implements WorkerHealth {
    }
}
