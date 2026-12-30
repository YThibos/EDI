package io.github.ythibos.edi.web.access;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import io.github.ythibos.edi.application.access.ConsoleAccess;
import io.github.ythibos.edi.application.primary.PrimarySessions;
import io.github.ythibos.edi.application.validation.ReportReview;
import io.github.ythibos.edi.application.worker.WorkerTokens;
import io.github.ythibos.edi.domain.primary.Standing;
import io.github.ythibos.edi.domain.rule.Rule;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

final class ApiTokenFilter extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(ApiTokenFilter.class);
    private static final String API = "/api";
    private static final Set<String> OPEN_PATHS = Set.of("/api/health", "/api/console/session");
    private static final List<String> REVIEWER_REACH = List.of("/api/hooks/", "/api/reviews/");
    private static final Set<String> READING_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private static final String BEARER = "Bearer ";
    private static final String SESSION = "EDI-Session";
    private static final String REFUSAL = "This call needs the EDI token from state/core.token in the EDI home, the token a worker got at launch, "
            + "or a console session the primary session opened.";
    private static final String CONSOLE_SESSION_REFUSAL = "This console session has ended, or a newer sign-in replaced it: "
            + "run edi console in the primary session to sign in again.";
    private static final String CONSOLE_HEADER_REFUSAL = "A console request that changes the fleet carries the console's own header, "
            + ConsoleSessionCookie.HEADER + ".";

    private final ApiToken token;
    private final PrimaryLaunchKey launchKey;
    private final WorkerTokens workerTokens;
    private final ReportReview reviews;
    private final PrimarySessions primarySessions;
    private final ConsoleAccess consoleAccess;
    private final CallerFirings firings;

    ApiTokenFilter(ApiToken token, PrimaryLaunchKey launchKey, WorkerTokens workerTokens, ReportReview reviews, PrimarySessions primarySessions,
            ConsoleAccess consoleAccess, CallerFirings firings) {
        this.token = token;
        this.launchKey = launchKey;
        this.workerTokens = workerTokens;
        this.reviews = reviews;
        this.primarySessions = primarySessions;
        this.consoleAccess = consoleAccess;
        this.firings = firings;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = decodedPathOf(request);
        return !isApi(path) || OPEN_PATHS.contains(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String bearer = bearerTokenOf(request);
        Optional<Caller> caller = bearer == null ? captainSignedInBy(request) : callerHolding(bearer, request);
        if (caller.isEmpty()) {
            String refusal = refusalOfAnUnknownCaller(bearer, request);
            firings.turnedAway(Rule.API_TOKEN, request, refusal);
            refuse(request, response, HttpStatus.UNAUTHORIZED, refusal);
        } else if (isAReviewerOutsideItsReach(caller.get(), request)) {
            firings.turnedAway(Rule.REVIEWER_REACH, caller.get(), Caller.ReviewerCaller.REACH);
            refuse(request, response, HttpStatus.FORBIDDEN, "This call is refused: " + Caller.ReviewerCaller.REACH);
        } else if (isAConsoleChangeWithoutItsHeader(caller.get(), request)) {
            firings.turnedAway(Rule.CONSOLE_HEADER, caller.get(), CONSOLE_HEADER_REFUSAL);
            refuse(request, response, HttpStatus.FORBIDDEN, CONSOLE_HEADER_REFUSAL);
        } else {
            request.setAttribute(Caller.ATTRIBUTE, caller.get());
            chain.doFilter(request, response);
        }
    }

    private static String refusalOfAnUnknownCaller(String bearer, HttpServletRequest request) {
        return bearer == null && ConsoleSessionCookie.presentedIn(request).isPresent() ? CONSOLE_SESSION_REFUSAL : REFUSAL;
    }

    private Optional<Caller> callerHolding(String presented, HttpServletRequest request) {
        if (token.admits(presented)) {
            return Optional.of(homeTokenHolder(request));
        }
        workerTokens.awaitTheLaunchIssuing(presented);
        return workerTokens.workerHolding(presented).<Caller>map(worker -> new Caller.WorkerCaller(worker.id()))
                .or(() -> reviews.reviewingWithToken(presented).map(reviewer -> new Caller.ReviewerCaller(reviewer.validation(), reviewer.kind())));
    }

    private static boolean isAReviewerOutsideItsReach(Caller caller, HttpServletRequest request) {
        String path = decodedPathOf(request);
        return caller instanceof Caller.ReviewerCaller && REVIEWER_REACH.stream().noneMatch(path::startsWith);
    }

    private Caller homeTokenHolder(HttpServletRequest request) {
        if (!launchKey.admits(request.getHeader(PrimaryLaunchKey.HEADER))) {
            return new Caller.Terminal();
        }
        UUID session = sessionOf(request);
        return Caller.holdingTheHomeToken(session, standingOf(session));
    }

    private Optional<Caller> captainSignedInBy(HttpServletRequest request) {
        return ConsoleSessionCookie.presentedIn(request).filter(consoleAccess::admits).map(_ -> new Caller.Captain());
    }

    private static boolean isAConsoleChangeWithoutItsHeader(Caller caller, HttpServletRequest request) {
        return caller instanceof Caller.Captain && !READING_METHODS.contains(request.getMethod()) && !ConsoleSessionCookie.headerCarriedBy(request);
    }

    private Standing standingOf(UUID session) {
        return session == null ? Standing.UNCLAIMED : primarySessions.standingOf(session);
    }

    private static String decodedPathOf(HttpServletRequest request) {
        return request.getServletPath() + Objects.requireNonNullElse(request.getPathInfo(), "");
    }

    private static boolean isApi(String path) {
        return path.equals(API) || path.startsWith(API + "/");
    }

    private static UUID sessionOf(HttpServletRequest request) {
        String session = request.getHeader(SESSION);
        try {
            return session == null || session.isBlank() ? null : UUID.fromString(session.strip());
        } catch (IllegalArgumentException malformed) {
            return null;
        }
    }

    private static String bearerTokenOf(HttpServletRequest request) {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        return authorization != null && authorization.startsWith(BEARER) ? authorization.substring(BEARER.length()) : null;
    }

    private static void refuse(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String refusal) throws IOException {
        logTheRefusalOfAChange(request, status, refusal);
        response.setStatus(status.value());
        if (status == HttpStatus.UNAUTHORIZED) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        response.setContentType(MediaType.TEXT_PLAIN_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().println(refusal);
    }

    private static void logTheRefusalOfAChange(HttpServletRequest request, HttpStatus status, String refusal) {
        if (!READING_METHODS.contains(request.getMethod())) {
            LOG.warn("Turned away {} {} with {}: {}", request.getMethod(), decodedPathOf(request), status.value(), refusal);
        }
    }
}
