package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Optional;

public record WalkThroughRewrite(DeliveryNote note, List<StepAfterLanding> openStops) {

    public WalkThroughRewrite {
        openStops = List.copyOf(openStops);
    }

    public List<String> gaps() {
        return openStops.stream().filter(stop -> !accountsFor(stop)).map(WalkThroughRewrite::leftOutWithoutAReason).toList();
    }

    public List<StepAfterLanding> replacedStops() {
        return note.statesTheStepsAfterLanding() ? openStops.stream().filter(this::accountsFor).toList() : List.of();
    }

    public Optional<String> reasonToLeaveOut(StepAfterLanding stop) {
        return keeps(stop) ? Optional.empty() : note.stopsLeftOut().reasonFor(stop);
    }

    private boolean accountsFor(StepAfterLanding stop) {
        return keeps(stop) || note.stopsLeftOut().reasonFor(stop).isPresent();
    }

    private boolean keeps(StepAfterLanding stop) {
        return note.stepsAfterLanding().stream().filter(step -> step.kind().isAStop()).anyMatch(stop.written()::asksTheSameAs);
    }

    private static String leftOutWithoutAReason(StepAfterLanding stop) {
        return "the note leaves out the open stop " + CodeSpans.around(stop.call().toString()) + " of the ticket's walk-through, \"" + stop.wording()
                + "\", without a reason, so repeat it word for word as a `Look` under `## " + DeliveryNote.AFTER_THE_MERGE_HEADING
                + "` when it still needs the captain's eyes, or say why it does not under `## " + StopsLeftOut.HEADING + "`, as in \"- "
                + CodeSpans.around(stop.call().toString()) + ": step 2 shows the same screen\"";
    }
}
