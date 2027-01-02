package io.github.ythibos.edi.application.fleet;

import java.util.List;

import io.github.ythibos.edi.domain.delivery.OpenAsk;
import io.github.ythibos.edi.domain.task.Task;

public record AskWaiting(Task task, OpenAsk ask, List<String> goodToKnow) {

    public AskWaiting {
        goodToKnow = List.copyOf(goodToKnow);
    }
}
