package io.github.ythibos.edi.cli;

import java.util.concurrent.Callable;

import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Spec;

@Command(name = "said", description = "Records the captain's word in this session from a message they typed: on one task, on one plan, or on matters"
        + " that concern no single task, such as touching a secret.")
final class CaptainSaidCommand implements Callable<Integer> {

    private static final String DO_IT_YOURSELF = "do-it-yourself";

    @Mixin
    private CoreExchange core;

    @Mixin
    private CaptainsWordsCited words;

    @Spec
    private CommandSpec spec;

    @Option(names = "--task", paramLabel = "TASK", description = "The task the word is on: a task id, or the D number of its decision.")
    private String task;

    @Option(names = "--plan", paramLabel = "PLAN", description = "The plan the word is on, by its umbrella work key: it runs every slice of the plan at the"
            + " effort the plan names, for as long as the plan lasts, and lifts no task outside it.")
    private String plan;

    @Option(names = "--for", paramLabel = "ACT", description = "The one act this word is for: effort-above-high, which lets edi dispatch run this task,"
            + " or every slice of this plan at its effort, above high; smaller-model, on one task, which lets its urgent item run on a model below the one"
            + " for urgent work, on its relaunches too; or do-it-yourself, on one task or on none, which lets the primary do that one task"
            + " without a worker until it is done or dropped or the session ends. A word without it never lifts effort and never lets the primary do a task.")
    private String act;

    @Override
    public Integer call() {
        requireTheActOnATaskOrAPlan();
        return core.post("/api/captain/said", words.addedTo(new JsonBody(), core).with("task", task).with("plan", plan).with("for", act));
    }

    private void requireTheActOnATaskOrAPlan() {
        if (task != null && plan != null) {
            throw new ParameterException(spec.commandLine(), "A word is on one task or on one plan, so --task and --plan do not go together.");
        }
        if (act != null && !DO_IT_YOURSELF.equals(act) && task == null && plan == null) {
            throw new ParameterException(spec.commandLine(), "A word for one act is on one task or on one plan, so --for takes --task or --plan.");
        }
        if (plan != null && act == null) {
            throw new ParameterException(spec.commandLine(), "A word on a plan is for one act, so --plan takes --for.");
        }
    }
}
