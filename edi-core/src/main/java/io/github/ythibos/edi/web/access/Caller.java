package io.github.ythibos.edi.web.access;

import java.util.Optional;
import java.util.UUID;

import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.primary.Standing;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.worker.WorkerId;

public sealed interface Caller {

    String ATTRIBUTE = Caller.class.getName();

    static Caller holdingTheHomeToken(UUID session, Standing standing) {
        return session != null && standing == Standing.STANDBY ? new Standby(session) : new Primary(session);
    }

    default Actor actor() {
        return switch (this) {
            case Primary _, Standby _, Terminal _ -> Actor.PRIMARY;
            case WorkerCaller caller -> Actor.worker(caller.worker());
            case ReviewerCaller caller -> caller.kind().runsTheChange() ? Actor.endToEndSessionOf(caller.validation())
                    : Actor.reviewerOf(caller.validation());
            case Captain _ -> Actor.CAPTAIN;
        };
    }

    default void requirePrimary(String command) {
        requireThePrimaryOrTheTerminal(command);
        if (this instanceof Terminal terminal) {
            throw terminal.refused(command);
        }
    }

    default void requireThePrimaryOrTheTerminal(String command) {
        if (this instanceof WorkerCaller) {
            throw new NotPermitted(command + " is the primary's to run; a worker reports through edi status and reads edi inbox.");
        }
        if (this instanceof ReviewerCaller) {
            throw new NotPermitted(command + " is the primary's to run; " + ReviewerCaller.REACH);
        }
        if (this instanceof Captain) {
            throw new NotPermitted(command + " is the primary's to run; the console answers decisions and asks for re-checks.");
        }
        if (this instanceof Standby) {
            throw new NotPermitted("This session is standby: the captain typed last in another EDI session, which is the primary now, so "
                    + command + " is refused here and this session only reads; it becomes the primary again when the captain types in it.");
        }
    }

    default WorkerId requireWorker(String command) {
        return switch (this) {
            case WorkerCaller caller -> caller.worker();
            case Primary _, Standby _, Terminal _, Captain _, ReviewerCaller _ ->
                    throw new NotPermitted(command + " is a worker's command: it runs under the token a worker gets at launch.");
        };
    }

    default void requireTheHomeToken(String command) {
        if (this instanceof WorkerCaller || this instanceof ReviewerCaller || this instanceof Captain) {
            throw new NotPermitted(command + " runs under the EDI home's own token, in the captain's terminal or the primary session.");
        }
    }

    default void requireThePrimaryOrAWorker(String request) {
        if (this instanceof Captain) {
            throw new NotPermitted(request + " is recorded by the primary or a worker, never from the console.");
        }
        if (this instanceof ReviewerCaller) {
            throw new NotPermitted(request + " is recorded by the primary or a worker; " + ReviewerCaller.REACH);
        }
    }

    default void requireThePrimaryOrTheCaptain(String request) {
        if (this instanceof WorkerCaller) {
            throw new NotPermitted(request + " is the primary's and the captain's to read; a worker reads its brief and edi inbox.");
        }
        if (this instanceof ReviewerCaller) {
            throw new NotPermitted(request + " is the primary's and the captain's to read; " + ReviewerCaller.REACH);
        }
    }

    default void requireTheCaptain(String request) {
        if (!(this instanceof Captain)) {
            throw new NotPermitted(request + " is the captain's, given in the EDI console.");
        }
    }

    default AnswerChannel answeringChannel(String command) {
        if (this instanceof Captain) {
            return AnswerChannel.CONSOLE;
        }
        requirePrimary(command);
        return AnswerChannel.CHAT;
    }

    default Optional<UUID> claudeSession() {
        return switch (this) {
            case Primary primary -> Optional.ofNullable(primary.session());
            case Standby standby -> Optional.of(standby.session());
            case Terminal _, WorkerCaller _, ReviewerCaller _, Captain _ -> Optional.empty();
        };
    }

    default Optional<TaskId> task() {
        return this instanceof WorkerCaller caller ? Optional.of(caller.worker().task()) : Optional.empty();
    }

    default CallingSession callingSession() {
        return claudeSession().map(CallingSession::new).orElse(CallingSession.UNNAMED);
    }

    record Primary(UUID session) implements Caller {
    }

    record Standby(UUID session) implements Caller {
    }

    record Terminal() implements Caller {

        public NotPermitted refused(String command) {
            return new NotPermitted(Rule.PRIMARY_SESSION, command + " is refused: this call holds the EDI home's token but not the launch key edi up"
                    + " gave the primary session, so it comes from a terminal, a script or a test, never from the primary session or a worker."
                    + " A test or a validation runs against a throwaway EDI home of its own; the captain uses the primary session or the console."
                    + " A primary session opened before its launch key existed is reopened with edi up, or resumed with edi up --resume and its"
                    + " session id.");
        }
    }

    record WorkerCaller(WorkerId worker) implements Caller {
    }

    record ReviewerCaller(ValidationId validation, ReviewerKind kind) implements Caller {

        public static final String REACH = "a reviewer or an end-to-end session only answers its hooks and reports with edi review report.";
    }

    record Captain() implements Caller {
    }
}
