package io.github.ythibos.edi.web.hook;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
class AfterTheAnswer implements HandlerInterceptor, AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(AfterTheAnswer.class);
    private static final String WORK = AfterTheAnswer.class.getName();

    private final ExecutorService inTurn = Executors.newSingleThreadExecutor(Thread.ofVirtual().name("after-the-answer").factory());

    void hand(HttpServletRequest request, Runnable work) {
        handedOn(request).add(work);
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception failure) throws IOException {
        if (request.getAttribute(WORK) instanceof Handed handed) {
            response.flushBuffer();
            inTurn.submit(handed::run);
        }
    }

    @Override
    public void close() {
        inTurn.shutdownNow();
    }

    private static Handed handedOn(HttpServletRequest request) {
        if (request.getAttribute(WORK) instanceof Handed handed) {
            return handed;
        }
        Handed handed = new Handed();
        request.setAttribute(WORK, handed);
        return handed;
    }

    private static void attempt(Runnable work) {
        try {
            work.run();
        } catch (RuntimeException failed) {
            LOG.warn("The work after a hook's answer failed: {}", failed.getMessage());
        }
    }

    private static final class Handed {

        private final List<Runnable> works = new ArrayList<>();

        void add(Runnable work) {
            works.add(work);
        }

        void run() {
            works.forEach(AfterTheAnswer::attempt);
        }
    }
}
