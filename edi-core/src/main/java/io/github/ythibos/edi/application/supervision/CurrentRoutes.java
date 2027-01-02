package io.github.ythibos.edi.application.supervision;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.DispatchRulesFile;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.application.authority.CaptainsWordEvidence;
import io.github.ythibos.edi.application.task.TaskPriorities;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.dispatch.CaptainOverride;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.ChosenRoute;
import io.github.ythibos.edi.domain.dispatch.Dispatch;
import io.github.ythibos.edi.domain.dispatch.DispatchRules;
import io.github.ythibos.edi.domain.dispatch.ModelRoster;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.CaptainsWord;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskPriority;

@Component
public class CurrentRoutes {

    private final DispatchRulesFile rulesFile;
    private final MachineProfile machine;
    private final TaskPriorities priorities;
    private final CaptainsWordEvidence captainsWord;

    public CurrentRoutes(DispatchRulesFile rulesFile, MachineProfile machine, TaskPriorities priorities, CaptainsWordEvidence captainsWord) {
        this.rulesFile = rulesFile;
        this.machine = machine;
        this.priorities = priorities;
        this.captainsWord = captainsWord;
    }

    public void readThePrioritiesOf(List<TaskId> tasks) {
        if (!tasks.isEmpty() && rules().urgentRouteIfNamed().isPresent()) {
            priorities.read(tasks);
        }
    }

    public void readThePriorityUnlessRead(TaskId task) {
        if (priorities.lastReadOf(task).isEmpty()) {
            readThePrioritiesOf(List.of(task));
        }
    }

    public ChosenRoute chosenFor(Task task, Dispatch dispatch) {
        return chosenFor(task, dispatch.category(), dispatch.captainsOverride());
    }

    public ChosenRoute chosenFor(Task task, CategoryId category, CaptainOverride captainsOverride) {
        return rules().routeFor(task.intake().projects(), category, task.intake().size(), priorities.of(task.id()), captainsOverride);
    }

    public ChosenRoute chosenForALaunchOf(Task task, Dispatch dispatch) {
        ChosenRoute chosen = chosenFor(task, dispatch);
        return urgentRouteAbove(chosen.route(), dispatch.category())
                .map(urgent -> allowedBelow(urgent, chosen, dispatch))
                .orElse(chosen);
    }

    public Optional<Route> urgentRouteAbove(Route route, CategoryId category) {
        return rules().urgentRouteAbove(route, category, roster());
    }

    public boolean isHeldBelowTheUrgentModel(Dispatch dispatch) {
        return dispatch.isHeldToAModelByTheCaptain() && urgentRouteAbove(dispatch.captainsOverride().route(), dispatch.category()).isPresent();
    }

    public Optional<CaptainsWord> wordForASmallerModelOn(TaskId task) {
        return captainsWord.saidForActOnTaskInAnySession(task, CaptainWordAct.SMALLER_MODEL);
    }

    private DispatchRules rules() {
        return rulesFile.validatedAgainst(roster());
    }

    private ModelRoster roster() {
        return machine.workers().models();
    }

    private ChosenRoute allowedBelow(Route urgent, ChosenRoute chosen, Dispatch dispatch) {
        Optional<TaskPriority> priority = priorities.lastReadOf(dispatch.task());
        if (priority.filter(read -> read != TaskPriority.URGENT).isPresent()) {
            return chosen;
        }
        return wordForTheOverrideOf(dispatch)
                .map(chosen::onTheWordOf)
                .orElseThrow(() -> priority.isPresent()
                        ? belowTheUrgentModel(dispatch.task(), chosen.route(), urgent)
                        : unreadablePriority(dispatch.task(), chosen.route(), urgent));
    }

    private Optional<CaptainsWord> wordForTheOverrideOf(Dispatch dispatch) {
        return dispatch.isHeldToAModelByTheCaptain() ? wordForASmallerModelOn(dispatch.task()) : Optional.empty();
    }

    private static Refusal belowTheUrgentModel(TaskId task, Route chosen, Route urgent) {
        CaptainWordAct act = CaptainWordAct.SMALLER_MODEL;
        return new Refusal(Rule.URGENT_MODEL, task + "'s item is urgent, and the captain's override runs it on " + chosen + ", below " + urgent
                + ", which the dispatch rules name for urgent work, so nothing was launched. Run it on " + urgent.model() + ", or, to " + act.sentence()
                + ", record the captain's word on it with edi captain said --task " + task + " --for " + act.word()
                + " --message <n>, or have the captain choose a dialog option that opens with " + act.word() + " and names " + task
                + " and no other task.");
    }

    private static Refusal unreadablePriority(TaskId task, Route chosen, Route urgent) {
        return new Refusal(Rule.URGENT_MODEL, "The priority of " + task + "'s item could not be read, and it would run on " + chosen + ", below " + urgent
                + ", which the dispatch rules name for urgent work, so nothing was launched. Trying again is enough once its repository answers.");
    }
}
