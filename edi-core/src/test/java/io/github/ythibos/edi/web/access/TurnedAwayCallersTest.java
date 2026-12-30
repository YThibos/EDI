package io.github.ythibos.edi.web.access;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import io.github.ythibos.edi.domain.console.ConsoleSession;
import io.github.ythibos.edi.domain.event.Actor;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.validation.Reviewer;
import io.github.ythibos.edi.domain.validation.ReviewerKind;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.RecordingProjectBuild;
import io.github.ythibos.edi.testing.TestHome;
import io.github.ythibos.edi.testing.WorkerFixtures;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;

@Tag("adapter")
class TurnedAwayCallersTest {

    private static final int BURST = 50;
    private static final int CORE_PORT = 5490;

    @TempDir
    private Path directory;

    private TestHome home;
    private CallerFirings firings;

    @BeforeEach
    void openAHome() throws IOException {
        home = TestHome.in(directory);
        firings = new CallerFirings(home.firedRules(), home.clock());
    }

    @Test
    void recordsABurstOfCallsWithoutATokenAsOneFiringAMinute() throws IOException, ServletException {
        ApiTokenFilter filter = filterOverTheHome();

        List<Integer> burst = statusesOf(filter, BURST, TurnedAwayCallersTest::callWithoutAToken);
        long firedInTheBurst = firingsOf(Rule.API_TOKEN);
        home.clock().advance(Duration.ofMinutes(1));
        List<Integer> aMinuteLater = statusesOf(filter, 1, TurnedAwayCallersTest::callWithoutAToken);

        assertThat(burst).hasSize(BURST).containsOnly(401);
        assertThat(aMinuteLater).containsExactly(401);
        assertThat(firedInTheBurst).isOne();
        assertThat(firingsOf(Rule.API_TOKEN)).isEqualTo(2);
    }

    @Test
    void recordsABurstOfCallsAddressedToAnotherHostAsOneFiringAMinute() throws IOException, ServletException {
        LoopbackHostFilter filter = new LoopbackHostFilter(firings);

        List<Integer> burst = statusesOf(filter, BURST, TurnedAwayCallersTest::callToAnotherHost);

        assertThat(burst).hasSize(BURST).containsOnly(421);
        assertThat(firingsOf(Rule.LOOPBACK_HOST)).isOne();
    }

    @Test
    void tellsAConsoleSessionThatHasExpiredHowToSignInAgainAndAdmitsItBeforeThen() throws IOException, ServletException {
        ApiTokenFilter filter = filterOverTheHome();
        Cookie session = consoleSessionOpened();

        MockHttpServletResponse whileOpen = answerFrom(filter, session);
        home.clock().advance(ConsoleSession.LIFETIME.plusSeconds(1));
        MockHttpServletResponse afterwards = answerFrom(filter, session);

        assertThat(whileOpen.getStatus()).isEqualTo(200);
        assertThat(afterwards.getStatus()).isEqualTo(401);
        assertThat(afterwards.getContentAsString()).isEqualTo("This console session has ended, or a newer sign-in replaced it: "
                + "run edi console in the primary session to sign in again.\n");
    }

    @ParameterizedTest
    @EnumSource(ReviewerKind.class)
    void letsTheTokenOfAReviewerAndOfAnEndToEndSessionReachOnlyItsHooksAndItsReport(ReviewerKind kind) throws IOException, ServletException {
        TestHome fleet = WorkerFixtures.homeWithProjects(directory.resolve("fleet"));
        fleet.buildingWith(new RecordingProjectBuild(fleet.clock()));
        WorkerFixtures.harnessWith(fleet, "validation: edi", "endToEnd: true").queueingValidationsByHand();
        Worker worker = WorkerFixtures.dispatchedShip(fleet, "fit-lamp", "HRN-3");
        FixtureRepository.at(fleet.workersRoot().copyOf(new ProjectName("harness"), worker.id().task())).write("lamp.txt", "brass\n")
                .commit("HRN-3 Fit the lamp");
        fleet.startValidation().validateTheCopyOf(worker.id().task(), Actor.worker(worker.id()));
        fleet.verifyTheQueuedValidations();
        Reviewer reviewer = launched(fleet, kind);
        String token = Files.readString(fleet.runtime().lastLaunch().stateDirectory().resolve("token")).strip();
        CallerFirings fleetFirings = new CallerFirings(fleet.firedRules(), fleet.clock());
        ApiTokenFilter filter = new ApiTokenFilter(ApiToken.issuedInto(directory.resolve("fleet-core.token")),
                PrimaryLaunchKey.keptIn(directory.resolve("fleet-primary-launch.key")), fleet.workerTokens(), fleet.reportReview(),
                fleet.primarySessions(), fleet.consoleAccess(), fleetFirings);

        MockHttpServletResponse report = callWith(filter, token, "POST", "/api/reviews/report");
        MockHttpServletResponse hook = callWith(filter, token, "POST", "/api/hooks/pre-tool-use");
        MockHttpServletResponse status = callWith(filter, token, "POST", "/api/status");
        fleet.reportReview().report(reviewer.validation(), "{\"findings\": []}");
        MockHttpServletResponse afterTheReport = callWith(filter, token, "POST", "/api/reviews/report");

        assertThat(report.getStatus()).isEqualTo(200);
        assertThat(hook.getStatus()).isEqualTo(200);
        assertThat(status.getStatus()).isEqualTo(403);
        assertThat(status.getContentAsString()).contains("a reviewer or an end-to-end session only answers its hooks and reports with edi review report.");
        assertThat(fleet.jdbc().sql("select count(*) from rule_fired where rule = :rule").param("rule", Rule.REVIEWER_REACH.id())
                .query(Long.class).single()).isOne();
        assertThat(afterTheReport.getStatus()).isEqualTo(401);
    }

    private static Reviewer launched(TestHome fleet, ReviewerKind kind) {
        Reviewer reader = fleet.reviewerLaunches().launchTheNextInTurn().orElseThrow();
        if (kind == ReviewerKind.READER) {
            return reader;
        }
        fleet.reportReview().report(reader.validation(), "{\"findings\": []}");
        return fleet.reviewerLaunches().launchTheNextInTurn().orElseThrow();
    }

    private static MockHttpServletResponse callWith(ApiTokenFilter filter, String token, String method, String path)
            throws IOException, ServletException {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        request.setLocalPort(CORE_PORT);
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    private ApiTokenFilter filterOverTheHome() throws IOException {
        return new ApiTokenFilter(ApiToken.issuedInto(directory.resolve("core.token")), PrimaryLaunchKey.keptIn(directory.resolve("primary-launch.key")),
                home.workerTokens(), home.reportReview(), home.primarySessions(), home.consoleAccess(), firings);
    }

    private Cookie consoleSessionOpened() {
        String link = home.consoleAccess().issueSignInLink();
        String session = home.consoleAccess().openSession(link).orElseThrow();
        return new Cookie(ConsoleSessionCookie.nameServedOn(CORE_PORT), session);
    }

    private static MockHttpServletResponse answerFrom(ApiTokenFilter filter, Cookie session) throws IOException, ServletException {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/decisions/D1/answer");
        request.setServletPath("/api/decisions/D1/answer");
        request.setLocalPort(CORE_PORT);
        request.setCookies(session);
        request.addHeader(ConsoleSessionCookie.HEADER, "1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    private static List<Integer> statusesOf(OncePerRequestFilter filter, int calls, Supplier<MockHttpServletRequest> call)
            throws IOException, ServletException {
        List<Integer> statuses = new ArrayList<>();
        for (int sent = 0; sent < calls; sent++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(call.get(), response, new MockFilterChain());
            statuses.add(response.getStatus());
        }
        return statuses;
    }

    private static MockHttpServletRequest callWithoutAToken() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/backlog");
        request.setServletPath("/api/backlog");
        return request;
    }

    private static MockHttpServletRequest callToAnotherHost() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/health");
        request.setServletPath("/api/health");
        request.setLocalPort(CORE_PORT);
        request.addHeader("Host", "rebound.example:" + CORE_PORT);
        return request;
    }

    private long firingsOf(Rule rule) {
        return home.jdbc().sql("select count(*) from rule_fired where rule = :rule").param("rule", rule.id()).query(Long.class).single();
    }
}
