package io.github.ythibos.edi.application.delivery;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.ythibos.edi.adapter.store.EventLog;
import io.github.ythibos.edi.application.port.Clock;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.StepCheck;
import io.github.ythibos.edi.domain.delivery.StepStanding.FailedItsCheck;
import io.github.ythibos.edi.domain.delivery.StepStanding.NotChecked;
import io.github.ythibos.edi.domain.delivery.StepStanding.PutBack;
import io.github.ythibos.edi.domain.delivery.StepStanding.PutOff;
import io.github.ythibos.edi.domain.delivery.StepStanding.Replaced;
import io.github.ythibos.edi.domain.delivery.StepStanding.TheCaptainsToDo;
import io.github.ythibos.edi.domain.delivery.StepStanding.TickedByTheCaptain;
import io.github.ythibos.edi.domain.delivery.StepStanding.TickedOnACheck;
import io.github.ythibos.edi.domain.delivery.StepStanding.Waiting;
import io.github.ythibos.edi.domain.delivery.StepStanding.WordGiven;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingChecked;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingNotChecked;
import io.github.ythibos.edi.domain.event.DomainEvent.StepAfterLandingPutBack;
import io.github.ythibos.edi.domain.rule.Rule;

@Service
public class CheckSteps {

    private final StepsAfterLanding stepsAfterLanding;
    private final EventLog events;
    private final Clock clock;
    private final TransactionTemplate transaction;

    public CheckSteps(StepsAfterLanding stepsAfterLanding, EventLog events, Clock clock, TransactionTemplate transaction) {
        this.stepsAfterLanding = stepsAfterLanding;
        this.events = events;
        this.clock = clock;
        this.transaction = transaction;
    }

    public StepCheck checked(CallKey.OfAStep step, String command, String answer, String verdict, Actor actor) {
        StepCheck check = StepCheck.reported(command, answer, verdict, clock.now());
        transaction.executeWithoutResult(_ -> {
            requireOneToCheck(step);
            events.record(new StepAfterLandingChecked(step.task(), step.number(), check), actor, check.at());
        });
        return check;
    }

    public void notChecked(CallKey.OfAStep step, String because, Actor actor) {
        if (because == null || because.isBlank()) {
            throw new Refusal(Rule.STEP_EVIDENCE, "Say why you could not check " + step + ", since the captain reads the reason beside it.");
        }
        transaction.executeWithoutResult(_ -> {
            requireOneToCheck(step);
            Instant now = clock.now();
            events.record(new StepAfterLandingNotChecked(step.task(), step.number(), because.strip(), now), actor, now);
        });
    }

    public void putBack(CallKey.OfAStep step, Actor actor) {
        transaction.executeWithoutResult(_ -> {
            if (!(stepsAfterLanding.standingOf(step) instanceof TickedOnACheck(StepCheck check))) {
                throw new Refusal(Rule.STEP_EVIDENCE, step + " was not ticked on a check, so there is nothing to put back.");
            }
            events.record(new StepAfterLandingPutBack(step.task(), step.number(), check), actor, clock.now());
        });
    }

    private void requireOneToCheck(CallKey.OfAStep step) {
        stepsAfterLanding.requireOpen(step.task(), step.number());
        whyItIsTheCaptainsAlone(step).ifPresent(why -> {
            throw new Refusal(Rule.STEP_EVIDENCE, why);
        });
    }

    private Optional<String> whyItIsTheCaptainsAlone(CallKey.OfAStep step) {
        return switch (stepsAfterLanding.standingOf(step)) {
            case PutBack _ -> Optional.of("The captain put " + step + " back on his list after your check, so leave it until he ticks it, or says do it to an ask for his word.");
            case TheCaptainsToDo _ -> Optional.of("The captain does " + step + " himself, so only his own tick closes it.");
            case PutOff _ -> Optional.of("The captain said not now to " + step + ", so leave it until he says do it.");
            case Waiting _, FailedItsCheck _, NotChecked _, WordGiven _, TickedByTheCaptain _, TickedOnACheck _, Replaced _ -> Optional.empty();
        };
    }
}
