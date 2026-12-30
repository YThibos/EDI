package io.github.ythibos.edi.web;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.application.rule.RuleReport.FiredRule;
import io.github.ythibos.edi.application.rule.RuleReportQuery;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.web.access.CallerFirings;

import jakarta.servlet.http.HttpServletRequest;

@Component
public class UnwrittenAnswers {

    private static final Duration SHOWN_IN_THE_SITREP_FOR = Duration.ofDays(1);

    private final CallerFirings firings;
    private final RuleReportQuery rules;
    private final Clock clock;

    public UnwrittenAnswers(CallerFirings firings, RuleReportQuery rules, Clock clock) {
        this.firings = firings;
        this.rules = rules;
        this.clock = clock;
    }

    public void record(Object answer, Throwable unwritten) {
        String reason = reasonOf(answer, unwritten);
        theCallAnswered().ifPresentOrElse(call -> firings.refused(Rule.ANSWER_WRITTEN, call, reason),
                () -> firings.refusedOutsideACall(Rule.ANSWER_WRITTEN, reason));
    }

    public Optional<Recent> inTheLastDay() {
        return rules.since(clock.now().minus(SHOWN_IN_THE_SITREP_FOR)).fired().stream()
                .filter(fired -> fired.rule().equals(Rule.ANSWER_WRITTEN.id()))
                .findFirst()
                .map(UnwrittenAnswers::recentOf);
    }

    private static Optional<HttpServletRequest> theCallAnswered() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes call ? Optional.of(call.getRequest()) : Optional.empty();
    }

    private static String reasonOf(Object answer, Throwable unwritten) {
        return "The answer " + answer.getClass().getSimpleName() + " could not be written as JSON: " + unwritten.getClass().getSimpleName() + ": "
                + unwritten.getMessage();
    }

    private static Recent recentOf(FiredRule fired) {
        return new Recent(fired.fired(), fired.lastFired());
    }

    public record Recent(long answers, Instant last) {
    }
}
