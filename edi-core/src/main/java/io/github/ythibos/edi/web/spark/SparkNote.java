package io.github.ythibos.edi.web.spark;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.spark.CatchSpark;
import io.github.ythibos.edi.web.hook.MessageNote;
import io.github.ythibos.edi.web.hook.MessageNotePlace;

@Component
class SparkNote implements MessageNote {

    private final CatchSpark catchSpark;

    SparkNote(CatchSpark catchSpark) {
        this.catchSpark = catchSpark;
    }

    @Override
    public int place() {
        return MessageNotePlace.SPARK;
    }

    @Override
    public boolean actsWithoutBeingTold() {
        return true;
    }

    @Override
    public Optional<String> lineFor(UUID session, String message) {
        return catchSpark.fromTheCaptainsMessage(session, message).map(SparkSentences::caughtFromTheCaptainsMessage);
    }
}
