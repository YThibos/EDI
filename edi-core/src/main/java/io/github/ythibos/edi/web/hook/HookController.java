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
import io.github.ythibos.edi.application.exchange.CheckTheExchange;
import io.github.ythibos.edi.application.primary.OpenTheSitrepAtSessionStart;
import io.github.ythibos.edi.application.primary.PrimaryHooks;
import io.github.ythibos.edi.application.primary.SessionStartDigest;
import io.github.ythibos.edi.application.primary.SessionStartDigestQuery;
import io.github.ythibos.edi.application.primary.ShowTheMessageRead;
import io.github.ythibos.edi.application.speech.SpeakFinishedReplies;
import io.github.ythibos.edi.application.validation.ReportReview;
import io.github.ythibos.edi.application.worker.GuardToolCall;
import io.github.ythibos.edi.application.worker.HookAnswer;
import io.github.ythibos.edi.application.worker.ToolCall;
import io.github.ythibos.edi.application.worker.WorkerHooks;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.authority.TypedMessage;
import io.github.ythibos.edi.domain.primary.LaunchOrigin;
import io.github.ythibos.edi.domain.primary.Prompt;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.primary.SessionStart;
import io.github.ythibos.edi.domain.primary.TurnEnd;
import io.github.ythibos.edi.domain.primary.TurnStop;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.validation.ValidationId;
import io.github.ythibos.edi.domain.worker.WorkerId;
import io.github.ythibos.edi.web.access.Caller;
import io.github.ythibos.edi.web.access.NotPermitted;
import io.github.ythibos.edi.web.console.ConsoleAddress;
import io.github.ythibos.edi.web.primary.SessionStartDigestText;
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
    private final MessageNotes notes;
    private final OpenTheSitrepAtSessionStart sitrep;
    private final SessionStartDigestQuery digests;
    private final SessionStartDigestText digestText;
    private final UndeliveredAnswersQuery undeliveredAnswers;
    private final SpeakFinishedReplies replies;
    private final ShowTheMessageRead visor;
    private final CheckTheExchange exchange;
    private final AfterTheAnswer afterTheAnswer;
    private final JsonMapper json;

    HookController(WorkerHooks workerHooks, ReportReview reviews, PrimaryHooks primaryHooks, GuardToolCall guard, MessageNotes notes,
            OpenTheSitrepAtSessionStart sitrep, SessionStartDigestQuery digests, SessionStartDigestText digestText,
            UndeliveredAnswersQuery undeliveredAnswers, SpeakFinishedReplies replies, ShowTheMessageRead visor, CheckTheExchange exchange, AfterTheAnswer afterTheAnswer,
            JsonMapper json) {
        this.workerHooks = workerHooks;
        this.reviews = reviews;
        this.primaryHooks = primaryHooks;
        this.guard = guard;
        this.notes = notes;
        this.sitrep = sitrep;
        this.digests = digests;
        this.digestText = digestText;
        this.undeliveredAnswers = undeliveredAnswers;
        this.replies = replies;
        this.visor = visor;
        this.exchange = exchange;
        this.afterTheAnswer = afterTheAnswer;
        this.json = json;
    }

    @PostMapping(value = "/api/hooks/{event}", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> hook(@PathVariable String event, @RequestBody JsonNode payload, Caller caller,
            @RequestHeader(value = "EDI-Claude-Pid", required = false) Long claudePid,
            @RequestHeader(value = "EDI-Claude-Project-Dir", required = false) String projectDirectory, @RequestParam(required = false) String launch,
            HttpServletRequest request) {
        HookEvent hook = HookEvent.named(event);
        return switch (caller) {
            case Caller.WorkerCaller worker -> rendered(workerHook(hook, worker.worker(), payload));
            case Caller.ReviewerCaller reviewer -> rendered(reviewerHook(hook, reviewer, payload));
            case Caller.Primary _, Caller.Standby _ -> primaryHook(hook, payload,
                    new PrimaryCall(claudePid, projectDirectory, ConsoleAddress.servedTo(request), originOf(launch), request));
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

    private HookAnswer reviewerHook(HookEvent hook, Caller.ReviewerCaller reviewer, JsonNode payload) {
        ValidationId validation = reviewer.validation();
        return switch (hook) {
            case SESSION_START, USER_PROMPT_SUBMIT -> reviews.sessionSeen(validation, textIn(payload, "transcript_path"));
            case PRE_TOOL_USE -> reviewer.kind().runsTheChange() ? guard.checkForEndToEndSession(validation, toolCallIn(payload))
                    : guard.checkForReviewer(validation, toolCallIn(payload));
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
            case USER_PROMPT_SUBMIT -> promptSubmitted(sessionIn(payload), promptIdIn(payload), payload.path("prompt").asString(""),
                    textIn(payload, "transcript_path"), call);
            case PRE_TOOL_USE -> toolCalled(payload, call.request());
            case POST_TOOL_USE -> rendered(toolUsed(sessionIn(payload), payload));
            case STOP -> rendered(turnStopped(sessionIn(payload), payload, call.request()));
            case STOP_FAILURE -> rendered(turnFailed(sessionIn(payload), payload, call.request()));
            case NOTIFICATION -> rendered(primaryHooks.notified(sessionIn(payload), textIn(payload, "notification_type")));
            case SESSION_END -> rendered(sessionEnded(sessionIn(payload), payload, call));
        };
    }

    private ResponseEntity<String> sessionStarted(UUID session, Path projectDirectory, Long claudePid, SessionSource source, LaunchOrigin origin,
            URI console) {
        SessionStart start = primaryHooks.sessionStarted(session, claudePid, source);
        SessionStartDigest digest = digests.digestFor(session, projectDirectory);
        SessionStartDigest told = sitrep.openFor(session, start, origin, console).map(digest::withSitrep).orElse(digest);
        exchange.checkSoon();
        return asJson(additionalContext(HookEvent.SESSION_START, digestText.text(told)));
    }

    private ResponseEntity<String> promptSubmitted(UUID session, PromptId promptId, String text, String transcript, PrimaryCall call) {
        Prompt prompt = primaryHooks.promptSubmitted(session, call.claudePid(), promptId, text, transcript);
        List<TypedMessage> earlier = primaryHooks.notesClaimedIn(session);
        stopTheReadingsThatBeganBefore(earlier, call.request());
        afterTheAnswer.hand(call.request(), () -> replies.messageArrived(prompt));
        afterTheAnswer.hand(call.request(), () -> visor.messageArrived(prompt, promptId, transcript));
        return notes.forTheCaptainsMessages(session, withThePromptTheCaptainTyped(textsOf(earlier), prompt))
                .map(lines -> asJson(additionalContext(HookEvent.USER_PROMPT_SUBMIT, lines)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    private void stopTheReadingsThatBeganBefore(List<TypedMessage> settled, HttpServletRequest request) {
        settled.forEach(message -> afterTheAnswer.hand(request, () -> replies.messageSettledAsTypedAt(message.sentAt())));
    }

    private static List<String> withThePromptTheCaptainTyped(List<String> earlier, Prompt prompt) {
        return prompt.isTypedByTheCaptain() ? Stream.concat(earlier.stream(), Stream.of(prompt.text())).toList() : earlier;
    }

    private static List<String> textsOf(List<TypedMessage> messages) {
        return messages.stream().map(TypedMessage::text).toList();
    }

    private ResponseEntity<String> toolCalled(JsonNode payload, HttpServletRequest request) {
        UUID session = optionalSessionIn(payload);
        List<TypedMessage> settled = session == null ? List.of() : messagesSettledBeforeTheToolCall(session, payload);
        stopTheReadingsThatBeganBefore(settled, request);
        HookAnswer answer = guard.checkForPrimary(toolCallIn(payload), callingSessionIn(payload));
        return renderedWithTheNotesOf(textsOf(settled), session, answer);
    }

    private List<TypedMessage> messagesSettledBeforeTheToolCall(UUID session, JsonNode payload) {
        if (isASubagentsCall(payload)) {
            primaryHooks.messagesSettledLeavingTheirNotesOwed(session, textIn(payload, "transcript_path"));
            return List.of();
        }
        return messagesSettled(session, payload);
    }

    private static boolean isASubagentsCall(JsonNode payload) {
        return payload.hasNonNull("agent_id");
    }

    private List<TypedMessage> messagesSettled(UUID session, JsonNode payload) {
        return primaryHooks.messagesSettled(session, textIn(payload, "transcript_path"));
    }

    private HookAnswer turnStopped(UUID session, JsonNode payload, HttpServletRequest request) {
        settleTheMessagesAtTheEnd(session, payload, request);
        TurnStop stop = primaryHooks.stopping(session, promptIdIn(payload), new Reply(textIn(payload, "last_assistant_message")));
        afterTheAnswer.hand(request, () -> replies.turnStopped(stop));
        return answerTo(stop.end());
    }

    private void settleTheMessagesAtTheEnd(UUID session, JsonNode payload, HttpServletRequest request) {
        List<TypedMessage> settled = messagesSettled(session, payload);
        stopTheReadingsThatBeganBefore(settled, request);
        notes.actOnTheCaptainsMessages(session, textsOf(settled));
    }

    private HookAnswer answerTo(TurnEnd end) {
        return switch (end) {
            case ENDS -> HookAnswer.PROCEED;
            case CARRIES_THE_ANSWERS -> HookAnswer.blockTheStop(end.instruction() + "\n" + UndeliveredAnswerText.lines(undeliveredAnswers.waiting()));
            case LAYS_OUT_THE_REPLY, STARTS_THE_WAIT, LISTENS_WHILE_IDLE -> HookAnswer.blockTheStop(end.instruction());
        };
    }

    private HookAnswer toolUsed(UUID session, JsonNode payload) {
        return ASKS_THE_CAPTAIN.equals(payload.path("tool_name").asString(""))
                ? primaryHooks.dialogAnswered(session, promptIdIn(payload), DialogAnswers.in(payload))
                : HookAnswer.PROCEED;
    }

    private HookAnswer turnFailed(UUID session, JsonNode payload, HttpServletRequest request) {
        settleTheMessagesAtTheEnd(session, payload, request);
        return primaryHooks.stopFailed(session, textIn(payload, "transcript_path"));
    }

    private HookAnswer sessionEnded(UUID session, JsonNode payload, PrimaryCall call) {
        settleTheMessagesAtTheEnd(session, payload, call.request());
        return primaryHooks.sessionEnded(session, call.claudePid());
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

    private static PromptId promptIdIn(JsonNode payload) {
        return new PromptId(textIn(payload, "prompt_id"));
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

    private ResponseEntity<String> renderedWithTheNotesOf(List<String> settled, UUID session, HookAnswer answer) {
        Optional<String> lines = notes.forTheCaptainsMessages(session, settled);
        if (lines.isEmpty()) {
            return rendered(answer);
        }
        if (answer.verdict() == HookAnswer.Verdict.DENY_THE_TOOL) {
            return asJson(toolDenial(answer.reason(), lines.get()));
        }
        return asJson(additionalContext(HookEvent.PRE_TOOL_USE, lines.get()));
    }

    private ResponseEntity<String> rendered(HookAnswer answer) {
        return switch (answer.verdict()) {
            case PROCEED -> ResponseEntity.noContent().build();
            case BLOCK_THE_STOP -> asJson(json.createObjectNode().put("decision", "block").put("reason", answer.reason()));
            case DENY_THE_TOOL -> asJson(toolDenial(answer.reason(), ""));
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

    private ObjectNode toolDenial(String reason, String context) {
        ObjectNode output = json.createObjectNode();
        ObjectNode specific = output.putObject("hookSpecificOutput")
                .put("hookEventName", "PreToolUse")
                .put("permissionDecision", "deny")
                .put("permissionDecisionReason", reason);
        if (!context.isEmpty()) {
            specific.put("additionalContext", context);
        }
        return output;
    }

    private ResponseEntity<String> asJson(ObjectNode output) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(json.writeValueAsString(output));
    }

    private record PrimaryCall(Long claudePid, String projectDirectory, URI console, LaunchOrigin origin, HttpServletRequest request) {
    }
}
