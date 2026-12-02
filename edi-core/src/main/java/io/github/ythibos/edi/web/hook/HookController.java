package io.github.ythibos.edi.web.hook;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.decision.UndeliveredAnswersQuery;
import io.github.ythibos.edi.application.primary.OpenTheSitrepAtSessionStart;
import io.github.ythibos.edi.application.primary.PrimaryHooks;
import io.github.ythibos.edi.application.primary.SessionStartDigest;
import io.github.ythibos.edi.application.primary.SessionStartDigestQuery;
import io.github.ythibos.edi.application.spark.CatchSpark;
import io.github.ythibos.edi.application.validation.ReportReview;
import io.github.ythibos.edi.application.worker.GuardToolCall;
import io.github.ythibos.edi.application.worker.HookAnswer;
import io.github.ythibos.edi.application.worker.ToolCall;
import io.github.ythibos.edi.application.worker.WorkerHooks;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.primary.LaunchOrigin;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.primary.SessionStart;
import io.github.ythibos.edi.domain.primary.TurnEnd;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.web.access.Caller;
import io.github.ythibos.edi.web.access.NotPermitted;
import io.github.ythibos.edi.web.console.ConsoleAddress;
import io.github.ythibos.edi.web.presence.ReturnBriefText;
import io.github.ythibos.edi.web.primary.SessionStartDigestText;
import io.github.ythibos.edi.web.report.Reply;
import io.github.ythibos.edi.web.report.TurnReports;
import io.github.ythibos.edi.web.spark.SparkSentences;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import jakarta.servlet.http.HttpServletRequest;

@RestController
class HookController {

    private static final String LAUNCH = "startup";
    private static final String COMPACTION = "compact";
    private static final String EDI_UP = "edi-up";
    private static final String EDI_UP_WITHOUT_THE_BOARD = "edi-up-no-board";
    private static final String ASKS_THE_CAPTAIN = "AskUserQuestion";

    private final WorkerHooks workerHooks;
    private final ReportReview reviews;
    private final PrimaryHooks primaryHooks;
    private final GuardToolCall guard;
    private final CatchSpark catchSpark;
    private final OpenTheSitrepAtSessionStart sitrep;
    private final SessionStartDigestQuery digests;
    private final SessionStartDigestText digestText;
    private final ReturnBriefText returnBriefText;
    private final TurnReports turnReports;
    private final UndeliveredAnswersQuery undeliveredAnswers;
    private final JsonMapper json;

    HookController(WorkerHooks workerHooks, ReportReview reviews, PrimaryHooks primaryHooks, GuardToolCall guard, CatchSpark catchSpark,
            OpenTheSitrepAtSessionStart sitrep,
            SessionStartDigestQuery digests, SessionStartDigestText digestText, ReturnBriefText returnBriefText, TurnReports turnReports,
            UndeliveredAnswersQuery undeliveredAnswers, JsonMapper json) {
        this.workerHooks = workerHooks;
        this.reviews = reviews;
        this.primaryHooks = primaryHooks;
        this.guard = guard;
        this.catchSpark = catchSpark;
        this.sitrep = sitrep;
        this.digests = digests;
        this.digestText = digestText;
        this.returnBriefText = returnBriefText;
        this.turnReports = turnReports;
        this.undeliveredAnswers = undeliveredAnswers;
        this.json = json;
    }

    @PostMapping(value = "/api/hooks/{event}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> hook(@PathVariable String event, @RequestBody JsonNode payload, Caller caller,
            @RequestHeader(value = "EDI-Claude-Pid", required = false) Long claudePid,
            @RequestHeader(value = "EDI-Claude-Project-Dir", required = false) String projectDirectory, @RequestParam(required = false) Integer paneWidth,
            @RequestParam(required = false) String launch, HttpServletRequest request) {
        HookEvent hook = HookEvent.named(event);
        return switch (caller) {
            case Caller.WorkerCaller worker -> rendered(workerHook(hook, worker.worker(), payload));
            case Caller.ReviewerCaller reviewer -> rendered(reviewerHook(hook, reviewer.validation(), payload));
            case Caller.Primary _, Caller.Standby _ -> primaryHook(hook, payload,
                    new PrimaryCall(claudePid, projectDirectory, paneWidth, ConsoleAddress.servedTo(request), originOf(launch)));
            case Caller.Terminal terminal -> rendered(guardedOutsideThePrimarySession(hook, payload, terminal));
            case Caller.Captain _ -> throw new NotPermitted("Hooks come from Claude Code sessions, never from the console.");
        };
    }

    private HookAnswer workerHook(HookEvent hook, WorkerId worker, JsonNode payload) {
        return switch (hook) {
            case SESSION_START -> workerHooks.sessionStarted(worker, optionalSessionIn(payload), textIn(payload, "transcript_path"));
            case USER_PROMPT_SUBMIT -> workerHooks.promptSubmitted(worker, payload.path("prompt").asString(""), textIn(payload, "transcript_path"));
            case PRE_TOOL_USE -> guard.checkForWorker(worker, toolCallIn(payload));
            case POST_TOOL_USE -> HookAnswer.PROCEED;
            case STOP -> workerHooks.stopping(worker);
            case STOP_FAILURE -> workerHooks.stopFailed(worker, textIn(payload, "error"), textIn(payload, "transcript_path"));
            case NOTIFICATION -> workerHooks.notified(worker, textIn(payload, "notification_type"));
            case SESSION_END -> workerHooks.sessionEnded(worker, textIn(payload, "reason"));
        };
    }

    private HookAnswer reviewerHook(HookEvent hook, ValidationId validation, JsonNode payload) {
        return switch (hook) {
            case SESSION_START, USER_PROMPT_SUBMIT -> reviews.sessionSeen(validation, textIn(payload, "transcript_path"));
            case PRE_TOOL_USE -> guard.checkForReviewer(validation, toolCallIn(payload));
            case STOP -> reviews.stopping(validation);
            case STOP_FAILURE -> reviews.stopFailed(validation, textIn(payload, "error"), textIn(payload, "transcript_path"));
            case POST_TOOL_USE, NOTIFICATION, SESSION_END -> HookAnswer.PROCEED;
        };
    }

    private HookAnswer guardedOutsideThePrimarySession(HookEvent hook, JsonNode payload, Caller.Terminal terminal) {
        if (hook != HookEvent.PRE_TOOL_USE) {
            throw terminal.refused("The " + hook.word() + " hook");
        }
        return guard.checkForPrimary(toolCallIn(payload), CallingSession.UNNAMED);
    }

    private ResponseEntity<String> primaryHook(HookEvent hook, JsonNode payload, PrimaryCall call) {
        return switch (hook) {
            case SESSION_START -> sessionStarted(sessionIn(payload), projectDirectoryOf(call.projectDirectory(), payload), call.claudePid(), sourceOf(payload),
                    call.origin(), call.console());
            case USER_PROMPT_SUBMIT -> promptSubmitted(sessionIn(payload), payload.path("prompt").asString(""));
            case PRE_TOOL_USE -> rendered(guard.checkForPrimary(toolCallIn(payload), callingSessionIn(payload)));
            case POST_TOOL_USE -> rendered(toolUsed(sessionIn(payload), payload));
            case STOP -> turnEnded(sessionIn(payload), call.paneWidth(), Reply.of(textIn(payload, "last_assistant_message")));
            case STOP_FAILURE -> rendered(primaryHooks.stopFailed(sessionIn(payload), textIn(payload, "transcript_path")));
            case NOTIFICATION -> rendered(primaryHooks.notified(sessionIn(payload), textIn(payload, "notification_type")));
            case SESSION_END -> rendered(primaryHooks.sessionEnded(sessionIn(payload)));
        };
    }

    private ResponseEntity<String> sessionStarted(UUID session, Path projectDirectory, Long claudePid, SessionSource source, LaunchOrigin origin,
            URI console) {
        SessionStart start = primaryHooks.sessionStarted(session, claudePid, source);
        SessionStartDigest digest = digests.digestFor(session, projectDirectory);
        SessionStartDigest told = sitrep.openFor(session, start, origin, console).map(digest::withSitrep).orElse(digest);
        return asJson(additionalContext(HookEvent.SESSION_START, digestText.text(told)));
    }

    private ResponseEntity<String> promptSubmitted(UUID session, String prompt) {
        Optional<String> returnBrief = primaryHooks.promptSubmitted(session, prompt).map(returnBriefText::text);
        Optional<String> spark = catchSpark.fromTheCaptainsMessage(session, prompt).map(SparkSentences::caughtFromTheCaptainsMessage);
        return contextIfAny(HookEvent.USER_PROMPT_SUBMIT, Stream.of(returnBrief, spark).flatMap(Optional::stream).toList());
    }

    private ResponseEntity<String> turnEnded(UUID session, Integer paneWidth, Reply reply) {
        TurnEnd end = primaryHooks.stopping(session);
        return switch (end) {
            case ENDS -> rendered(HookAnswer.PROCEED);
            case CARRIES_THE_ANSWERS -> rendered(HookAnswer.blockTheStop(end.instruction() + "\n" + UndeliveredAnswerText.lines(undeliveredAnswers.waiting())));
            case STARTS_THE_WAIT -> rendered(HookAnswer.blockTheStop(end.instruction()));
            case SHOWS_THE_REPORT -> turnReports.shownAtTheStopOf(session, paneWidth, reply)
                    .map(this::shownToTheCaptain)
                    .orElseGet(() -> rendered(HookAnswer.PROCEED));
        };
    }

    private ResponseEntity<String> shownToTheCaptain(String report) {
        return asJson(json.createObjectNode().put("systemMessage", "\n" + report));
    }

    private ResponseEntity<String> contextIfAny(HookEvent hook, List<String> context) {
        return context.isEmpty() ? ResponseEntity.noContent().build() : asJson(additionalContext(hook, String.join("\n", context)));
    }

    private HookAnswer toolUsed(UUID session, JsonNode payload) {
        return ASKS_THE_CAPTAIN.equals(payload.path("tool_name").asString(""))
                ? primaryHooks.dialogAnswered(session, DialogAnswers.in(payload))
                : HookAnswer.PROCEED;
    }

    private static Path projectDirectoryOf(String forwarded, JsonNode payload) {
        return forwarded == null ? workingDirectoryIn(payload) : Path.of(URLDecoder.decode(forwarded, StandardCharsets.UTF_8));
    }

    private static Path workingDirectoryIn(JsonNode payload) {
        String cwd = textIn(payload, "cwd");
        return cwd == null ? null : Path.of(cwd);
    }

    private static SessionSource sourceOf(JsonNode payload) {
        return switch (String.valueOf(textIn(payload, "source"))) {
            case LAUNCH -> SessionSource.LAUNCH;
            case COMPACTION -> SessionSource.COMPACTION;
            default -> SessionSource.RESTART;
        };
    }

    private static LaunchOrigin originOf(String launch) {
        return switch (String.valueOf(launch)) {
            case EDI_UP -> LaunchOrigin.EDI_UP;
            case EDI_UP_WITHOUT_THE_BOARD -> LaunchOrigin.EDI_UP_WITHOUT_THE_BOARD;
            default -> LaunchOrigin.ELSEWHERE;
        };
    }

    private static CallingSession callingSessionIn(JsonNode payload) {
        UUID session = optionalSessionIn(payload);
        return session == null ? CallingSession.UNNAMED : new CallingSession(session);
    }

    private static UUID optionalSessionIn(JsonNode payload) {
        return payload.path("session_id").isString() ? sessionIn(payload) : null;
    }

    private static String textIn(JsonNode payload, String field) {
        return payload.path(field).asString(null);
    }

    private static ToolCall toolCallIn(JsonNode payload) {
        JsonNode input = payload.path("tool_input");
        String file = input.path("file_path").asString(input.path("notebook_path").asString(null));
        String searched = input.path("path").asString(null);
        return new ToolCall(payload.path("tool_name").asString(""), input.path("command").asString(null), file == null ? searched : file,
                workingDirectoryIn(payload), input.path("pattern").asString(null), DialogAnswers.areFilledIn(input));
    }

    private ResponseEntity<String> rendered(HookAnswer answer) {
        return switch (answer.verdict()) {
            case PROCEED -> ResponseEntity.noContent().build();
            case BLOCK_THE_STOP -> asJson(json.createObjectNode().put("decision", "block").put("reason", answer.reason()));
            case DENY_THE_TOOL -> asJson(toolDenial(answer.reason()));
        };
    }

    private static UUID sessionIn(JsonNode payload) {
        String session = payload.path("session_id").asString("");
        try {
            return UUID.fromString(session);
        } catch (IllegalArgumentException malformed) {
            throw new IllegalArgumentException("A hook names its Claude Code session id, and \"" + session + "\" is none.");
        }
    }

    private ObjectNode additionalContext(HookEvent hook, String context) {
        ObjectNode output = json.createObjectNode();
        output.putObject("hookSpecificOutput").put("hookEventName", hook.claudeCodeName()).put("additionalContext", context);
        return output;
    }

    private ObjectNode toolDenial(String reason) {
        ObjectNode output = json.createObjectNode();
        output.putObject("hookSpecificOutput")
                .put("hookEventName", "PreToolUse")
                .put("permissionDecision", "deny")
                .put("permissionDecisionReason", reason);
        return output;
    }

    private ResponseEntity<String> asJson(ObjectNode output) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(json.writeValueAsString(output));
    }

    private record PrimaryCall(Long claudePid, String projectDirectory, Integer paneWidth, URI console, LaunchOrigin origin) {
    }
}
