package io.github.ythibos.edi.adapter.forge;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.stream.StreamSupport;

import io.github.ythibos.edi.domain.delivery.CheckOnTheHead;
import io.github.ythibos.edi.domain.delivery.Issue;
import io.github.ythibos.edi.domain.delivery.Remark;
import tools.jackson.databind.JsonNode;

final class GitLabReadings {

    private static final String DELETED_ACCOUNT = "ghost";

    private GitLabReadings() {
    }

    static Issue issueIn(JsonNode issue, List<JsonNode> notes) {
        return new Issue(issue.path("iid").asInt(), issue.path("web_url").asString(""), issue.path("state").asString(""), authorOf(issue),
                StreamSupport.stream(issue.path("labels").spliterator(), false).map(label -> label.asString("")).toList(),
                issue.path("title").asString(""), issue.path("description").asString(""), remarksIn(notes));
    }

    static String authorOf(JsonNode written) {
        return written.path("author").path("username").asString(DELETED_ACCOUNT);
    }

    static List<Remark> remarksIn(List<JsonNode> notes) {
        return notes.stream().filter(note -> !note.path("system").asBoolean(false)).map(GitLabReadings::remark)
                .sorted(Comparator.comparing(Remark::at)).toList();
    }

    static List<CheckOnTheHead> checksOn(JsonNode request) {
        JsonNode pipeline = request.path("head_pipeline");
        String status = pipeline.path("status").asString("");
        return status.isEmpty() ? List.of() : List.of(new CheckOnTheHead("pipeline", status, pipeline.path("web_url").asString("")));
    }

    static CheckOnTheHead checkIn(JsonNode job) {
        return new CheckOnTheHead(job.path("stage").asString("") + " / " + job.path("name").asString(""), job.path("status").asString(""),
                job.path("web_url").asString(""));
    }

    private static Remark remark(JsonNode note) {
        return new Remark(authorOf(note), Instant.parse(note.path("created_at").asString("")), placeOf(note.path("position")), note.path("body").asString(""));
    }

    private static String placeOf(JsonNode position) {
        String path = position.path("new_path").asString("");
        int line = position.path("new_line").asInt(position.path("old_line").asInt(0));
        if (path.isEmpty()) {
            return null;
        }
        return line == 0 ? path : path + ":" + line;
    }
}
