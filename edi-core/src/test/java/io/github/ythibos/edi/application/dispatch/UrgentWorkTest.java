package io.github.ythibos.edi.application.dispatch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.application.supervision.RecoverFromOutage.RouteChange;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.authority.AnsweredQuestion;
import io.github.ythibos.edi.domain.authority.CaptainWordAct;
import io.github.ythibos.edi.domain.authority.Citation;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.OpenIssue;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.dispatch.CaptainOverride;
import io.github.ythibos.edi.domain.dispatch.CategoryId;
import io.github.ythibos.edi.domain.dispatch.EffortLevel;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.Route;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.authority.CallingSession;
import io.github.ythibos.edi.domain.primary.PromptId;
import io.github.ythibos.edi.domain.primary.SessionSource;
import io.github.ythibos.edi.domain.recovery.RecoveryAction;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.task.TaskSize;
import io.github.ythibos.edi.testing.ExampleHome;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@Tag("adapter")
class UrgentWorkTest {

    private static final String RULES = "config/dispatch-rules.json";
    private static final TaskId LAMP = new TaskId("fit-lamp");
    private static final Route OPUS_HIGH = new Route(new ModelId("claude-opus-5-5"), EffortLevel.HIGH);
    private static final Route SONNET_HIGH = new Route(new ModelId("claude-sonnet-5-5"), EffortLevel.HIGH);
    private static final CaptainOverride ON_SONNET = new CaptainOverride(SONNET_HIGH, "small items go to Sonnet");
    private static final String BY_THE_URGENT_RULE = "claude-opus-5-5 at high, chosen by the rule for urgent work on bugfix";
    private static final String REFUSED_BELOW = "fit-lamp's item is urgent, and the captain's override runs it on claude-sonnet-5-5 at high, below"
            + " claude-opus-5-5 at high, which the dispatch rules name for urgent work, so nothing was launched. Run it on claude-opus-5-5, or, to run one"
            + " urgent task on a smaller model, record the captain's word on it with edi captain said --task fit-lamp --for smaller-model --message <n>, or"
            + " have the captain choose a dialog option that opens with smaller-model and names fit-lamp and no other task.";
    private static final String REFUSED_UNREAD = "The priority of fit-lamp's item could not be read, and it would run on claude-sonnet-5-5 at high, below"
            + " claude-opus-5-5 at high, which the dispatch rules name for urgent work, so nothing was launched. Trying again is enough once its repository"
            + " answers.";
    private static final Pattern MODEL_IN_THE_BRIEF = Pattern.compile("- Model: claude-(?<model>\\w+)-5-5 at (?<effort>\\w+)(?<choice>.*)");

    @TempDir
    private Path directory;

    private TestHome home;

    @BeforeEach
    void prepareASmallDefect() throws IOException {
        home = WorkerFixtures.homeWithProjects(directory);
        home.storingWithTheirItemsRead(List.of(WorkerFixtures.sizedShip("fit-lamp", "EDI", "EDI-3", TaskSize.S)));
    }

    @Test
    void buildsASmallUrgentDefectOnTheModelForUrgentWorkAndNamesTheRuleInTheBriefAndTheAnswer() {
        labelled("priority-1-urgent");

        String brief = home.dispatchTask().previewBrief(new TaskReference.ById(LAMP), bugfix(null), CallingSession.UNNAMED);
        DispatchOutcome outcome = dispatched(null, CallingSession.UNNAMED);

        assertThat(brief).contains("- Model: " + BY_THE_URGENT_RULE + "\n");
        assertThat(outcome.launched().route()).hasToString(BY_THE_URGENT_RULE);
        assertThat(home.runtime().lastLaunch().route()).isEqualTo(OPUS_HIGH);
    }

    @Test
    void buildsASmallOrdinaryDefectOnTheSmallerModelAsBefore() {
        labelled("priority-2-high");

        assertThat(dispatched(null, CallingSession.UNNAMED).launched().route())
                .hasToString("claude-sonnet-5-5 at high, chosen by the override for EDI on bugfix of size S");
        assertThat(dispatchedAgain(ON_SONNET).launched().route()).hasToString("claude-sonnet-5-5 at high, chosen by the captain's override: small items go to Sonnet");
    }

    @Test
    void refusesAnOverrideBelowTheModelForUrgentWorkWithoutTheCaptainsWordAndLaunchesNothing() {
        labelled("priority-1-urgent");
        CallingSession session = primarySession();
        captainSays(session, "Fit the lamp today.", null);

        assertThatThrownBy(() -> dispatched(ON_SONNET, session)).isInstanceOf(Refusal.class).hasMessage(REFUSED_BELOW)
                .extracting(refused -> ((Refusal) refused).rule()).isEqualTo(Rule.URGENT_MODEL);
        assertThatThrownBy(() -> home.dispatchTask().previewBrief(new TaskReference.ById(LAMP), bugfix(ON_SONNET), session)).hasMessage(REFUSED_BELOW);

        assertThat(home.runtime().launches()).isEmpty();
        assertThat(home.dispatches().of(LAMP)).isEmpty();
    }

    @Test
    void asksForTheReadingOfTheItemBeforeTheCaptainsWordForASmallerModel() {
        home.storing(List.of(WorkerFixtures.sizedShip("fit-horn", "EDI", "EDI-4", TaskSize.S)));
        home.forge().holdsTheIssue(new RegisteredForge(new ForgeRepository(ForgeKind.GITHUB, "github.com", "example-owner/EDI"), "example-owner"),
                new OpenIssue("EDI-4 Fit the horn", List.of("priority-1-urgent")));

        assertThatThrownBy(() -> home.dispatchTask().dispatch(TaskReference.parse("fit-horn"), bugfix(ON_SONNET), CallingSession.UNNAMED, Actor.PRIMARY))
                .isInstanceOfSatisfying(Refusal.class, refused -> assertThat(refused.rule()).isEqualTo(Rule.ITEM_READ));
    }

    @Test
    void launchesOnTheSmallerModelOnTheCaptainsWordForItAndRecordsTheWordWithTheRoute() {
        labelled("priority-1-urgent");
        CallingSession session = primarySession();
        captainSays(session, "Sonnet will do\nfor the lamp.", CaptainWordAct.SMALLER_MODEL);
        String onTheWord = "chosen by the captain's override: small items go to Sonnet, on the captain's word \"Sonnet will do for the lamp.\"";

        assertThat(dispatched(ON_SONNET, session).launched().route()).hasToString("claude-sonnet-5-5 at high, " + onTheWord);
        home.runtime().closeEveryWindow();
        primarySession();
        home.relaunchWorker().relaunch(new TaskReference.ById(LAMP), Actor.PRIMARY);

        assertThat(home.runtime().lastLaunch().route()).isEqualTo(SONNET_HIGH);
        assertThat(home.events().ofTask(LAMP)).filteredOn(event -> List.of("TaskDispatched", "WorkerRelaunched").contains(event.type()))
                .extracting(event -> event.text("choice")).containsExactly(onTheWord, onTheWord);
    }

    @Test
    void takesADialogAnswerThatNamesTheTaskAsTheCaptainsWord() {
        labelled("priority-1-urgent");
        CallingSession session = primarySession();
        home.primaryHooks().dialogAnswered(session.id(), PromptId.UNNAMED, List.of(new AnsweredQuestion("Which model fits the lamp?", "smaller-model for fit-lamp", "")));

        assertThat(dispatched(ON_SONNET, session).launched().route().choice()).endsWith("on the captain's word \"smaller-model for fit-lamp\"");
    }

    @Test
    void relaunchesATaskThatBecameUrgentOnTheModelForUrgentWork() {
        dispatched(null, CallingSession.UNNAMED);
        assertThat(home.runtime().lastLaunch().route()).isEqualTo(SONNET_HIGH);
        labelled("priority-1-urgent");
        home.runtime().closeEveryWindow();

        assertThat(home.relaunchWorker().relaunch(new TaskReference.ById(LAMP), Actor.PRIMARY).route()).hasToString(BY_THE_URGENT_RULE);
    }

    @Test
    void refusesToRelaunchAnUrgentTaskOnItsEarlierOverrideBelowTheModelForUrgentWork() {
        dispatched(ON_SONNET, CallingSession.UNNAMED);
        labelled("priority-1-urgent");
        home.runtime().closeEveryWindow();

        assertThatThrownBy(() -> home.relaunchWorker().relaunch(new TaskReference.ById(LAMP), Actor.PRIMARY)).hasMessage(REFUSED_BELOW);

        assertThat(home.runtime().launches()).hasSize(1);
    }

    @Test
    void keepsNoOverrideARefusedRecoveryAskedFor() {
        home.storingWithTheirItemsRead(List.of(WorkerFixtures.sizedShip("fit-horn", "EDI", "EDI-4", TaskSize.S)));
        dispatched(null, CallingSession.UNNAMED);
        home.dispatchTask().dispatch(TaskReference.parse("fit-horn"), bugfix(null), CallingSession.UNNAMED, Actor.PRIMARY);
        labelled("priority-1-urgent");
        home.runtime().restartTheServer();
        home.judgeWorkers().judge();
        assertThat(home.outageList().list().entries()).filteredOn(entry -> entry.task().id().equals(LAMP)).singleElement()
                .satisfies(entry -> assertThat(entry.routeNow()).isEqualTo(OPUS_HIGH));

        assertThatThrownBy(() -> home.recoverFromOutage().answer(1, RecoveryAction.FRESH, new RouteChange(SONNET_HIGH.model(), null), Actor.PRIMARY))
                .hasMessageContaining(REFUSED_BELOW);
        home.recoverFromOutage().answer(1, RecoveryAction.FRESH, null, Actor.PRIMARY);

        assertThat(home.runtime().lastLaunch().route()).isEqualTo(OPUS_HIGH);
    }

    @Test
    void relaunchesATaskThatBecameUrgentAfterARecoveryNamedOnlyAnEffortOnTheModelForUrgentWorkAtThatEffort() {
        recoveredFromAnOutageWith(new RouteChange(null, EffortLevel.MEDIUM));
        assertThat(home.runtime().lastLaunch().route()).hasToString("claude-sonnet-5-5 at medium");
        labelled("priority-1-urgent");
        home.runtime().closeEveryWindow();

        assertThat(home.relaunchWorker().relaunch(new TaskReference.ById(LAMP), Actor.PRIMARY).route()).hasToString("claude-opus-5-5 at medium, chosen by"
                + " the rule for urgent work on bugfix, with the captain's answer to number 1 on the outage hold list");
    }

    @Test
    void refusesToRelaunchATaskThatBecameUrgentAfterARecoveryNamedTheSmallerModel() {
        recoveredFromAnOutageWith(new RouteChange(SONNET_HIGH.model(), EffortLevel.MEDIUM));
        labelled("priority-1-urgent");
        home.runtime().closeEveryWindow();

        assertThatThrownBy(() -> home.relaunchWorker().relaunch(new TaskReference.ById(LAMP), Actor.PRIMARY)).isInstanceOf(Refusal.class)
                .hasMessageContaining("the captain's override runs it on claude-sonnet-5-5 at medium, below claude-opus-5-5 at high");
    }

    @Test
    void keepsTheModelTheCaptainNamedWhenARecoveryNamesOnlyAnEffort() {
        dispatched(ON_SONNET, CallingSession.UNNAMED);
        recoveredFromAnOutage(new RouteChange(null, EffortLevel.MEDIUM));

        assertThat(home.dispatches().of(LAMP).orElseThrow().isHeldToAModelByTheCaptain()).isTrue();
    }

    @Test
    void refusesALaunchBelowTheModelForUrgentWorkWhileThePriorityCannotBeReadUntilItCan() {
        home.forge().answersNoIssues();
        assertThatThrownBy(() -> dispatched(null, CallingSession.UNNAMED)).isInstanceOf(Refusal.class).hasMessage(REFUSED_UNREAD);
        assertThat(home.runtime().launches()).isEmpty();

        home.forge().answersItsIssuesAgain();
        assertThat(dispatched(null, CallingSession.UNNAMED).launched().worker().route()).isEqualTo(SONNET_HIGH);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            # task     | category      | override          | word  | not urgent    | urgent                  | not readable
            fit-lamp   | documentation |                   | false | sonnet low    | sonnet low              | sonnet low
            fit-lamp   | documentation | sonnet            | false | sonnet high   | sonnet high             | sonnet high
            fit-lamp   | bugfix        |                   | false | sonnet high   | opus high               | trying again
            fit-lamp   | bugfix        |                   | true  | sonnet high   | opus high               | trying again
            fit-lamp   | bugfix        | effort for sonnet | false | sonnet medium | opus medium             | trying again
            fit-lamp   | bugfix        | effort for sonnet | true  | sonnet medium | opus medium             | trying again
            fit-anchor | bugfix        |                   | false | opus high     | opus high               | opus high
            fit-anchor | bugfix        | effort for opus   | false | opus medium   | opus medium             | opus medium
            fit-lamp   | bugfix        | opus              | false | opus high     | opus high               | opus high
            fit-lamp   | bugfix        | sonnet            | false | sonnet high   | the captain's word      | trying again
            fit-lamp   | bugfix        | sonnet            | true  | sonnet high   | sonnet high on the word | sonnet high on the word
            """, quoteCharacter = '"')
    void holdsEveryLaunchToTheTableOfTheRecord(String task, String category, String override, boolean word, String notUrgent, String urgent,
            String notReadable) {
        home.storingWithTheirItemsRead(List.of(WorkerFixtures.sizedShip("fit-anchor", "EDI", "EDI-3", TaskSize.M)));
        if (word) {
            captainSays(primarySession(), "Sonnet will do for the lamp.", CaptainWordAct.SMALLER_MODEL);
        }
        DispatchRequest request = new DispatchRequest(new CategoryId(category), "", List.of(), overrideTo(override));

        assertThat(runsOnOrAsksFor(task, request)).isEqualTo(notUrgent);
        labelled("priority-1-urgent");
        assertThat(runsOnOrAsksFor(task, request)).isEqualTo(urgent);
        home.forge().answersNoIssues();
        assertThat(runsOnOrAsksFor(task, request)).isEqualTo(notReadable);
    }

    @Test
    void takesTheCaptainsWordWhileThePriorityCannotBeReadOnlyForAnOverrideThatNamesTheSmallerModel() {
        CallingSession session = primarySession();
        captainSays(session, "Sonnet will do for the lamp.", CaptainWordAct.SMALLER_MODEL);
        home.forge().answersNoIssues();

        assertThatThrownBy(() -> dispatched(null, session)).isInstanceOf(Refusal.class).hasMessage(REFUSED_UNREAD);
        assertThatThrownBy(() -> dispatched(CaptainOverride.ofTheEffortAlone(SONNET_HIGH, "high will do"), session)).isInstanceOf(Refusal.class)
                .hasMessage(REFUSED_UNREAD);
        assertThat(dispatched(ON_SONNET, session).launched().worker().route()).isEqualTo(SONNET_HIGH);
    }

    @Test
    void launchesWhatRunsOnTheModelForUrgentWorkOrBuildsNothingWhileThePriorityCannotBeRead() {
        home.storingWithTheirItemsRead(List.of(WorkerFixtures.sizedShip("fit-horn", "EDI", "EDI-4", TaskSize.M), WorkerFixtures.queuedShip("tell-tale", "EDI", "EDI-5")));
        home.forge().answersNoIssues();

        home.dispatchTask().dispatch(TaskReference.parse("fit-horn"), bugfix(null), CallingSession.UNNAMED, Actor.PRIMARY);
        home.dispatchTask().dispatch(TaskReference.parse("tell-tale"), new DispatchRequest(new CategoryId("documentation"), "", List.of(), null),
                CallingSession.UNNAMED, Actor.PRIMARY);

        assertThat(home.runtime().launches()).hasSize(2);
    }

    @Test
    void routesAnUrgentItemAsAnyOtherWhenTheRulesNameNoRouteForUrgentWork() throws IOException {
        home.writing(RULES, ExampleHome.file(RULES).replace("\"urgent\":", "\"retired\":"));
        labelled("priority-1-urgent");

        assertThat(dispatched(null, CallingSession.UNNAMED).launched().worker().route()).isEqualTo(SONNET_HIGH);
    }

    @Test
    void namesTheRuleForUrgentWorkInTheBriefANoteRewritesAlsoAfterARestartOfTheCore() throws IOException {
        labelled("priority-1-urgent");
        dispatched(null, CallingSession.UNNAMED);
        home.forgetThePrioritiesItRead();

        home.noteTask().note(new TaskReference.ById(LAMP), "The lamp is brass.", Actor.PRIMARY);

        assertThat(Files.readString(home.workersRoot().taskDirectory(LAMP).resolve("brief.md"))).contains("- Model: " + BY_THE_URGENT_RULE + "\n", "The lamp is brass.");
    }

    @Test
    void asksTheForgeForNoPriorityWhenANoteRewritesTheBriefAndTheRulesNameNoRouteForUrgentWork() throws IOException {
        home.writing(RULES, ExampleHome.file(RULES).replace("\"urgent\":", "\"retired\":"));
        dispatched(null, CallingSession.UNNAMED);

        home.noteTask().note(new TaskReference.ById(LAMP), "The lamp is brass.", Actor.PRIMARY);

        assertThat(home.forge().issueListings()).isZero();
    }

    private void labelled(String priority) {
        home.forge().holdsTheIssue(new RegisteredForge(new ForgeRepository(ForgeKind.GITHUB, "github.com", "example-owner/EDI"), "example-owner"),
                new OpenIssue("EDI-3 Fit the lamp", List.of("backlog", priority)));
    }

    private static DispatchRequest bugfix(CaptainOverride captainsOverride) {
        return new DispatchRequest(CategoryId.BUGFIX, "", List.of(), captainsOverride);
    }

    private DispatchOutcome dispatched(CaptainOverride captainsOverride, CallingSession session) {
        return home.dispatchTask().dispatch(new TaskReference.ById(LAMP), bugfix(captainsOverride), session, Actor.PRIMARY);
    }

    private DispatchOutcome dispatchedAgain(CaptainOverride captainsOverride) {
        home.runtime().closeEveryWindow();
        return dispatched(captainsOverride, CallingSession.UNNAMED);
    }

    private CallingSession primarySession() {
        UUID session = UUID.randomUUID();
        home.primaryHooks().sessionStarted(session, null, SessionSource.LAUNCH);
        return new CallingSession(session);
    }

    private void captainSays(CallingSession session, String words, CaptainWordAct act) {
        home.primaryHooks().promptSubmitted(session.id(), null, PromptId.UNNAMED, words, null);
        int typed = home.captainMessages().sentIn(session.id()).messages().getLast().number();
        home.captainsWord().record(session, new Citation.WholeMessage(typed), new TaskReference.ById(LAMP), null, act, Actor.PRIMARY);
    }

    private void recoveredFromAnOutageWith(RouteChange change) {
        dispatched(null, CallingSession.UNNAMED);
        recoveredFromAnOutage(change);
    }

    private void recoveredFromAnOutage(RouteChange change) {
        home.storingWithTheirItemsRead(List.of(WorkerFixtures.sizedShip("fit-horn", "EDI", "EDI-4", TaskSize.S)));
        home.dispatchTask().dispatch(TaskReference.parse("fit-horn"), bugfix(null), CallingSession.UNNAMED, Actor.PRIMARY);
        home.runtime().restartTheServer();
        home.judgeWorkers().judge();
        home.recoverFromOutage().answer(1, RecoveryAction.FRESH, change, Actor.PRIMARY);
    }

    private static CaptainOverride overrideTo(String override) {
        return switch (override) {
            case null -> null;
            case "effort for sonnet" -> CaptainOverride.ofTheEffortAlone(new Route(SONNET_HIGH.model(), EffortLevel.MEDIUM), "medium will do");
            case "effort for opus" -> CaptainOverride.ofTheEffortAlone(new Route(OPUS_HIGH.model(), EffortLevel.MEDIUM), "medium will do");
            case "opus" -> new CaptainOverride(OPUS_HIGH, "the strongest model");
            case "sonnet" -> ON_SONNET;
            default -> throw new IllegalArgumentException("No override is called " + override + ".");
        };
    }

    private String runsOnOrAsksFor(String task, DispatchRequest request) {
        try {
            return modelNamedIn(home.dispatchTask().previewBrief(TaskReference.parse(task), request, CallingSession.UNNAMED));
        } catch (Refusal refused) {
            return whatItAsksFor(refused);
        }
    }

    private static String modelNamedIn(String brief) {
        Matcher model = MODEL_IN_THE_BRIEF.matcher(brief);
        assertThat(model.find()).isTrue();
        return model.group("model") + " " + model.group("effort") + (model.group("choice").contains("on the captain's word") ? " on the word" : "");
    }

    private static String whatItAsksFor(Refusal refused) {
        assertThat(refused.rule()).isEqualTo(Rule.URGENT_MODEL);
        return refused.getMessage().contains("could not be read") ? "trying again" : "the captain's word";
    }
}
