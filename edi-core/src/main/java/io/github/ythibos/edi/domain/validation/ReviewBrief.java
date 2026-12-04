package io.github.ythibos.edi.domain.validation;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record ReviewBrief(Validation validation, List<String> changedPaths, ReviewRules rules, List<KeyedFinding> answered) {

    private static final String BREAK = "\n\n";

    public ReviewBrief {
        changedPaths = List.copyOf(changedPaths);
        answered = List.copyOf(answered);
    }

    public String text() {
        return String.join(BREAK, title(), theChange(), theAnswers(), theIntent(), theReviewRules(), howToJudge(), howToReport()) + "\n";
    }

    private String title() {
        return "# The review of " + validation.id() + " of " + validation.task().value() + ", round " + validation.round();
    }

    private String theChange() {
        return "## The change" + BREAK
                + whatToRead()
                + "Read any file of the head to judge it in its context.\n"
                + "What you read changes these paths:" + BREAK
                + changedPaths.stream().map(path -> "- `" + path + "`").collect(Collectors.joining("\n"));
    }

    private String whatToRead() {
        ReviewScope scope = validation.scope();
        return switch (scope.kind()) {
            case WHOLE_CHANGE -> theWholeChange();
            case DELTA -> theDeltaFrom(scope.from());
            case CONFLICT_FIX -> theConflictFix(scope.from(), scope.mergingCommit());
        };
    }

    private String theWholeChange() {
        return "The change is every commit from `" + validation.baseCommit() + "`, where it leaves `" + validation.target() + "`, the branch its"
                + " request targets, to the head `" + validation.head() + "`.\n"
                + "This worktree is pinned at that head: read the change with `git log " + validation.outgoing() + "` and `git diff "
                + validation.outgoing() + "`.\n";
    }

    private String theDeltaFrom(String reviewed) {
        return "The rounds before this one reviewed the change up to `" + reviewed + "`, so you read only what changed since: every commit from"
                + " there to the head `" + validation.head() + "`.\n"
                + "This worktree is pinned at that head: read them with `git log " + reviewed + ".." + validation.head() + "` and `git diff "
                + reviewed + " " + validation.head() + "`; the whole change from `" + validation.baseCommit() + "`, where it leaves `"
                + validation.target() + "`, is there for context only.\n";
    }

    private String theConflictFix(String reviewed, String mergingCommit) {
        return "The rounds before this one reviewed the change up to `" + reviewed + "`, and the only commits since are `" + mergingCommit
                + "`, a merge of `" + validation.target() + "`, and the commits after it that make the merged code pass, so you read only the"
                + " resolution.\n"
                + "This worktree is pinned at the head `" + validation.head() + "`: read the merge's diff against both its parents with"
                + " `git show --cc " + mergingCommit + "`, and the commits after it with `git log " + mergingCommit + ".." + validation.head()
                + "` and `git diff " + mergingCommit + " " + validation.head() + "`; what `" + validation.target() + "` brought in was reviewed in"
                + " its own requests, and Verify runs the project's checks on the whole head.\n";
    }

    private String theAnswers() {
        if (answered.isEmpty()) {
            return "## Findings the worker answered" + BREAK + "No finding of an earlier round was answered, so there is no answer to judge.";
        }
        return "## Findings the worker answered" + BREAK
                + "The worker answered these findings of the rounds before.\n"
                + "Judge each fix in the change you read: a fix that does not hold is a new finding.\n"
                + "A dismissal carries the worker's reason; when the fault still stands, raise it again with `\"raisedAgain\"` naming the dismissal's"
                + " key, and it goes to the captain, never back to the worker." + BREAK
                + answered.stream().map(ReviewBrief::answerOf).collect(Collectors.joining("\n"));
    }

    private static String answerOf(KeyedFinding keyed) {
        Finding finding = keyed.finding();
        return "- `" + keyed.key().text() + "`, " + finding.answer().words() + ": [" + finding.severity().word() + ", " + finding.action().word()
                + "] " + finding.place().map(place -> place + ": ").orElse("") + finding.description();
    }

    private String theIntent() {
        return "## What the change is judged against" + BREAK
                + "The captain's intent, the spec and the craft rules the change must meet, as the worker's brief states them:" + BREAK
                + validation.intent().text().strip();
    }

    private String theReviewRules() {
        List<ReviewRules.Section> applying = rules.applyingTo(pathsTheRulesCover());
        if (applying.isEmpty()) {
            return "## The project's review rules" + BREAK + "No section of the project's `" + ReviewRules.FILE + "` applies to this change, so the"
                    + " intent and its craft rules are the whole ruleset.";
        }
        return "## The project's review rules" + BREAK
                + "These are the sections of the project's `" + ReviewRules.FILE + "` at commit `" + Objects.requireNonNullElse(rules.commit(), "unknown")
                + "` that apply to the changed paths and to the files of the answered findings; each holds for the paths its heading names, and `Everywhere` for every path, documentation"
                + " included." + BREAK
                + applying.stream().map(section -> "### " + section.heading() + BREAK + section.rules()).collect(Collectors.joining(BREAK));
    }

    private List<String> pathsTheRulesCover() {
        return Stream.concat(changedPaths.stream(), filesOfTheAnswers()).distinct().toList();
    }

    private Stream<String> filesOfTheAnswers() {
        return answered.stream().map(keyed -> keyed.finding().file()).filter(Objects::nonNull);
    }

    private static String howToJudge() {
        return "## How to judge" + BREAK
                + "- Judge what you read against the intent and every rule above, and only that: a fault it did not bring in is no finding"
                + " unless it makes it worse.\n"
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
                + "- `raisedAgain` is the key of a dismissed finding you raise again, such as `review-12-3`; leave it out for every other finding.\n"
                + "- A change with no finding is reported with `{\"findings\": []}`.\n"
                + "- A report the core refuses names the field it refused; correct it and report again.\n"
                + "- Once the core accepts the report, your review is over, and I close this session.";
    }
}
