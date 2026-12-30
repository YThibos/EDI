package io.github.ythibos.edi.testing;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import io.github.ythibos.edi.application.speech.ReplyHearings;
import io.github.ythibos.edi.domain.speech.HeardReply;

public final class ObservedReplyHearings extends ReplyHearings {

    private final BlockingQueue<HeardReply> kept = new LinkedBlockingQueue<>();

    @Override
    public void keep(HeardReply reply, boolean toWhatTheCaptainTyped) {
        super.keep(reply, toWhatTheCaptainTyped);
        kept.add(reply);
    }

    public HeardReply nextKept() throws InterruptedException {
        HeardReply reply = kept.poll(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS);
        if (reply == null) {
            throw new AssertionError("No reply was judged within " + Patience.FOR_REAL_WORK + ".");
        }
        return reply;
    }
}
