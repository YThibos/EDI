package io.github.ythibos.edi.domain.validation;

import static io.github.ythibos.edi.domain.validation.BriefPassages.BREAK;

import java.util.List;
import java.util.stream.Collectors;

public record EndToEndBrief(Validation validation, List<String> changedPaths, List<KeyedFinding> answered, String validationDirectory) {

    public EndToEndBrief {
        changedPaths = List.copyOf(changedPaths);
        answered = answered.stream().filter(keyed -> keyed.key().stage() == ReviewerKind.END_TO_END.stage()).toList();
    }

    public String text() {
        return String.join(BREAK, title(), theChange(), theAnswers(), BriefPassages.intentOf(validation), theEnvironment(), howToRunIt(),
                whatIsRefused(), whatToRaise(), BriefPassages.reportOf(ReviewerKind.END_TO_END, "")) + "\n";
    }

    private String title() {
        return "# The end-to-end run of " + validation.id() + " of " + validation.task().value() + ", round " + validation.round();
    }

    private String theChange() {
        return "## The change" + BREAK
                + "The change is every commit from `" + validation.baseCommit() + "`, where it leaves `" + validation.target() + "`, the branch its"
                + " request targets, to the head `" + validation.head() + "`.\n"
                + "This worktree is pinned at that head: read the change with `git log " + validation.outgoing() + "` and `git diff "
                + validation.outgoing() + "`.\n"
                + "The project's own checks passed at this head, so you run the project itself, as its user would.\n"
                + "The change touches these paths:" + BREAK
                + changedPaths.stream().map(path -> "- `" + path + "`").collect(Collectors.joining("\n"));
    }

    private String theAnswers() {
        if (answered.isEmpty()) {
            return "## Findings the worker answered" + BREAK + "No finding of an earlier end-to-end run was answered, so there is no answer to try.";
        }
        return "## Findings the worker answered" + BREAK
                + "The worker answered these findings of the rounds before.\n"
                + "Try each fix again: a fix that does not hold is a new finding.\n"
                + "A dismissal carries the worker's reason; when the fault still shows, raise it again with `\"raisedAgain\"` naming the dismissal's"
                + " key, and it goes to the captain, never back to the worker." + BREAK
                + answered.stream().map(BriefPassages::answerOf).collect(Collectors.joining("\n"));
    }

    private String theEnvironment() {
        return "## The throwaway environment" + BREAK
                + "- Everything the project runs against is made for this run and thrown away after it: its database, its files, its accounts and its"
                + " ports.\n"
                + "- Keep its data, its logs and your scripts under `" + validationDirectory + "`.\n"
                + "- Start a database of its own on a free port of 127.0.0.1, or as a file, and give the project its address; never use a database,"
                + " a service or a data directory that was there before you.\n"
                + "- Note the process id or the container name of everything you start, and stop each one by it before you report.\n"
                + "- git reaches no remote from this session, and no forge login is in its environment.";
    }

    private static String howToRunIt() {
        return "## How to run it" + BREAK
                + "- The project's own documentation at this head says how it is built, configured and started.\n"
                + "- Start the project, then exercise what the intent asks for and what the change touches, through the interface its user has: its"
                + " pages, its API or its command.\n"
                + "- Try the ordinary case first, then the edges the change brings in: empty, wrong and repeated input, and a restart where the change"
                + " keeps data.\n"
                + "- Look at what the project answered and stored, not only at whether it answered.\n"
                + "- Run what takes long in the background and wait for it.";
    }

    private static String whatIsRefused() {
        return "## What the guard refuses" + BREAK
                + "- Every git command but a read, every forge client and every edi command but `edi review report`.\n"
                + "- A file written with your file tools outside this worktree and the validation's directory.\n"
                + "- A program whose name the shell or its input fills in, such as `$TOOL` or `xargs nohup`; write its name or its path.\n"
                + "- An option before a program that `timeout`, `env`, `xargs`, a shell or their like runs, and the path of a script a shell runs, when the"
                + " shell fills it in; write it out, and quote a value you give `env`, as in `env DB=\"$DB\"`.\n"
                + "- A change to a variable that keeps git from every remote or a forge login from this session, such as `GIT_ALLOW_PROTOCOL` or"
                + " `GH_TOKEN`; run everything with them as they are.\n"
                + "- You publish nothing and fix nothing: what you change in this worktree is thrown away.";
    }

    private static String whatToRaise() {
        return "## What to raise" + BREAK
                + "- Raise each fault once, with what you did, what you expected and what happened, so that the author can repeat it, and with the file"
                + " and line where you know them.\n"
                + "- Raise only what this change brings in or makes worse.\n"
                + "- The action says who acts: `fix` when the author must change the code, `ask-captain` when only the captain can choose, and `note`"
                + " for what needs no action.\n"
                + "- When this machine keeps you from starting the project or from trying what the intent asks for, say what was missing in an"
                + " `ask-captain` finding, never in a report without findings.\n"
                + "- The severity says how much it matters: `error` for a fault that breaks the intent or the project, `warning` for one that weakens"
                + " them, and `info` for the rest.";
    }
}
