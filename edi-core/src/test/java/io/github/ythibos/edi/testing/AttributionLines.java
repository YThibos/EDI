package io.github.ythibos.edi.testing;

import io.github.ythibos.edi.domain.publish.AgentAttribution;

public final class AttributionLines {

    private AttributionLines() {
    }

    public static String sampleOf(AgentAttribution attribution) {
        return switch (attribution) {
            case GENERATED_WITH_LINE -> "🤖 Generated with [Claude Code](https://claude.com/claude-code)";
            case CO_AUTHOR_TRAILER -> "Co-authored-by: A Person <person@example.org>";
            case TOOL_SIGN_OFF -> "Signed-off-by: Release Bot <release@example.org>";
            case ASSISTANT_ADDRESS -> "Reviewed with help from noreply@anthropic.com";
        };
    }
}
