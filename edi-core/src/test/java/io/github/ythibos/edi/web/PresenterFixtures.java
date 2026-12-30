package io.github.ythibos.edi.web;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import org.springframework.mock.env.MockEnvironment;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.application.fleet.OpenDecision;
import io.github.ythibos.edi.application.fleet.TaskFiles;
import io.github.ythibos.edi.application.fleet.WaitingBoard;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.board.BoardBinding;
import io.github.ythibos.edi.domain.board.BoardId;
import io.github.ythibos.edi.domain.decision.AnswerChannel;
import io.github.ythibos.edi.domain.decision.CaptainAnswer;
import io.github.ythibos.edi.domain.decision.Decision;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.domain.decision.OptionKey;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.task.Hold;
import io.github.ythibos.edi.domain.task.HoldUntil;
import io.github.ythibos.edi.domain.task.Intake;
import io.github.ythibos.edi.domain.task.Task;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.task.TaskKind;
import io.github.ythibos.edi.testing.BoardRounds;
import io.github.ythibos.edi.testing.Cards;
import io.github.ythibos.edi.testing.ManualClock;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.web.console.FileAddresses;
import io.github.ythibos.edi.web.console.SitrepConsolePresenter;
import io.github.ythibos.edi.web.console.StepTextPresenter;
import io.github.ythibos.edi.web.decision.DecisionLines;
import io.github.ythibos.edi.web.personality.PersonalityText;
import io.github.ythibos.edi.web.presence.PresenceWords;
import io.github.ythibos.edi.web.primary.SessionStartDigestText;
import io.github.ythibos.edi.web.report.CaptainReportPresenter;
import io.github.ythibos.edi.web.text.Moments;
import io.github.ythibos.edi.web.worker.HealthWords;
import io.github.ythibos.edi.web.worker.WorkerListText;

public final class PresenterFixtures {

    public static final Instant AT = Instant.parse("2026-10-15T09:30:00Z");

    private PresenterFixtures() {
    }

    public static Moments moments() {
        return new Moments(new ManualClock(AT));
    }

    public static PresenceWords presenceWords() {
        return new PresenceWords(moments());
    }

    public static HealthWords healthWords() {
        return new HealthWords(moments());
    }

    public static DecisionLines decisionLines() {
        return new DecisionLines(moments());
    }

    public static WorkerListText workerListText() {
        return new WorkerListText(healthWords());
    }

    public static SessionStartDigestText sessionStartDigestText() {
        return new SessionStartDigestText(workerListText(), new PersonalityText(), presenceWords(), healthWords(), moments());
    }

    public static CaptainReportPresenter captainReportPresenter() {
        return new CaptainReportPresenter(presenceWords(), moments());
    }

    public static final Path INVENTED_HOME = Path.of("/srv/edi-home");
    public static final Path INVENTED_USER_HOME = Path.of("/srv/captain");

    public static SitrepConsolePresenter sitrepConsolePresenter() {
        return sitrepConsolePresenter(new EdiHome(INVENTED_HOME));
    }

    public static SitrepConsolePresenter sitrepConsolePresenter(EdiHome home) {
        return new SitrepConsolePresenter(presenceWords(), stepTextPresenter(home, ""));
    }

    public static StepTextPresenter stepTextPresenter(EdiHome home, String systemsWslDistribution) {
        return new StepTextPresenter(new TaskFiles(home, TestHome.workersRootIn(home)), fileAddresses(home, systemsWslDistribution));
    }

    public static FileAddresses fileAddresses(EdiHome home, String systemsWslDistribution) {
        return new FileAddresses(new MachineProfile(home), new MockEnvironment().withProperty("WSL_DISTRO_NAME", systemsWslDistribution), INVENTED_USER_HOME);
    }

    public static Task lantern() {
        return Task.queued(new TaskId("lantern"),
                new Intake(TaskKind.SHIP, "Rework the lantern", List.of(new ProjectName("harness"), new ProjectName("garden")), WorkKey.parse("HRN-3"), null, List.of(), null, null),
                "", AT);
    }

    public static Task heldHorn() {
        return Task.queued(new TaskId("fog-horn"),
                        new Intake(TaskKind.SHIP, "Tune the horn", List.of(new ProjectName("harness")), null, null, List.of(new TaskId("lantern")), null, null),
                        "", AT)
                .held(new Hold.Deferral("after the storm", HoldUntil.day(LocalDate.of(2026, 11, 1)), AT));
    }

    public static Task captainItem() {
        return Task.queued(new TaskId("lamp-choice"), new Intake(TaskKind.CAPTAIN, "Choose the lamp", List.of(), null, null, List.of(), null, null), "", AT);
    }

    public static Decision openDecision() {
        return Decision.raised(new DecisionNumber(58), new TaskId("lamp-choice"), Cards.card("Which lamp?"), AT);
    }

    public static Decision answeredDecision() {
        return openDecision().answered(new CaptainAnswer("D58, A\nand keep the old one", new OptionKey('A'), "The simple lamp.", AT.plusSeconds(600), AnswerChannel.CHAT));
    }

    public static WaitingBoard boardBinding(String subject, int firstNumber, int bound) {
        Task research = Task.queued(new TaskId(subject + "-research"),
                new Intake(TaskKind.SCOUT, "Research the " + subject, List.of(new ProjectName("harness")), null, null, List.of(), null, null), "", AT);
        List<OpenDecision> decisions = IntStream.range(firstNumber, firstNumber + bound)
                .mapToObj(number -> new OpenDecision(Decision.raised(new DecisionNumber(number), research.id(), Cards.card("Which " + subject + "?"), AT), research, false))
                .toList();
        List<BoardBinding> bindings = decisions.stream().map(open -> BoardBinding.byNumber(open.decision().number())).toList();
        return new WaitingBoard(new Board(new BoardId(firstNumber), research.id(), "board.html", BoardRounds.LINK, bindings, 0, 1, AT, null, null), research,
                decisions);
    }
}
