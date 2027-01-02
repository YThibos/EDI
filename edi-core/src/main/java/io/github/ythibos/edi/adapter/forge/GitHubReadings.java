package io.github.ythibos.edi.adapter.forge;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import io.github.ythibos.edi.domain.delivery.CheckOnTheHead;
import io.github.ythibos.edi.domain.delivery.Issue;
import io.github.ythibos.edi.domain.delivery.Remark;
import tools.jackson.databind.JsonNode;

final class GitHubReadings {

    static final String ISSUE_FIELDS = "number,url,state,author,labels,title,body,comments";
    static final String CONVERSATION_FIELDS = "author,title,body,comments,reviews";

    private static final String DELETED_ACCOUNT = "ghost";

    private GitHubReadings() {
    }

    static Issue issueIn(JsonNode issue) {
        return new Issue(issue.path("number").asInt(), issue.path("url").asString(""), issue.path("state").asString("").toLowerCase(Locale.ROOT),
                authorOf(issue), StreamSupport.stream(issue.path("labels").spliterator(), false).map(label -> label.path("name").asString("")).toList(),
                issue.path("title").asString(""), issue.path("body").asString(""), commentsOn(issue).toList());
    }

    static String authorOf(JsonNode written) {
        return written.path("author").path("login").asString(DELETED_ACCOUNT);
    }

    static List<Remark> remarksOn(JsonNode pull, List<JsonNode> lineComments) {
        return Stream.of(commentsOn(pull), reviewsOf(pull), lineComments.stream().map(GitHubReadings::lineComment)).flatMap(remarks -> remarks)
                .sorted(Comparator.comparing(Remark::at)).toList();
    }

    static CheckOnTheHead checkIn(JsonNode run) {
        String name = run.path("name").asString(run.path("context").asString(""));
        String workflow = run.path("workflowName").asString("");
        return new CheckOnTheHead(workflow.isEmpty() ? name : workflow + " / " + name, outcomeOf(run),
                run.path("detailsUrl").asString(run.path("targetUrl").asString("")));
    }

    private static Stream<Remark> commentsOn(JsonNode discussed) {
        return StreamSupport.stream(discussed.path("comments").spliterator(), false)
                .map(comment -> Remark.onTheWhole(authorOf(comment), Instant.parse(comment.path("createdAt").asString("")), comment.path("body").asString("")));
    }

    private static Stream<Remark> reviewsOf(JsonNode pull) {
        return StreamSupport.stream(pull.path("reviews").spliterator(), false).filter(GitHubReadings::isSubmitted)
                .map(review -> new Remark(authorOf(review), Instant.parse(review.path("submittedAt").asString("")),
                        "review, " + inWords(review.path("state").asString("")), review.path("body").asString("")));
    }

    private static boolean isSubmitted(JsonNode review) {
        return !review.path("submittedAt").asString("").isEmpty();
    }

    private static Remark lineComment(JsonNode comment) {
        int line = comment.path("line").asInt(comment.path("original_line").asInt(0));
        String path = comment.path("path").asString("");
        return new Remark(comment.path("user").path("login").asString(DELETED_ACCOUNT), Instant.parse(comment.path("created_at").asString("")),
                line == 0 ? path : path + ":" + line, comment.path("body").asString(""));
    }

    private static String outcomeOf(JsonNode run) {
        return Stream.of("conclusion", "state", "status").map(field -> run.path(field).asString("")).filter(outcome -> !outcome.isEmpty()).findFirst()
                .map(GitHubReadings::inWords).orElse("undecided");
    }

    private static String inWords(String constant) {
        return constant.toLowerCase(Locale.ROOT).replace('_', ' ');
    }
}
