package io.github.ythibos.edi.adapter.browser;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.adapter.process.Program;
import io.github.ythibos.edi.adapter.process.ProgramCall;
import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.adapter.process.ProgramRun;
import io.github.ythibos.edi.domain.task.TaskId;

@Component
public class WorkersBrowser {

    private static final List<String> INSTALLED_NAMES = List.of("google-chrome", "google-chrome-stable", "chromium");
    private static final List<FetchedBrowsers> FETCHED = List.of(
            new FetchedBrowsers("puppeteer/chrome", "linux"), new FetchedBrowsers("ms-playwright", "chromium-"));
    private static final List<String> OPENING_AN_EMPTY_PAGE = List.of("--headless", "--dump-dom", "about:blank");
    private static final String A_PAGE = "<html";
    private static final Duration A_BROWSER_STARTS_WITHIN = Duration.ofSeconds(20);
    private static final Duration AN_UNUSED_BROWSER_STOPS_AFTER = Duration.ofMinutes(30);

    private final ExternalPrograms programs;
    private final EdiHome home;
    private final String searchPath;
    private final Path caches;
    private final Duration patience;

    @Autowired
    public WorkersBrowser(ExternalPrograms programs, EdiHome home, @Value("${edi.machine.path}") String searchPath,
            @Value("${edi.workers.browser-caches}") Path caches) {
        this(programs, home, searchPath, caches, A_BROWSER_STARTS_WITHIN);
    }

    WorkersBrowser(ExternalPrograms programs, EdiHome home, String searchPath, Path caches, Duration patience) {
        this.programs = programs;
        this.home = home;
        this.searchPath = searchPath;
        this.caches = caches;
        this.patience = patience;
    }

    public Map<String, String> environmentFor(TaskId task) {
        return located().map(browser -> environmentNaming(browser, task)).orElse(Map.of());
    }

    public Optional<String> whyNoneStarts() {
        return located().map(this::whyItDoesNotStart).orElseGet(() -> Optional.of(isNowhere()));
    }

    static boolean isAProgram(Path place) {
        return place.isAbsolute() && Files.isRegularFile(place) && Files.isExecutable(place);
    }

    private Optional<Path> located() {
        return installed().or(this::fetched);
    }

    private Optional<Path> installed() {
        return INSTALLED_NAMES.stream().flatMap(this::onThePath).findFirst();
    }

    private Stream<Path> onThePath(String name) {
        return Arrays.stream(searchPath.split(File.pathSeparator)).filter(directory -> !directory.isBlank())
                .flatMap(directory -> inDirectory(directory, name).stream()).filter(WorkersBrowser::isAProgram);
    }

    private static Optional<Path> inDirectory(String directory, String name) {
        try {
            return Optional.of(Path.of(directory).resolve(name));
        } catch (InvalidPathException unwritable) {
            return Optional.empty();
        }
    }

    private Optional<Path> fetched() {
        return FETCHED.stream().flatMap(browsers -> browsers.newestIn(caches).stream()).findFirst();
    }

    private static Map<String, String> environmentNaming(Path browser, TaskId task) {
        return Map.of(
                "EDI_BROWSER", browser.toString(),
                "CHROME_DEVTOOLS_AXI_EXECUTABLE_PATH", browser.toString(),
                "CHROME_DEVTOOLS_AXI_SESSION", task.value(),
                "CHROME_DEVTOOLS_AXI_IDLE_TIMEOUT_MS", Long.toString(AN_UNUSED_BROWSER_STOPS_AFTER.toMillis()));
    }

    private Optional<String> whyItDoesNotStart(Path browser) {
        try {
            ProgramRun run = programs.runWithin(openingAnEmptyPageIn(browser), patience);
            return showsAPage(run) ? Optional.empty() : Optional.of(doesNotStart(browser, complaintOf(run)));
        } catch (ProgramFailure unable) {
            return Optional.of(doesNotStart(browser, unable.getMessage()));
        }
    }

    private ProgramCall openingAnEmptyPageIn(Path browser) {
        return ProgramCall.of(Program.CHROME, browser.toString(), home.root(), OPENING_AN_EMPTY_PAGE);
    }

    private static boolean showsAPage(ProgramRun run) {
        return run.succeeded() && run.output().contains(A_PAGE);
    }

    private static String complaintOf(ProgramRun run) {
        return run.errors().lines().map(String::strip).filter(line -> !line.isEmpty()).findFirst()
                .orElseGet(() -> "it ended with exit code " + run.exitCode() + " and showed no page.");
    }

    private static String doesNotStart(Path browser, String complaint) {
        return "The browser the workers open pages in, " + browser + ", does not start: " + complaint;
    }

    private String isNowhere() {
        String fetchedInto = FETCHED.stream().map(browsers -> browsers.in(caches).toString()).collect(Collectors.joining(" nor in "));
        return "The workers have no browser to open a page in: none of " + String.join(", ", INSTALLED_NAMES) + " is on the PATH, and none was fetched in "
                + fetchedInto + "; install Google Chrome or Chromium, or fetch one with npx playwright install chromium.";
    }
}
