package io.github.ythibos.edi.backlog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.StandInGitHub;
import io.github.ythibos.edi.testing.TestProcesses;

@Tag("adapter")
class PickupScriptTest {

    private static final Path SCRIPT = Path.of(System.getProperty("edi.repository.root", "..")).toAbsolutePath().normalize().resolve("ops/backlog/pickup.mjs");
    private static final String CAPTAIN = "harbour-master";
    private static final String MILESTONES = """
            "milestones": [
              {"number": 1, "title": "The lighthouse", "due_on": "2026-12-18T07:00:00Z", "state": "open"},
              {"number": 2, "title": "The harbour wall", "due_on": "2026-11-13T07:00:00Z", "state": "open"},
              {"number": 3, "title": "The far shore", "due_on": null, "state": "open"}
            ]""";

    private static final String SPECIFIED_ITEM = String.join("\\n",
            "## Goal", "", "Light the jetty.", "",
            "## Context", "", "It is dark.", "",
            "## Acceptance criteria", "", "1. When dusk falls, EDI lights the jetty.", "2. If it is lit, then EDI leaves it lit.", "",
            "## Left out", "", "Nothing.", "",
            "## Requirements from decisions and answers", "", "- None.", "",
            "## Read first", "", "- AGENTS.md.", "",
            "## How to verify", "", "- The tests.", "");

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String BEFORE_THE_RULE = "2026-12-30T10:00:00Z";
    private static final String THE_RULE_MERGED = "2026-12-31T10:00:00Z";
    private static final String AFTER_THE_RULE = "2027-01-02T10:00:00Z";

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();

    @TempDir
    private Path directory;

    @Test
    void nextNamesOnlyApprovedCloudIssuesWithoutHoldsOrOpenBlockers() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s, %s, %s, %s, %s, %s, %s],
                "blockedBy": {"16": [17], "18": [10]},
                "events": {%s}""".formatted(
                issue(10, "EDI-10 The beacon turns", "closed", null, "captain-approved", "cloud-ok"),
                issue(11, "EDI-11 The lamp is trimmed", "open", null, "captain-approved", "cloud-ok"),
                issue(12, "EDI-12 The fog horn sounds", "open", null, "captain-approved", "cloud-ok", "held"),
                issue(13, "EDI-13 The keeper's log is read", "open", null, "captain-approved", "needs-captain-machine"),
                issue(14, "EDI-14 The tide table is posted", "open", null, "cloud-ok"),
                issue(16, "EDI-16 The pier is lit", "open", null, "captain-approved", "cloud-ok"),
                issue(17, "EDI-17 The pier is built", "open", null, "captain-approved", "cloud-ok"),
                issue(18, "EDI-18 The beacon is painted", "open", null, "captain-approved", "cloud-ok"),
                approvals(11, 12, 13, 16, 17, 18)));

        StandInGitHub.Run run = pickup(github, "--next");

        assertThat(run.exitCode()).as(run.all()).isZero();
        assertThat(run.output().lines()).containsExactly(
                "#11 EDI-11 The lamp is trimmed (no milestone) https://github.com/example/edi/issues/11",
                "#17 EDI-17 The pier is built (no milestone) https://github.com/example/edi/issues/17",
                "#18 EDI-18 The beacon is painted (no milestone) https://github.com/example/edi/issues/18");
    }

    @Test
    void nextRefusesAnIssueWhoseApprovalAnotherAccountAdded() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s],
                "events": {
                  "21": [{"event": "labeled", "actor": {"login": "a-passer-by"}, "label": {"name": "captain-approved"}}],
                  "22": [{"event": "labeled", "actor": {"login": "%s"}, "label": {"name": "captain-approved"}},
                         {"event": "unlabeled", "actor": {"login": "%s"}, "label": {"name": "captain-approved"}},
                         {"event": "labeled", "actor": {"login": "a-passer-by"}, "label": {"name": "captain-approved"}}]
                }""".formatted(
                issue(21, "EDI-21 The quay is swept", "open", null, "captain-approved", "cloud-ok"),
                issue(22, "EDI-22 The nets are mended", "open", null, "captain-approved", "cloud-ok"),
                CAPTAIN, CAPTAIN));

        StandInGitHub.Run run = pickup(github, "--next");

        assertThat(run.exitCode()).as(run.all()).isZero();
        assertThat(run.output()).startsWith("No open issue may be taken");
        assertThat(run.errors()).contains(
                "#21 is skipped: its captain-approved label was added by a-passer-by, not by the captain's account harbour-master.",
                "#22 is skipped: its captain-approved label was added by a-passer-by, not by the captain's account harbour-master.");
    }

    @Test
    void nextSkipsAnIssueAnOpenPullRequestCloses() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s],
                "pulls": [{"number": 40, "title": "EDI-31 The bell is hung", "body": "Delivers the bell.\\n\\nCloses #31"}],
                "events": {%s}""".formatted(
                issue(31, "EDI-31 The bell is hung", "open", null, "captain-approved", "cloud-ok"),
                issue(32, "EDI-32 The bell is rung", "open", null, "captain-approved", "cloud-ok"),
                approvals(31, 32)));

        StandInGitHub.Run run = pickup(github, "--next");

        assertThat(run.output().lines()).containsExactly("#32 EDI-32 The bell is rung (no milestone) https://github.com/example/edi/issues/32");
    }

    @Test
    void nextOrdersByTheMilestonesDueDateThenTheIssueNumber() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s, %s, %s, %s],
                "events": {%s}""".formatted(
                issue(51, "EDI-51 No milestone", "open", null, "captain-approved", "cloud-ok"),
                issue(52, "EDI-52 The far shore", "open", 3, "captain-approved", "cloud-ok"),
                issue(53, "EDI-53 The lighthouse", "open", 1, "captain-approved", "cloud-ok"),
                issue(54, "EDI-54 The harbour wall, later", "open", 2, "captain-approved", "cloud-ok"),
                issue(50, "EDI-50 The harbour wall, earlier", "open", 2, "captain-approved", "cloud-ok"),
                approvals(50, 51, 52, 53, 54)));

        StandInGitHub.Run run = pickup(github, "--next");

        assertThat(run.output().lines()).extracting(line -> line.split(" ")[0]).containsExactly("#50", "#54", "#53", "#52", "#51");
        assertThat(run.output()).contains("(The harbour wall, due 2026-11-13)", "(The far shore)");
    }

    @Test
    void nextOrdersByPriorityBeforeTheMilestoneAndTheIssueNumber() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s, %s, %s, %s, %s, %s],
                "events": {%s}""".formatted(
                issue(70, "EDI-70 The idea is kept", "open", null, "captain-approved", "cloud-ok", "priority-5-someday"),
                issue(71, "EDI-71 The low one, later milestone", "open", 1, "captain-approved", "cloud-ok", "priority-4-low"),
                issue(72, "EDI-72 The unlabelled one, earlier milestone", "open", 2, "captain-approved", "cloud-ok"),
                issue(73, "EDI-73 The normal one", "open", null, "captain-approved", "cloud-ok", "priority-3-normal"),
                issue(74, "EDI-74 The high one", "open", 3, "captain-approved", "cloud-ok", "priority-2-high"),
                issue(75, "EDI-75 The urgent one", "open", null, "captain-approved", "cloud-ok", "priority-1-urgent"),
                issue(76, "EDI-76 The low one, no milestone", "open", null, "captain-approved", "cloud-ok", "priority-4-low"),
                approvals(70, 71, 72, 73, 74, 75, 76)));

        StandInGitHub.Run run = pickup(github, "--next");

        assertThat(run.exitCode()).as(run.all()).isZero();
        assertThat(run.output().lines()).extracting(line -> line.split(" ")[0]).containsExactly("#75", "#74", "#73", "#72", "#71", "#76", "#70");
    }

    @Test
    void anIssueWithTwoPriorityLabelsIsReadAtTheMoreUrgentOne() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s],
                "events": {%s}""".formatted(
                issue(77, "EDI-77 The doubly labelled", "open", null, "captain-approved", "cloud-ok", "priority-5-someday", "priority-2-high"),
                issue(78, "EDI-78 The normal one", "open", null, "captain-approved", "cloud-ok", "priority-3-normal"),
                approvals(77, 78)));

        StandInGitHub.Run run = pickup(github);

        assertThat(run.output().lines().skip(2)).extracting(row -> row.split(" \\| ")[0] + " " + row.split(" \\| ")[3]).containsExactly("| #77 priority-2-high", "| #78 priority-3-normal");
    }

    @Test
    void aBlockerIsOrderedAtTheMostUrgentPriorityAmongTheOpenIssuesItBlocks() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s, %s, %s],
                "blockedBy": {"80": [81], "83": [81]},
                "events": {%s}""".formatted(
                issue(80, "EDI-80 The urgent roof", "open", null, "captain-approved", "cloud-ok", "priority-1-urgent"),
                issue(81, "EDI-81 The someday walls", "open", null, "captain-approved", "cloud-ok", "priority-5-someday"),
                issue(82, "EDI-82 The high door", "open", null, "captain-approved", "cloud-ok", "priority-2-high"),
                issue(83, "EDI-83 The normal floor", "open", null, "captain-approved", "cloud-ok", "priority-3-normal"),
                approvals(80, 81, 82, 83)));

        StandInGitHub.Run run = pickup(github);

        assertThat(run.output().lines().skip(2)).extracting(row -> row.split(" \\| ")[0]).containsExactly("| #81", "| #80", "| #82", "| #83");
        assertThat(run.output()).contains("| #81 | EDI-81 | The someday walls | priority-5-someday, pulled to priority-1-urgent by #80 |");
        assertThat(run.output()).contains("| #80 | EDI-80 | The urgent roof | priority-1-urgent |");
    }

    @Test
    void nextListsAPulledBlockerWithTheIssueThatPulledItForward() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s, %s],
                "blockedBy": {"84": [85]},
                "events": {%s}""".formatted(
                issue(84, "EDI-84 The urgent mast", "open", null, "captain-approved", "cloud-ok", "priority-1-urgent"),
                issue(85, "EDI-85 The someday rope", "open", null, "captain-approved", "cloud-ok", "priority-5-someday"),
                issue(86, "EDI-86 The high flag", "open", null, "captain-approved", "cloud-ok", "priority-2-high"),
                approvals(84, 85, 86)));

        StandInGitHub.Run run = pickup(github, "--next");

        assertThat(run.output().lines()).containsExactly(
                "#85 EDI-85 The someday rope (no milestone) https://github.com/example/edi/issues/85 [pulled forward to priority-1-urgent by #84]",
                "#86 EDI-86 The high flag (no milestone) https://github.com/example/edi/issues/86");
    }

    @Test
    void thePullPassesAlongAChainOfBlockers() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s, %s, %s],
                "blockedBy": {"90": [91], "91": [92]},
                "events": {%s}""".formatted(
                issue(90, "EDI-90 The urgent lamp", "open", null, "captain-approved", "cloud-ok", "priority-1-urgent"),
                issue(91, "EDI-91 The someday wick", "open", null, "captain-approved", "cloud-ok", "priority-5-someday"),
                issue(92, "EDI-92 The someday wax", "open", null, "captain-approved", "cloud-ok", "priority-5-someday"),
                issue(93, "EDI-93 The high shutter", "open", null, "captain-approved", "cloud-ok", "priority-2-high"),
                approvals(90, 91, 92, 93)));

        StandInGitHub.Run run = pickup(github);

        assertThat(run.output().lines().skip(2)).extracting(row -> row.split(" \\| ")[0]).containsExactly("| #92", "| #91", "| #90", "| #93");
        assertThat(run.output()).contains("| #92 | EDI-92 | The someday wax | priority-5-someday, pulled to priority-1-urgent by #90 |");
    }

    @Test
    void aHeldIssuePullsNoBlockerForward() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s, %s],
                "blockedBy": {"94": [95]},
                "events": {%s}""".formatted(
                issue(94, "EDI-94 The held mast", "open", null, "captain-approved", "cloud-ok", "held", "priority-1-urgent"),
                issue(95, "EDI-95 The someday rope", "open", null, "captain-approved", "cloud-ok", "priority-5-someday"),
                issue(96, "EDI-96 The high flag", "open", null, "captain-approved", "cloud-ok", "priority-2-high"),
                approvals(94, 95, 96)));

        StandInGitHub.Run run = pickup(github);

        assertThat(run.output().lines().skip(2)).extracting(row -> row.split(" \\| ")[0]).containsExactly("| #96", "| #95", "| #94");
        assertThat(run.output()).doesNotContain("pulled");
    }

    @Test
    void theBoardPutsAnIssueAfterItsOpenBlockersAndOnlyReads() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s, %s],
                "blockedBy": {"61": [63]},
                "events": {%s}""".formatted(
                issue(61, "EDI-61 The roof is tiled", "open", 2, "captain-approved", "cloud-ok"),
                issue(62, "EDI-62 The door is hung", "open", 1, "captain-approved", "cloud-ok", "held"),
                issue(63, "EDI-63 The walls stand", "open", 1, "captain-approved", "cloud-ok"),
                approvals(61, 62, 63)));

        StandInGitHub.Run run = pickup(github);

        assertThat(run.exitCode()).as(run.all()).isZero();
        assertThat(run.output().lines().skip(2)).containsExactly(
                "| #62 | EDI-62 | The door is hung | priority-4-low | The lighthouse, due 2026-12-18 | held | - | - |",
                "| #63 | EDI-63 | The walls stand | priority-4-low | The lighthouse, due 2026-12-18 | open | - | - |",
                "| #61 | EDI-61 | The roof is tiled | priority-4-low | The harbour wall, due 2026-11-13 | open | #63 | - |");
        assertThat(github.writes()).isEmpty();
    }

    @Test
    void nextSkipsAnIssueOpenedAfterTheRuleMergedWhoseSpecLacksWhatIsLeftOutOrNumberedCriteria() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s, %s, %s, %s, %s, %s],
                "events": {%s}""".formatted(
                specifyingItem("closed"),
                issueWithBody(1001, "EDI-1001 The jetty is lit", SPECIFIED_ITEM, AFTER_THE_RULE),
                issueWithBody(1002, "EDI-1002 The jetty is oiled", SPECIFIED_ITEM.replace("## Left out\\n\\nNothing.\\n\\n", ""), AFTER_THE_RULE),
                issueWithBody(1003, "EDI-1003 The jetty is swept", SPECIFIED_ITEM.replace("1. When", "- When").replace("2. If", "- If"), AFTER_THE_RULE),
                issueWithBody(1004, "EDI-1004 The jetty is mended", SPECIFIED_ITEM.replace("Nothing.", ""), AFTER_THE_RULE),
                issueWithBody(1005, "EDI-1005 The jetty is named", SPECIFIED_ITEM.replace("## Left out\\n\\nNothing.\\n\\n", "").replace("1. When", "- When"), AFTER_THE_RULE),
                issueWithBody(1006, "EDI-1006 The jetty is crewed", SPECIFIED_ITEM.replace("\\n", "\\r\\n"), AFTER_THE_RULE),
                approvals(1001, 1002, 1003, 1004, 1005, 1006)));

        StandInGitHub.Run run = pickup(github, "--next");

        assertThat(run.exitCode()).as(run.all()).isZero();
        assertThat(run.output().lines()).extracting(line -> line.split(" ")[0]).containsExactly("#1001", "#1006");
        assertThat(run.errors()).contains(
                "#1002 is skipped: its body lacks the sections \"## Left out\".",
                "#1003 is skipped: its body has acceptance criteria that are not a numbered list counting 1, 2, 3 and so on.",
                "#1004 is skipped: its body lacks the sections \"## Left out\".",
                "#1005 is skipped: its body lacks the sections \"## Left out\" and has acceptance criteria that are not a numbered list counting 1, 2, 3 and so on.");
    }

    @Test
    void nextKeepsAnIssueOpenedBeforeTheRuleMergedWhateverItsBody() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s, %s],
                "events": {%s}""".formatted(
                specifyingItem("closed"),
                issueWithBody(520, "EDI-520 The old jetty", "## Goal\\n\\nLight it.", BEFORE_THE_RULE),
                issueWithBody(521, "EDI-521 The new jetty", "## Goal\\n\\nLight it.", AFTER_THE_RULE),
                approvals(520, 521)));

        StandInGitHub.Run run = pickup(github, "--next");

        assertThat(run.output().lines()).extracting(line -> line.split(" ")[0]).containsExactly("#520");
        assertThat(run.errors()).contains("#521 is skipped: its body lacks the sections");
    }

    @Test
    void nextChecksNoSpecUntilTheRuleHasMerged() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s],
                "events": {%s}""".formatted(
                specifyingItem("open"),
                issueWithBody(1001, "EDI-1001 The jetty is lit", "## Goal\\n\\nLight it.", AFTER_THE_RULE),
                approvals(1001)));

        StandInGitHub.Run run = pickup(github, "--next");

        assertThat(run.output().lines()).extracting(line -> line.split(" ")[0]).containsExactly("#1001");
        assertThat(run.errors()).isEmpty();
    }

    @Test
    void nextSaysWhyWhenEveryCandidateWasSkippedForItsSpec() throws IOException, InterruptedException {
        StandInGitHub github = serving("""
                "issues": [%s, %s],
                "events": {%s}""".formatted(
                specifyingItem("closed"),
                issueWithBody(1001, "EDI-1001 The jetty is lit", "## Goal\\n\\nLight it.", AFTER_THE_RULE),
                approvals(1001)));

        StandInGitHub.Run run = pickup(github, "--next");

        assertThat(run.output().strip()).isEqualTo("No open issue may be taken: none is approved by the captain, cloud-ok, unheld, unclaimed, specified in full and free of open blockers.");
    }

    @Test
    void anUnknownArgumentIsRefused() throws IOException, InterruptedException {
        StandInGitHub github = serving("\"issues\": []");

        StandInGitHub.Run run = pickup(github, "--all");

        assertThat(run.exitCode()).isEqualTo(1);
        assertThat(run.errors()).contains("Usage: pickup.mjs [--next] [--repo OWNER/NAME] [--captain LOGIN]");
    }

    private StandInGitHub serving(String world) throws IOException {
        assumeTrue(InstalledPrograms.answers("node", "--version"), "node is not installed");
        String repository = """
                {"owner": {"login": "%s", "type": "User"},
                %s,
                %s}""".formatted(CAPTAIN, MILESTONES, world);
        return StandInGitHub.serving(directory, withTheSpecifyingItem(repository));
    }

    private static String withTheSpecifyingItem(String repository) {
        ObjectNode tree = (ObjectNode) JSON.readTree(repository);
        ArrayNode issues = (ArrayNode) tree.get("issues");
        if (!repository.contains("\"number\": 497")) {
            issues.add(JSON.readTree(specifyingItem("open")));
        }
        return JSON.writeValueAsString(tree);
    }

    private StandInGitHub.Run pickup(StandInGitHub github, String... arguments) throws IOException, InterruptedException {
        String[] withTheRepository = new String[arguments.length + 2];
        System.arraycopy(arguments, 0, withTheRepository, 0, arguments.length);
        withTheRepository[arguments.length] = "--repo";
        withTheRepository[arguments.length + 1] = "example/edi";
        return github.run(processes, directory, Map.of(), StandInGitHub.node(SCRIPT, withTheRepository));
    }

    private static String issueWithBody(int number, String title, String body, String createdAt) {
        return issue(number, title, "open", null, "captain-approved", "cloud-ok")
                .replace("\"body\": \"\"", "\"body\": \"" + body + "\", \"created_at\": \"" + createdAt + "\"");
    }

    private static String specifyingItem(String state) {
        return """
                {"number": 497, "id": 1497, "title": "The numbered criteria", "body": "", "state": "%s", "milestone": null, "labels": [], "closed_at": "%s"}"""
                .formatted(state, THE_RULE_MERGED);
    }

    private static String issue(int number, String title, String state, Integer milestone, String... labels) {
        return """
                {"number": %d, "id": %d, "title": "%s", "body": "", "state": "%s", "milestone": %s, "labels": [%s]}"""
                .formatted(number, 1000 + number, title, state, milestone, String.join(", ", Arrays.stream(labels).map(label -> "\"" + label + "\"").toList()));
    }

    private static String approvals(int... numbers) {
        return String.join(", ", Arrays.stream(numbers)
                .mapToObj(number -> "\"%d\": [{\"event\": \"labeled\", \"actor\": {\"login\": \"%s\"}, \"label\": {\"name\": \"captain-approved\"}}]".formatted(number, CAPTAIN))
                .toList());
    }
}
