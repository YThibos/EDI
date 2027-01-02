package io.github.ythibos.edi.testing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.visor.VisorFile;
import io.github.ythibos.edi.domain.visor.Face;

public final class ObservedVisorFile extends VisorFile {

    private final BlockingQueue<Face> shown = new LinkedBlockingQueue<>();

    public ObservedVisorFile(EdiHome home) {
        super(home);
    }

    @Override
    public void show(Face face) {
        super.show(face);
        shown.add(face);
    }

    public void await(Face wanted) throws InterruptedException {
        List<Face> seen = new ArrayList<>();
        Face next;
        do {
            next = shown.poll(Patience.FOR_REAL_WORK.toSeconds(), TimeUnit.SECONDS);
            assertThat(next).as("%s is shown after %s", wanted, seen).isNotNull();
            seen.add(next);
        } while (next != wanted);
    }

    public List<Face> shownSoFar() {
        return List.copyOf(shown);
    }
}
