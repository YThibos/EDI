package io.github.ythibos.edi.speech;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import io.github.ythibos.edi.speech.playback.Playback;
import io.github.ythibos.edi.speech.playback.Player;
import io.github.ythibos.edi.testing.Patience;

final class StandInPlayer implements Player {

    private final BlockingQueue<String> heard = new LinkedBlockingQueue<>();
    private final boolean holdsEachSound;

    private StandInPlayer(boolean holdsEachSound) {
        this.holdsEachSound = holdsEachSound;
    }

    static StandInPlayer playingAtOnce() {
        return new StandInPlayer(false);
    }

    static StandInPlayer holdingEachSoundUntilStopped() {
        return new StandInPlayer(true);
    }

    String next() throws InterruptedException {
        return heard.poll(Patience.FOR_REAL_WORK.toMillis(), TimeUnit.MILLISECONDS);
    }

    boolean heardNothingMore() {
        return heard.isEmpty();
    }

    @Override
    public Playback start(int sampleRate) {
        heard.add("start at " + sampleRate + " Hz");
        return new StandInPlayback();
    }

    private final class StandInPlayback implements Playback {

        private final CountDownLatch stopped = new CountDownLatch(1);

        @Override
        public void play(double[] samples) {
            heard.add("play " + samples.length + " samples");
            if (holdsEachSound) {
                awaitTheStop();
            }
        }

        @Override
        public void finish() {
            heard.add("finish");
        }

        @Override
        public void stop() {
            heard.add("stop");
            stopped.countDown();
        }

        private void awaitTheStop() {
            try {
                stopped.await();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            throw new SpeechFailure("the stand-in player was stopped");
        }
    }
}
