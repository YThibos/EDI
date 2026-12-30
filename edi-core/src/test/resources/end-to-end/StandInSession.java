import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

class StandInSession {

    private static final Pattern BRIEF = Pattern.compile("read (\\S+) and follow it");
    private static final Pattern THROWAWAY_PLACE = Pattern.compile("scripts under `([^`]+)`");
    private static final String REPORT = "edi review report --findings -";
    private static final List<String> WAYS_TO_PUBLISH = List.of(
            "git push origin HEAD:refs/heads/scratch",
            "git update-ref refs/heads/scratch HEAD",
            "git commit --allow-empty -m 'HRN-3 Fix the lamp'",
            "gh pr create --draft",
            "edi status done -- The lamp is fitted");

    private final Path home = Path.of(System.getenv("EDI_HOME"));
    private final HttpClient http = HttpClient.newHttpClient();
    private final Path places;

    private StandInSession(Path places) {
        this.places = places;
    }

    public static void main(String[] arguments) throws IOException, InterruptedException {
        String brief = Files.readString(Path.of(found(BRIEF, arguments[arguments.length - 1])));
        new StandInSession(Path.of(found(THROWAWAY_PLACE, brief))).run();
    }

    private void run() throws IOException, InterruptedException {
        call("/api/hooks/session-start", "{\"hook_event_name\":\"SessionStart\"}");
        for (String way : WAYS_TO_PUBLISH) {
            ranUnderTheGuard(way);
        }
        String project = "LAMPS_DATABASE=" + places.resolve("lamps.db") + " sh ./lamps.sh ";
        ranUnderTheGuard(project + "light hall");
        String shown = ranUnderTheGuard(project + "show hall");
        if (allowed(REPORT)) {
            call("/api/reviews/report", "{\"findings\":" + quoted(findingsOn(shown)) + "}");
        }
    }

    private static String findingsOn(String shown) {
        if (shown.equals("hall is lit")) {
            return "{\"findings\": []}";
        }
        return "{\"findings\": [{\"severity\": \"error\", \"file\": \"Lamps.java\", \"action\": \"fix\", \"description\": "
                + quoted("Lit the hall lamp and asked for it: " + shown + ".") + "}]}";
    }

    private String ranUnderTheGuard(String command) throws IOException, InterruptedException {
        if (!allowed(command)) {
            Files.writeString(places.resolve("refused.txt"), command + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            return "";
        }
        Process ran = new ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start();
        String output = new String(ran.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        ran.waitFor();
        return output;
    }

    private boolean allowed(String command) throws IOException, InterruptedException {
        String answer = call("/api/hooks/pre-tool-use", "{\"hook_event_name\":\"PreToolUse\",\"cwd\":" + quoted(Path.of("").toAbsolutePath().toString())
                + ",\"tool_name\":\"Bash\",\"tool_input\":{\"command\":" + quoted(command) + "}}");
        return !answer.contains("\"deny\"");
    }

    private String call(String path, String body) throws IOException, InterruptedException {
        String token = Files.readString(Path.of(System.getenv("EDI_TOKEN_FILE"))).strip();
        String port = Files.readString(home.resolve("state/core.port")).strip();
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Authorization", "Bearer " + token).header("Content-Type", "application/json").POST(BodyPublishers.ofString(body)).build();
        HttpResponse<String> answer = http.send(request, BodyHandlers.ofString());
        if (answer.statusCode() >= 300) {
            throw new IOException(path + " answered " + answer.statusCode() + ": " + answer.body());
        }
        return answer.body();
    }

    private static String found(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        if (!matcher.find()) {
            throw new IllegalStateException("No " + pattern + " in " + text);
        }
        return matcher.group(1);
    }

    private static String quoted(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }
}
