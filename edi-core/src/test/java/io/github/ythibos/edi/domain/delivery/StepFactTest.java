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

    @ParameterizedTest
    @ValueSource(strings = {"Met once: `installed fit-lamp`.", "Met once: `lamp status`.", "met once: `installed fit-lamp`.", "Met once: `installed fit-lamp`. Then go home."})
    void refusesAnyFactOnALookSinceOnlyTheCaptainsTickClosesIt(String closing) {
        WrittenStep look = WrittenStep.of("Look (looks): See the lamp from the quay. " + closing, List.of());

        assertThat(look.factToRead()).isEmpty();
        assertThat(StepNeedRules.gapsOf(1, look)).singleElement().extracting(StepGap::inWords).isEqualTo("step 1 after the merge names a fact on a `Look`, which only the"
                + " captain's own tick closes, so leave the fact and the words `met once` out, or write the step as a `Word` or a `Check:` when a fact can show it done");
    }

    @Test
    void refusesAFactOutsideTheListNamingTheListAndAFactThatIsNotAtTheEnd() {
        assertThat(StepNeedRules.gapsOf(1, WrittenStep.of("Word (server): Turn the lamp on for the night crew. Met once: `lamp status`.", List.of())))
                .singleElement().extracting(StepGap::inWords).asString()
                .startsWith("step 1 after the merge is met once `lamp status`, which is not on the closed list of facts, so name one of these: `installed <task>`");
        assertThat(StepNeedRules.gapsOf(2, WrittenStep.of("Word (server): Turn the lamp on for the night crew. Met once: `installed fit-lamp`. Then go home.", List.of())))
                .singleElement().extracting(StepGap::breaks).isEqualTo("names a fact otherwise than in one `Met once:` at its end");
        assertThat(StepNeedRules.gapsOf(3, WrittenStep.of("Word (server): Turn the lamp on for the night crew. Met once: `installed fit-lamp`. Met once: `story fit-lamp`.", List.of())))
                .singleElement().extracting(StepGap::step).isEqualTo(3);
        assertThat(StepNeedRules.gapsOf(4, WrittenStep.of("Word (server): Turn the lamp on for the night crew. Met once: `installed fit-lamp`.", List.of()))).isEqualTo(List.of());
    }

    @ParameterizedTest
    @ValueSource(strings = {"met once: `installed fit-lamp`.", "MET ONCE: `installed fit-lamp`.", "Met once `installed fit-lamp`.", "Met once : `installed fit-lamp`.",
            "Met  once: `installed fit-lamp`.", "Met once: installed fit-lamp.", "Met once: ``installed fit-lamp``.", "Done once: `installed fit-lamp`.",
            "`installed fit-lamp`", "Met once: `installed fit-lamp", "Met once installed fit-lamp.", "Met once - `lamp status`.", "Met-once: `lamp status`.",
            "Met once the lamp burns.",
            "`Met once: installed fit-lamp`.", "`` Met once: `installed fit-lamp`. ``", "`Met once:` `installed fit-lamp`.", "`Met once`: lamp status.",
            "**Met once:** `installed fit-lamp`.", "Met `once`: lamp status.", "met_once: lamp status.", "Metonce: lamp status.",
            "_Met once: installed fit-lamp_.", "__Met once:__ `lamp status`.", "_Met once_: lamp status.", "~~Met~~ *once* lamp status.",
            "The two crews met once in May.", "Done once: `story fit-lamp`."})
    void refusesAFactWhoseMarkerIsMiswrittenRatherThanLeaveItUnread(String closing) {
        assertThat(StepNeedRules.gapsOf(1, WrittenStep.of("Word (server): Turn the lamp on for the night crew. " + closing, List.of())))
                .singleElement().extracting(StepGap::breaks).isEqualTo("names a fact otherwise than in one `Met once:` at its end");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Ask the two crews that met in May for the tide table once more.", "Ask the harbour team to merge `merged-tides` into the table.",
            "Ask the harbour team for the tide table they met onceover with.", "Ask the harbour team for the lamp, done when installed fit-lamp."})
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
