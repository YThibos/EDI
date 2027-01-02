package io.github.ythibos.edi.testing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class ForgeStandIns {

    public static final String TOKEN = "synthetic-forge-token";

    private static final String STAND_IN = """
            #!/bin/sh
            place='%s'
            printf '%%s\\n' "$*" >> "$place/calls.log"
            printf '%%s\\n' "${GH_TOKEN:-none}" >> "$place/tokens.log"
            if [ "$1 $2" = "pr create" ] || [ "$1 $2" = "pr edit" ]; then
                cat > "$place/body.txt"
            fi
            if [ "$1 $2" = "pr create" ] && [ -f "$place/answers/once-opened" ]; then
                mv "$place/answers/once-opened" "$place/answers/pr-list"
            fi
            if [ -f "$place/refused-call" ]; then
                case "$*" in
                    *"$(cat "$place/refused-call")"*) cat "$place/refusal" >&2; exit 1 ;;
                esac
            fi
            failure="$place/failures/$1-$2"
            if [ -f "$failure" ]; then
                cat "$failure" >&2
                exit 1
            fi
            answer="$place/answers/$1-$2"
            for endpoint; do :; done
            at="$place/answers/$1-at-$(printf '%%s' "$endpoint" | tr '/?&=%%' '-')"
            if [ -f "$at" ]; then
                answer="$at"
            fi
            if [ -f "$answer" ]; then
                cat "$answer"
            fi
            """;

    private final Path place;

    private ForgeStandIns(Path place) {
        this.place = place;
    }

    public static ForgeStandIns in(Path directory) throws IOException {
        ForgeStandIns standIns = new ForgeStandIns(Files.createDirectories(directory));
        Files.createDirectories(directory.resolve("answers"));
        Files.createDirectories(directory.resolve("failures"));
        standIns.install("gh");
        standIns.install("glab");
        return standIns.answering("auth-token", TOKEN + "\n");
    }

    public ForgeStandIns answering(String command, String answer) throws IOException {
        Files.writeString(place.resolve("answers").resolve(command), answer);
        return this;
    }

    public ForgeStandIns answeringTheApiAt(String endpoint, String answer) throws IOException {
        return answering("api-at-" + endpoint.replaceAll("[/?&=%]", "-"), answer);
    }

    public ForgeStandIns refusing(String wordsOfTheCall, String refusal) throws IOException {
        Files.writeString(place.resolve("refused-call"), wordsOfTheCall);
        Files.writeString(place.resolve("refusal"), refusal);
        return this;
    }

    public ForgeStandIns listingOnceOpened(String request) throws IOException {
        return answering("pr-list", "[]").answering("once-opened", "[" + request + "]");
    }

    public ForgeStandIns failing(String command, String error) throws IOException {
        Files.writeString(place.resolve("failures").resolve(command), error);
        return this;
    }

    public String gh() {
        return place.resolve("gh").toString();
    }

    public String glab() {
        return place.resolve("glab").toString();
    }

    public List<String> calls() throws IOException {
        Path log = place.resolve("calls.log");
        return Files.exists(log) ? Files.readAllLines(log) : List.of();
    }

    public List<String> tokens() throws IOException {
        Path log = place.resolve("tokens.log");
        return Files.exists(log) ? Files.readAllLines(log) : List.of();
    }

    public String body() throws IOException {
        return Files.readString(place.resolve("body.txt"));
    }

    private void install(String tool) throws IOException {
        StandInScripts.installed(place.resolve(tool), STAND_IN.formatted(place));
    }
}
