package io.github.ythibos.edi.testing;

public final class PromptShapes {

    public static final String SUBAGENT_REPORT = "<agent-message from=\"a subagent\">\n[Subagent hand-back]\nThe lamp is fitted.\n</agent-message>";
    public static final String ANOTHER_SESSIONS_MESSAGE = "<agent-message from=\"another-session\">\nThe lamp is fitted.\n</agent-message>";
    public static final String USAGE_LIMIT_CONTINUATION = "Your claude.ai usage limit has reset. Continue the task you were working on when the limit was reached;"
            + " do not repeat work that is already complete.";
    public static final String TYPED_SLASH_COMMAND = "/speech on";
    public static final String TYPED_SKILL = "<command-message>speech</command-message>\n<command-name>/speech</command-name>\n<command-args>on</command-args>";
    public static final String WAKE = "<task-notification>\n<task-id>b1</task-id>\n<summary>Monitor event: \"EDI wake stream\"</summary>\n"
            + "<event>EDI wake: 1 waiting.\n7. fit-lamp#1 is done.</event>\n</task-notification>";
    public static final String MONITOR_EXPIRY = "<task-notification>\n<task-id>b1</task-id>\n<summary>Monitor event: \"EDI wake stream\"</summary>\n"
            + "<event>[Monitor expired after 300000ms]</event>\n</task-notification>";
    public static final String MONITOR_STREAM_ENDED = "<task-notification>\n<task-id>b1</task-id>\n<status>completed</status>\n"
            + "<summary>Monitor \"EDI wake stream\" stream ended</summary>\n<event>The wake stream ended.</event>\n</task-notification>";
    public static final String BACKGROUND_COMMAND = "<task-notification>\n<task-id>b2</task-id>\n<status>completed</status>\n"
            + "<summary>Background command \"Wait for the lamp\" completed (exit code 0)</summary>\n</task-notification>";

    private PromptShapes() {
    }
}
