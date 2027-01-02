package io.github.ythibos.edi.domain.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.domain.delivery.StepFact.ConfiguredSetting;
import io.github.ythibos.edi.domain.delivery.StepFact.InstalledChange;
import io.github.ythibos.edi.domain.delivery.StepFact.MergedRequest;
import io.github.ythibos.edi.domain.delivery.StepFact.PushedStory;
import io.github.ythibos.edi.domain.task.TaskId;

class StepFactTest {

    private static final String REQUEST = "https://forge.example.org/harbour/tides/pull/12";

    static Stream<Arguments> factsOfTheList() {
        return Stream.of(
                Arguments.of("installed fit-lamp", new InstalledChange(new TaskId("fit-lamp"))),
                Arguments.of("story fit-lamp", new PushedStory(new TaskId("fit-lamp"))),
                Arguments.of("merged " + REQUEST, new MergedRequest(REQUEST)),
                Arguments.of("setting machine.yaml walkThrough.mostStops = 12",
                        new ConfiguredSetting(ConfigurationFileName.MACHINE, "walkThrough.mostStops", "12")),
                Arguments.of("setting projects.yaml projects.harness.tracker=jira",
                        new ConfiguredSetting(ConfigurationFileName.PROJECTS, "projects.harness.tracker", "jira")));
    }

    @ParameterizedTest
    @MethodSource("factsOfTheList")
    void readsEachFactOfTheClosedList(String written, StepFact fact) {
        assertThat(StepFact.written(written)).contains(fact);
    }

    @ParameterizedTest
    @ValueSource(strings = {"edi health", "installed", "installed Fit The Lamp", "installed fit-lamp; reboot", "merged pull/12", "merged http://forge.example.org/a/b/pull/1",
            "merged " + REQUEST + " and more", "setting /etc/passwd root = x", "setting machine.yaml walkThrough.mostStops", "setting edi.db a = b", "server is up"})
    void readsNothingOutsideTheClosedList(String written) {
        assertThat(StepFact.written(written)).isEmpty();
    }

    @Test
    void takesTheFactAtTheEndOfAStepOutOfItsTextAndKeepsItInItsWording() {
        WrittenStep step = WrittenStep.of("Word (another team): Ask the harbour team for the tide table. Met once: `merged " + REQUEST + "`.", List.of("the spring tides"));

        assertThat(step.text()).isEqualTo("Ask the harbour team for the tide table.");
        assertThat(step.fact()).isEqualTo("merged " + REQUEST);
        assertThat(step.wording()).isEqualTo("Word (another team): Ask the harbour team for the tide table. Met once: `merged " + REQUEST + "`. (the spring tides)");
        assertThat(WrittenStep.of(step.textWithItsFact(), List.of()).fact()).isEqualTo(step.fact());
    }

    @Test
    void readsAStepWithoutAFactAsItIsWritten() {
        WrittenStep step = WrittenStep.of("Look (looks): See the lamp from the quay.", List.of());

        assertThat(step.namesAFact()).isFalse();
        assertThat(step.textWithItsFact()).isEqualTo("See the lamp from the quay.");
    }

    @Test
    void keepsAStopOnlyWhenTheStepRepeatsItsFactAsWell() {
        WrittenStep named = WrittenStep.of("Look (looks): See the lamp from the quay. Met once: `installed fit-lamp`.", List.of());
        WrittenStep unnamed = WrittenStep.of("Look (looks): See the lamp from the quay.", List.of());
        StepAfterLanding stop = new StepAfterLanding(new TaskId("fit-lamp"), 1, named);

        assertThat(stop.isKeptBy(named)).isTrue();
        assertThat(stop.isKeptBy(unnamed)).isFalse();
        assertThat(new StepAfterLanding(new TaskId("fit-lamp"), 1, unnamed).isKeptBy(named)).isFalse();
        assertThat(named.asksTheSameAs(unnamed)).isTrue();
    }

    @Test
    void refusesAFactOutsideTheListNamingTheListAndAFactThatIsNotAtTheEnd() {
        assertThat(StepNeedRules.gapsOf(1, WrittenStep.of("Look (looks): See the lamp from the quay. Met once: `lamp status`.", List.of())))
                .singleElement().extracting(StepGap::inWords).asString()
                .startsWith("step 1 after the merge is met once `lamp status`, which is not on the closed list of facts, so name one of these: `installed <task>`");
        assertThat(StepNeedRules.gapsOf(2, WrittenStep.of("Look (looks): See the lamp. Met once: `installed fit-lamp`. Then go home.", List.of())))
                .singleElement().extracting(StepGap::breaks).isEqualTo("names a fact otherwise than in one `Met once:` at its end");
        assertThat(StepNeedRules.gapsOf(3, WrittenStep.of("Look (looks): See the lamp. Met once: `installed fit-lamp`. Met once: `story fit-lamp`.", List.of())))
                .singleElement().extracting(StepGap::step).isEqualTo(3);
        assertThat(StepNeedRules.gapsOf(4, WrittenStep.of("Look (looks): See the lamp from the quay. Met once: `installed fit-lamp`.", List.of()))).isEqualTo(List.of());
    }

    @ParameterizedTest
    @ValueSource(strings = {"met once: `installed fit-lamp`.", "MET ONCE: `installed fit-lamp`.", "Met once `installed fit-lamp`.", "Met once : `installed fit-lamp`.",
            "Met  once: `installed fit-lamp`.", "Met once: installed fit-lamp.", "Met once: ``installed fit-lamp``.", "Done once: `installed fit-lamp`.",
            "`installed fit-lamp`", "Met once: `installed fit-lamp"})
    void refusesAFactWhoseMarkerIsMiswrittenRatherThanLeaveItUnread(String closing) {
        assertThat(StepNeedRules.gapsOf(1, WrittenStep.of("Word (server): Turn the lamp on for the night crew. " + closing, List.of())))
                .singleElement().extracting(StepGap::breaks).isEqualTo("names a fact otherwise than in one `Met once:` at its end");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Ask the two crews that met once in May for the tide table.", "Ask the harbour team to merge `merged-tides` into the table."})
    void leavesAStepThatNamesNoFactAlone(String act) {
        assertThat(StepNeedRules.gapsOf(1, WrittenStep.of("Word (another team): " + act, List.of()))).isEmpty();
    }

    @Test
    void namesEveryConfigurationFileItReads() {
        assertThat(ConfigurationFileName.values()).allSatisfy(file -> {
            assertThat(ConfigurationFileName.NAMES).contains("`" + file.written() + "`");
            assertThat(ConfigurationFileName.named(file.written())).isEqualTo(Optional.of(file));
        });
    }
}
