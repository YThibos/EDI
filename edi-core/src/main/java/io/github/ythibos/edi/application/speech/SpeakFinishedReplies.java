package io.github.ythibos.edi.application.speech;

import java.time.Instant;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.PersonalConfiguration;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.port.Speech;
import io.github.ythibos.edi.application.presence.PresenceQuery;
import io.github.ythibos.edi.domain.primary.Prompt;
import io.github.ythibos.edi.domain.primary.TurnStop;
import io.github.ythibos.edi.domain.reply.Reply;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.HeardReply;
import io.github.ythibos.edi.domain.speech.Hearing;
import io.github.ythibos.edi.domain.speech.SpeechSettings;
import io.github.ythibos.edi.domain.speech.SpokenReply;

@Service
public class SpeakFinishedReplies {

    private final Speech speech;
    private final PersonalConfiguration personal;
    private final PresenceQuery presence;
    private final ReplyHearings hearings;
    private final Clock clock;

    public SpeakFinishedReplies(Speech speech, PersonalConfiguration personal, PresenceQuery presence, ReplyHearings hearings, Clock clock) {
        this.speech = speech;
        this.personal = personal;
        this.presence = presence;
        this.hearings = hearings;
        this.clock = clock;
    }

    public void turnStopped(TurnStop stop) {
        if (stop.endsAReplyOfThePrimary()) {
            SpeechSettings settings = personal.speech();
            Hearing hearing = hearingOf(stop, settings);
            if (hearing.isHandedToSpeech()) {
                speech.speak(spokenWordsOf(stop.answer(), settings.delivery()), settings.delivery());
            }
            hearings.keep(new HeardReply(clock.now(), stop.kind(), hearing));
        }
    }

    public void messageArrived(Prompt prompt) {
        if (prompt.isTypedByTheCaptain()) {
            speech.stop();
        }
    }

    public void messageSettledAsTypedAt(Instant typedAt) {
        if (!hearings.handedAReplyToSpeechAfter(typedAt)) {
            speech.stop();
        }
    }

    private Hearing hearingOf(TurnStop stop, SpeechSettings settings) {
        Hearing hearing = settings.hearingOf(stop, presence.current(), clock.now());
        return hearing.isHandedToSpeech() ? hearingAmongReadings(stop, settings.delivery()) : hearing;
    }

    private Hearing hearingAmongReadings(TurnStop stop, Delivery delivery) {
        if (spokenWordsOf(stop.answer(), delivery).isSilent()) {
            return Hearing.REPLY_WITHOUT_WORDS;
        }
        return stop.answersTheCaptain() || !speech.isReading() ? Hearing.HANDED_TO_SPEECH : Hearing.ANOTHER_REPLY_BEING_READ;
    }

    private static SpokenReply spokenWordsOf(Reply reply, Delivery delivery) {
        return SpokenReply.of(reply, delivery.longest());
    }
}
