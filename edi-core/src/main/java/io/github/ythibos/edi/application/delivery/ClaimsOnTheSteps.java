package io.github.ythibos.edi.application.delivery;

import java.util.List;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.application.worker.WorkerContext.Workplace;
import io.github.ythibos.edi.domain.delivery.AsksOfTheCaptain;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.delivery.StepGap;
import io.github.ythibos.edi.domain.delivery.StepTextRules;
import io.github.ythibos.edi.domain.delivery.StepsAlreadyMet;
import io.github.ythibos.edi.domain.delivery.WalkThroughRewrite;
import io.github.ythibos.edi.domain.task.TaskId;

@Component
public class ClaimsOnTheSteps {

    private final StepsAfterLanding steps;
    private final StepFactReader facts;
    private final MachineProfile machine;

    public ClaimsOnTheSteps(StepsAfterLanding steps, StepFactReader facts, MachineProfile machine) {
        this.steps = steps;
        this.facts = facts;
        this.machine = machine;
    }

    List<String> gapsOf(Workplace workplace, DeliveryNote note) {
        if (!note.hasTheSectionAfterLanding()) {
            return List.of("the delivery note " + workplace.report() + " has no `## " + DeliveryNote.AFTER_THE_MERGE_HEADING
                    + "` section holding one numbered step per line, or the single line `" + DeliveryNote.NO_STEPS_LINE + "`");
        }
        TaskId task = workplace.task().id();
        return Stream.of(linesOutsideTheFormat(workplace, note), gapsOfEachStep(task, note), stepsAlreadyMet(task, note), stopsLeftOut(task, note), asksOf(note).gaps())
                .flatMap(List::stream).toList();
    }

    private static List<String> linesOutsideTheFormat(Workplace workplace, DeliveryNote note) {
        return note.linesOutsideTheStepsFormat().stream()
                .map(line -> "the `## " + DeliveryNote.AFTER_THE_MERGE_HEADING + "` section of the delivery note " + workplace.report() + " holds the line `"
                        + line + "`, which is neither a numbered step nor the single line `" + DeliveryNote.NO_STEPS_LINE + "`")
                .toList();
    }

    private List<String> gapsOfEachStep(TaskId task, DeliveryNote note) {
        return StepTextRules.gapsIn(note, steps.openBesideTheWalkThroughOf(task), steps.openStopsBeside(task)).stream().map(StepGap::inWords).toList();
    }

    private List<String> stepsAlreadyMet(TaskId task, DeliveryNote note) {
        return StepsAlreadyMet.gapsIn(note, facts.readingsOf(note.stepsAfterLanding()), steps.openStopsBeside(task)).stream().map(StepGap::inWords).toList();
    }

    private List<String> stopsLeftOut(TaskId task, DeliveryNote note) {
        return new WalkThroughRewrite(note, steps.openStopsBeside(task)).gaps();
    }

    private AsksOfTheCaptain asksOf(DeliveryNote note) {
        return new AsksOfTheCaptain(note, machine.walkThroughLimit());
    }
}
