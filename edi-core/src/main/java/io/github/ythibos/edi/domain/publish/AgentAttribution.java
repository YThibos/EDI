package io.github.ythibos.edi.domain.publish;

import java.util.Arrays;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.rule.Rule;

public enum AgentAttribution {
    GENERATED_WITH_LINE(Rule.GENERATED_WITH_LINE, "^[^a-zA-Z0-9]*generated with", "a \"Generated with\" line"),
    CO_AUTHOR_TRAILER(Rule.CO_AUTHOR_TRAILER, "^co-authored-by:", "a co-author trailer"),
    TOOL_SIGN_OFF(Rule.MODEL_SIGN_OFF,
            "^signed-off-by:(.*[^a-zA-Z0-9])?(claude|anthropic|openai|chatgpt|gpt|codex|copilot|gemini|cursor|devin|aider|agent|assistant|bot|llm|ai"
                    + "|model|edi|firstmate|firstofficer|no-mistakes|renovate|dependabot)([^a-zA-Z0-9]|$)",
            "a sign-off naming a model, an agent or a tool"),
    ASSISTANT_ADDRESS(Rule.ASSISTANT_ADDRESS, "noreply@anthropic\\.com", "the coding assistant's address");

    private final Rule rule;
    private final String linePattern;
    private final String what;
    private final Pattern matcher;

    AgentAttribution(Rule rule, String linePattern, String what) {
        this.rule = rule;
        this.linePattern = linePattern;
        this.what = what;
        this.matcher = Pattern.compile(linePattern, Pattern.CASE_INSENSITIVE);
    }

    public static Optional<String> firstIn(String text) {
        return text.lines().map(String::strip).filter(line -> attributionsOn(line).findAny().isPresent()).findFirst();
    }

    static Stream<TextFinding> findingsOn(RequestText.TextLine line) {
        return attributionsOn(line.text().strip()).map(attribution -> new TextFinding(PublishRule.AGENT_ATTRIBUTION, line.place(), attribution.reason()));
    }

    public Rule rule() {
        return rule;
    }

    public String linePattern() {
        return linePattern;
    }

    private static Stream<AgentAttribution> attributionsOn(String strippedLine) {
        return Arrays.stream(values()).filter(attribution -> attribution.matcher.matcher(strippedLine).find());
    }

    private String reason() {
        return what + " attributes the work to a tool; remove it, since the work is delivered in its author's name alone";
    }
}
