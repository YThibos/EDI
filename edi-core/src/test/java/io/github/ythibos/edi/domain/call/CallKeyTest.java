package io.github.ythibos.edi.domain.call;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.TaskId;

class CallKeyTest {

    @Test
    void readsEachCallAsTheSitrepNamesIt() {
        assertThat(CallKey.parse(" step:fit-lamp:2 ")).isEqualTo(new CallKey.OfAStep(new TaskId("fit-lamp"), 2));
        assertThat(CallKey.parse("step:fit-lamp:2")).hasToString("step:fit-lamp:2");
        assertThat(CallKey.parse("steps:fit-lamp")).isEqualTo(new CallKey.OfTheSteps(new TaskId("fit-lamp")));
        assertThat(CallKey.parse("steps:fit-lamp")).hasToString("steps:fit-lamp");
        assertThat(CallKey.parse("ticket:HRB-36")).isEqualTo(new CallKey.OfATicket(WorkKey.parse("HRB-36")));
        assertThat(CallKey.parse("ticket:HRB-36")).hasToString("ticket:HRB-36");
    }

    @Test
    void refusesAnythingElse() {
        assertThatThrownBy(() -> CallKey.parse("D58")).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("A call on the captain's list is step:<task>:<number>, steps:<task> or ticket:<key>, such as steps:fit-the-lamp: D58");
        assertThatThrownBy(() -> CallKey.parse("board:12")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CallKey.parse("review:fit-lamp")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CallKey.parse("step:fit-lamp")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CallKey.parse("step:fit-lamp:0")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CallKey.parse("steps:fit-lamp:2")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CallKey.parse("ticket:HRB-36x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CallKey.parse("ticket:hrb-36")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CallKey.parse("fit-lamp")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CallKey.parse(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
