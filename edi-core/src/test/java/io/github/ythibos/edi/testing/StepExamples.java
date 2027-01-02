package io.github.ythibos.edi.testing;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public final class StepExamples {

    public static final List<String> PASSING = List.of(
            "Look (signed in): Open a ship's page as harbour master and see its berth state beside the ship's name.",
            "Look (looks): See the notice's message and its contact line sit under the title, in Dutch and in French.",
            """
                    Word (server): Make the folder for the tide files on the test server and name it in the application's settings.
                       - Where: the data disk of the test server
                       - Undo: remove the folder and its line in the settings""",
            "Check: `edi health` -> it names the worker user and a running service",
            """
                    Word (another team): Ask the harbour team to accept the tide table's request. Met once: `merged https://forge.example.org/harbour/tides/pull/12`.
                       - Where: the harbour team's tide project
                       - Undo: ask them to revert the request""");

    private static final Map<String, String> REFUSED = refused();

    private StepExamples() {
    }

    public static List<String> refusedSteps() {
        return List.copyOf(REFUSED.keySet());
    }

    public static List<String> asWritten() {
        return Stream.concat(PASSING.stream().map(StepExamples::asWritten),
                REFUSED.entrySet().stream().map(refused -> "\"" + refused.getKey() + "\" (" + refused.getValue() + ")")).toList();
    }

    private static String asWritten(String step) {
        List<String> lines = step.lines().map(line -> "\"" + line.strip() + "\"").toList();
        return lines.size() == 1 ? lines.getFirst() : lines.getFirst() + ", with " + String.join(" and ", lines.subList(1, lines.size())) + " indented under it";
    }

    private static Map<String, String> refused() {
        Map<String, String> refused = new LinkedHashMap<>();
        refused.put("Word (server): Run `edi update` on each machine that runs EDI.", "an update is never a step");
        refused.put("Look (signed in): Ask for a second berth and see the `409` answer.", "a fixed answer is proven by a test");
        refused.put("Look (to be sure): Open the harbour page and see that it works.", "not one of the reasons");
        refused.put("Word (another team): Decide the wording of the berth notice.", "a choice is a decision, raised before the done");
        refused.put("Look (signed in): The next slice may now start on the tide table.", "later work is a note");
        refused.put("Check: the harbour page shows the new berth", "no command and no answer");
        return refused;
    }
}
