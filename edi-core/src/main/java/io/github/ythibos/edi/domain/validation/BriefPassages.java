package io.github.ythibos.edi.domain.validation;

final class BriefPassages {

    static final String BREAK = "\n\n";

    private BriefPassages() {
    }

    static String intentOf(Validation validation) {
        return "## What the change is judged against" + BREAK
                + "The captain's intent, the spec and the craft rules the change must meet, as the worker's brief states them:" + BREAK
                + validation.intent().text().strip();
    }

    static String answerOf(KeyedFinding keyed) {
        Finding finding = keyed.finding();
        return "- `" + keyed.key().text() + "`, " + finding.answer().words() + ": [" + finding.severity().word() + ", " + finding.action().word()
                + "] " + finding.place().map(place -> place + ": ").orElse("") + finding.description();
    }

    static String reportOf(ReviewerKind reviewer, String hereDocument) {
        String exampleKey = reviewer.stage().keyWord() + "-12-3";
        return "## How to report" + BREAK
                + "Report once, when the " + reviewer.work() + " is complete, by sending JSON on standard input to `edi review report --findings -`,"
                + " in one Bash command that ends with a here-document under a quoted delimiter" + hereDocument + ":" + BREAK
                + "```bash\n"
                + "edi review report --findings - <<'EOF'\n"
                + "{\"findings\": [{\"severity\": \"error\", \"file\": \"src/Example.java\", \"line\": 12, \"description\": \"What is wrong, and why.\","
                + " \"action\": \"fix\"}]}\n"
                + "EOF\n"
                + "```" + BREAK
                + "- `severity` is `error`, `warning` or `info`; `action` is `fix`, `ask-captain` or `note`; `description` is required.\n"
                + "- `file` is a path relative to the worktree, and `line` a line of it numbered from 1; leave both out for a finding without a"
                + " place.\n"
                + "- `raisedAgain` is the key of a dismissed finding you raise again, such as `" + exampleKey + "`; leave it out for every other"
                + " finding.\n"
                + "- A change with no finding is reported with `{\"findings\": []}`.\n"
                + "- A report the core refuses names the field it refused; correct it and report again.\n"
                + "- Once the core accepts the report, your " + reviewer.work() + " is over, and I close this session.";
    }
}
