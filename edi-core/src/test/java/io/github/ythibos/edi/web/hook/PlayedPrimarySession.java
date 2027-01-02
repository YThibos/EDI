package io.github.ythibos.edi.web.hook;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.github.ythibos.edi.application.port.Speech;
import io.github.ythibos.edi.domain.speech.HeardReply;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.web.PresenterFixtures;
import io.github.ythibos.edi.web.access.Caller;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

final class PlayedPrimarySession implements AutoCloseable {

    private final JsonMapper json = new JsonMapper();
    private final AfterTheAnswer afterTheAnswer = new AfterTheAnswer();
    private final UUID session;
    private final TestHome home;
    private final HookController controller;

    PlayedPrimarySession(UUID session, TestHome home, Speech speech) {
        this.session = session;
        this.home = home;
        this.controller = new HookController(home.workerHooks(), home.reportReview(), home.primaryHooks(), home.guardToolCall(), new MessageNotes(List.of()),
                null, home.sessionStartDigest(), PresenterFixtures.sessionStartDigestText(), home.undeliveredAnswers(), home.speakFinishedReplies(speech),
                home.showTheMessageReadOn(home.showTheVisor()), home.checkTheExchange(), afterTheAnswer, json);
    }

    void prompt(String promptId, String text) throws Exception {
        hook("user-prompt-submit", payload(promptId).put("prompt", text));
    }

    void answerADialog(String promptId, String question, String answer) throws Exception {
        ObjectNode payload = payload(promptId).put("tool_name", "AskUserQuestion");
        payload.set("tool_response", json.valueToTree(Map.of("answers", Map.of(question, answer))));
        hook("post-tool-use", payload);
    }

    HeardReply stop(String promptId, String reply) throws Exception {
        home.listenForWakesIn(session);
        stopWithoutWaiting(promptId, reply);
        return home.replyHearings().nextKept();
    }

    ResponseEntity<String> stopWithoutWaiting(String promptId, String reply) throws Exception {
        return hook("stop", payload(promptId).put("last_assistant_message", reply));
    }

    @Override
    public void close() {
        afterTheAnswer.close();
    }

    private ResponseEntity<String> hook(String event, ObjectNode payload) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/hooks/" + event);
        ResponseEntity<String> answered = controller.hook(event, payload, new Caller.Primary(session), null, null, null, request);
        afterTheAnswer.afterCompletion(request, new MockHttpServletResponse(), controller, null);
        return answered;
    }

    private ObjectNode payload(String promptId) {
        ObjectNode payload = json.createObjectNode().put("session_id", session.toString());
        return promptId == null ? payload : payload.put("prompt_id", promptId);
    }
}
