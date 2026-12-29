package io.github.ythibos.edi.speech;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.speech.SpeakerReport.State;
import io.github.ythibos.edi.testing.Patience;

class SpeakerTest {

    private static final Duration NO_LIMIT_IN_SIGHT = Duration.ofHours(1);
    private static final int PAUSE = 6_720;

    private final BlockingQueue<RecitalEnd> ends = new LinkedBlockingQueue<>();

    @Test
    void speaksEachSentenceInTurnWithAPauseBetweenThemAndThenFallsIdle() throws InterruptedException {
        StandInPlayer player = StandInPlayer.playingAtOnce();
        try (Speaker speaker = speaker(StandInEngine.speakingAtOnce(), player, NO_LIMIT_IN_SIGHT)) {
            speaker.speak("The tests passed. Two workers wait.", SettledSpeech.DELIVERY);

            assertThat(nextEnd()).isEqualTo(RecitalEnd.FINISHED);
            assertThat(heardIn(player, 4)).containsExactly("start at 24000 Hz", "play 17 samples", "play " + (PAUSE + 17) + " samples", "finish");
            assertThat(speaker.report()).isEqualTo(new SpeakerReport(State.IDLE, "", 1));
        }
    }

    @Test
    void preparesTheNextSentenceWhileThisOnePlaysAndNoFurther() throws InterruptedException {
        StandInEngine engine = StandInEngine.speakingAtOnce();
        StandInPlayer player = StandInPlayer.holdingEachSoundUntilStopped();
        try (Speaker speaker = speaker(engine, player, NO_LIMIT_IN_SIGHT)) {
            speaker.speak("One is ready. Two is next. Three waits.", SettledSpeech.DELIVERY);

            assertThat(heardIn(player, 2)).containsExactly("start at 24000 Hz", "play 13 samples");
            assertThat(engine.nextSentenceAsked()).isEqualTo("One is ready.");
            assertThat(engine.nextSentenceAsked()).isEqualTo("Two is next.");
            assertThat(engine.wasAskedAnotherSentence()).isFalse();
            assertThat(speaker.report().state()).isEqualTo(State.SPEAKING);
        }
    }

    @Test
    void stopEndsThePlaybackAtOnceAndFallsIdle() throws InterruptedException {
        StandInPlayer player = StandInPlayer.holdingEachSoundUntilStopped();
        try (Speaker speaker = speaker(StandInEngine.speakingAtOnce(), player, NO_LIMIT_IN_SIGHT)) {
            speaker.speak("A long reply begins.", SettledSpeech.DELIVERY);
            assertThat(heardIn(player, 2)).containsExactly("start at 24000 Hz", "play 20 samples");

            SpeakerReport stopped = speaker.stop();

            assertThat(stopped).isEqualTo(new SpeakerReport(State.IDLE, "", 0));
            assertThat(player.next()).isEqualTo("stop");
            assertThat(nextEnd()).isEqualTo(RecitalEnd.STOPPED);
        }
    }

    @Test
    void aNewTextStopsTheOnePlaying() throws InterruptedException {
        StandInPlayer player = StandInPlayer.holdingEachSoundUntilStopped();
        try (Speaker speaker = speaker(StandInEngine.speakingAtOnce(), player, NO_LIMIT_IN_SIGHT)) {
            speaker.speak("The first reply.", SettledSpeech.DELIVERY);
            assertThat(heardIn(player, 2)).containsExactly("start at 24000 Hz", "play 16 samples");

            speaker.speak("The second reply.", SettledSpeech.DELIVERY);

            assertThat(nextEnd()).isEqualTo(RecitalEnd.STOPPED);
            assertThat(heardIn(player, 3)).containsExactly("stop", "start at 24000 Hz", "play 17 samples");
            assertThat(speaker.report().state()).isEqualTo(State.SPEAKING);
        }
    }

    @Test
    void dropsATextWhoseFirstAudioIsNotReadyWithinTheLimitAndSaysSo() throws InterruptedException {
        StandInEngine engine = StandInEngine.holdingEverySentence();
        StandInPlayer player = StandInPlayer.playingAtOnce();
        try (Speaker speaker = speaker(engine, player, Duration.ofSeconds(1))) {
            speaker.speak("This comes too late.", SettledSpeech.DELIVERY);

            RecitalEnd dropped = nextEnd();
            engine.allowEverySentence();

            assertThat(dropped.kind()).isEqualTo(RecitalEnd.Kind.DROPPED);
            assertThat(speaker.report()).isEqualTo(new SpeakerReport(State.DROPPED, "the first audio was not ready within 1 s, so the text was dropped", 0));
        }
        assertThat(player.heardNothingMore()).isTrue();
    }

    @Test
    void saysWhyATextFailed() throws InterruptedException {
        try (Speaker speaker = speaker(StandInEngine.failingWith("nothing to speak"), StandInPlayer.playingAtOnce(), NO_LIMIT_IN_SIGHT)) {
            speaker.speak("An invented sentence.", SettledSpeech.DELIVERY);

            assertThat(nextEnd()).isEqualTo(new RecitalEnd(RecitalEnd.Kind.FAILED, "nothing to speak"));
            assertThat(speaker.report()).isEqualTo(new SpeakerReport(State.FAILED, "nothing to speak", 0));
        }
    }

    @Test
    void countsEveryTextSpokenToItsEnd() throws InterruptedException {
        try (Speaker speaker = speaker(StandInEngine.speakingAtOnce(), StandInPlayer.playingAtOnce(), NO_LIMIT_IN_SIGHT)) {
            speaker.speak("The first reply.", SettledSpeech.DELIVERY);
            assertThat(nextEnd()).isEqualTo(RecitalEnd.FINISHED);
            speaker.speak("The second reply.", SettledSpeech.DELIVERY);
            assertThat(nextEnd()).isEqualTo(RecitalEnd.FINISHED);

            assertThat(speaker.report().spoken()).isEqualTo(2);
        }
    }

    @Test
    void aTextWithNothingToSayStopsTheOnePlayingAndStaysIdle() throws InterruptedException {
        StandInPlayer player = StandInPlayer.holdingEachSoundUntilStopped();
        try (Speaker speaker = speaker(StandInEngine.speakingAtOnce(), player, NO_LIMIT_IN_SIGHT)) {
            speaker.speak("Something to say.", SettledSpeech.DELIVERY);
            assertThat(heardIn(player, 2)).hasSize(2);

            assertThat(speaker.speak("  ", SettledSpeech.DELIVERY)).isEqualTo(new SpeakerReport(State.IDLE, "", 0));
            assertThat(nextEnd()).isEqualTo(RecitalEnd.STOPPED);
        }
    }

    private Speaker speaker(StandInEngine engine, StandInPlayer player, Duration staleAfter) {
        return new Speaker(engine, player, staleAfter, ends::add);
    }

    private RecitalEnd nextEnd() throws InterruptedException {
        return ends.poll(Patience.FOR_REAL_WORK.toMillis(), TimeUnit.MILLISECONDS);
    }

    private static List<String> heardIn(StandInPlayer player, int sounds) throws InterruptedException {
        List<String> heard = new ArrayList<>();
        for (int sound = 0; sound < sounds; sound++) {
            heard.add(player.next());
        }
        return heard;
    }
}
