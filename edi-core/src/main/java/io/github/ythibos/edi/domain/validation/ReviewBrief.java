package io.github.ythibos.edi.domain.validation;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public record ReviewBrief(Validation validation, List<String> changedPaths, ReviewRules rules) {

    private static final String BREAK = "\n\n";

    public ReviewBrief {
        changedPaths = List.copyOf(changedPaths);
    }

    public String text() {
        return String.join(BREAK, title(), theChange(), theIntent(), theReviewRules(), howToJudge(), howToReport()) + "\n";
    }

    private String title() {
        return "# The review of " + validation.id() + " of " + validation.task().value();
    }

    private String theChange() {
        return "## The change" + BREAK
                + "The change is every commit from `" + validation.baseCommit() + "`, where it leaves `" + validation.target() + "`, the branch its request"
                + " targets, to the head `" + validation.head() + "`.\n"
                + "This worktree is pinned at that head: read the change with `git log " + validation.outgoing() + "` and `git diff "
                + validation.outgoing() + "`, and read any file of the head to judge it in its context.\n"
                + "It changes these paths:" + BREAK
                + changedPaths.stream().map(path -> "- `" + path + "`").collect(Collectors.joining("\n"));
    }

    private String theIntent() {
        return "## What the change is judged against" + BREAK
                + "The captain's intent, the spec and the craft rules the change must meet, as the worker's brief states them:" + BREAK
                + validation.intent().text().strip();
    }

    private String theReviewRules() {
        List<ReviewRules.Section> applying = rules.applyingTo(changedPaths);
        if (applying.isEmpty()) {
            return "## The project's review rules" + BREAK + "No section of the project's `" + ReviewRules.FILE + "` applies to this change, so the"
                    + " intent and its craft rules are the whole ruleset.";
        }
        return "## The project's review rules" + BREAK
                + "These are the sections of the project's `" + ReviewRules.FILE + "` at commit `" + Objects.requireNonNullElse(rules.commit(), "unknown")
                + "` that apply to the changed paths; each holds for the paths its heading names, and `Everywhere` for every path, documentation"
                + " included." + BREAK
                + applying.stream().map(section -> "### " + section.heading() + BREAK + section.rules()).collect(Collectors.joining(BREAK));
    }

    private static String howToJudge() {
        return "## How to judge" + BREAK
                + "- Judge the whole change against the intent and every rule above, and only the change: a fault the change did not bring in is no"
                + " finding unless the change makes it worse.\n"
                + "- Check that the documentation the rules name follows the change: a decision changed in code without its record, or a record"
                + " that no longer says what the code does, is a finding.\n"
                + "- Read, never build, test or run the project: Verify runs the project's checks in this worktree while you review, and the"
                + " guard refuses any write.\n"
                + "- Your shell runs only reading programs, such as git's reading subcommands, cat, grep, sed and awk, and edi review report:"
                + " the guard refuses any other program, a program given by a path, a variable assignment and a word the shell expands,"
                + " such as `$(...)`, `$name` or an unquoted `*`, so quote what you mean literally.\n"
                + "- Raise each fault once, with the file and line where it has one, and say what is wrong and why, never how you would rewrite it.\n"
                + "- The action says who acts: `fix` when the author must change the code, `ask-captain` when only the captain can choose, such as"
                + " a question of scope, of the intent or of a trade-off, and `note` for what needs no action.\n"
                + "- The severity says how much it matters: `error` for a fault that breaks the intent, a rule or the code, `warning` for one that"
                + " weakens them, and `info` for the rest.";
    }

    private static String howToReport() {
        return "## How to report" + BREAK
                + "Report once, when the review is complete, by sending JSON on standard input to `edi review report --findings -`, in one"
                + " Bash command that ends with a here-document under a quoted delimiter, the only here-document the guard lets through:" + BREAK
                + "```bash\n"
                + "edi review report --findings - <<'EOF'\n"
                + "{\"findings\": [{\"severity\": \"error\", \"file\": \"src/Example.java\", \"line\": 12, \"description\": \"What is wrong, and why.\","
                + " \"action\": \"fix\"}]}\n"
                + "EOF\n"
                + "```" + BREAK
                + "- `severity` is `error`, `warning` or `info`; `action` is `fix`, `ask-captain` or `note`; `description` is required.\n"
                + "- `file` is a path relative to the worktree, and `line` a line of it numbered from 1; leave both out for a finding without a"
                + " place.\n"
                + "- A change with no finding is reported with `{\"findings\": []}`.\n"
                + "- A report the core refuses names the field it refused; correct it and report again.\n"
                + "- Once the core accepts the report, your review is over, and I close this session.";
    }
}
