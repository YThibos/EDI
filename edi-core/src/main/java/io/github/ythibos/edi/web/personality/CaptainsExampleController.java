package io.github.ythibos.edi.web.personality;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.personality.ExampleQuery;
import io.github.ythibos.edi.application.personality.KeepExamples;
import io.github.ythibos.edi.domain.personality.CaptainsExamples;
import io.github.ythibos.edi.domain.personality.ExampleChange;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class CaptainsExampleController {

    private static final String EXAMPLES = "/api/personality/examples";
    private static final String COMMAND = "edi personality example";

    private final ExampleQuery query;
    private final KeepExamples keeping;

    CaptainsExampleController(ExampleQuery query, KeepExamples keeping) {
        this.query = query;
        this.keeping = keeping;
    }

    @GetMapping(path = EXAMPLES, produces = MediaType.TEXT_PLAIN_VALUE)
    CaptainsExamples examples(Caller caller) {
        caller.requirePrimary(COMMAND + " list");
        return query.examples();
    }

    @PostMapping(path = EXAMPLES, produces = MediaType.TEXT_PLAIN_VALUE)
    ExampleChange keep(@RequestBody ExampleRequest request, Caller caller) {
        caller.requirePrimary(COMMAND + " add");
        return keeping.keep(request.saidByTheCaptain(), request.replyThatFit(), request.traitsShown(), request.moodNamed());
    }

    @PostMapping(path = EXAMPLES + "/{number}/forget", produces = MediaType.TEXT_PLAIN_VALUE)
    ExampleChange forget(@PathVariable int number, Caller caller) {
        caller.requirePrimary(COMMAND + " forget");
        return keeping.forget(number);
    }
}
