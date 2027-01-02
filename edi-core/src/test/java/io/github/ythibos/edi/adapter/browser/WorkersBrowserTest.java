package io.github.ythibos.edi.adapter.browser;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.testing.Patience;
import io.github.ythibos.edi.testing.StandInScripts;

@Tag("adapter")
class WorkersBrowserTest {

    private static final TaskId TASK = new TaskId("fit-lamp");
    private static final String STARTS = "#!/bin/sh\n[ \"$*\" = '--headless --dump-dom about:blank' ] && echo '<html><head></head><body></body></html>'\n";
    private static final String MISSES_A_LIBRARY = "#!/bin/sh\necho 'chrome: error while loading shared libraries: libnspr4.so: cannot open shared object file' >&2\nexit 127\n";

    @TempDir
    private Path directory;

    @Test
    void givesAWorkerTheInstalledBrowserBeforeAFetchedOneInASessionOfItsOwnThatStopsByItself() throws IOException {
        Path installed = StandInScripts.installed(directory.resolve("bin/google-chrome"), STARTS);
        fetched("puppeteer/chrome/linux-150.0.7871.24", STARTS);

        assertThat(browser().environmentFor(TASK)).isEqualTo(Map.of(
                "EDI_BROWSER", installed.toString(),
                "CHROME_DEVTOOLS_AXI_EXECUTABLE_PATH", installed.toString(),
                "CHROME_DEVTOOLS_AXI_SESSION", "fit-lamp",
                "CHROME_DEVTOOLS_AXI_IDLE_TIMEOUT_MS", "1800000"));
    }

    @Test
    void givesAWorkerTheNewestFetchedBrowserThatIsWhole() throws IOException {
        fetched("puppeteer/chrome/linux-99.0.4844.51", STARTS);
        Path newest = fetched("puppeteer/chrome/linux-150.0.7871.24", STARTS);
        Files.createDirectories(directory.resolve("caches/puppeteer/chrome/linux-151.0.1.1/chrome-linux64"));

        assertThat(browser().environmentFor(TASK)).containsEntry("EDI_BROWSER", newest.toString());
    }

    @Test
    void takesAWholeBrowserOfPlaywrightAndNeverItsHeadlessShell() throws IOException {
        fetched("ms-playwright/chromium_headless_shell-1300", STARTS);
        Path whole = fetched("ms-playwright/chromium-1228", STARTS);

        assertThat(browser().environmentFor(TASK)).containsEntry("EDI_BROWSER", whole.toString());
    }

    @Test
    void takesABrowserOfPuppeteerBeforeOneOfPlaywrightSinceTheirReleasesAreNumberedApart() throws IOException {
        fetched("ms-playwright/chromium-1228", STARTS);
        Path ofPuppeteer = fetched("puppeteer/chrome/linux-150.0.7871.24", STARTS);

        assertThat(browser().environmentFor(TASK)).containsEntry("EDI_BROWSER", ofPuppeteer.toString());
    }

    @Test
    void saysNothingOfABrowserThatStarts() throws IOException {
        fetched("ms-playwright/chromium-1228", STARTS);

        assertThat(browser().whyNoneStarts()).isEmpty();
    }

    @Test
    void namesTheLibraryABrowserMissesWhenItDoesNotStart() throws IOException {
        Path broken = fetched("ms-playwright/chromium-1228", MISSES_A_LIBRARY);

        assertThat(browser().whyNoneStarts()).hasValue("The browser the workers open pages in, " + broken + ", does not start:"
                + " chrome: error while loading shared libraries: libnspr4.so: cannot open shared object file");
    }

    @Test
    void saysSoOfABrowserThatEndsWithoutAPage() throws IOException {
        fetched("ms-playwright/chromium-1228", "#!/bin/sh\n");

        assertThat(browser().whyNoneStarts()).hasValueSatisfying(reason -> assertThat(reason).endsWith("it ended with exit code 0 and showed no page."));
    }

    @Test
    void saysSoOfABrowserThatHangs() throws IOException {
        fetched("ms-playwright/chromium-1228", "#!/bin/sh\nexec sleep 60\n");

        assertThat(browserWithin(Duration.ofSeconds(1)).whyNoneStarts())
                .hasValueSatisfying(reason -> assertThat(reason).endsWith("does not start: chrome did not finish within 1 seconds."));
    }

    @Test
    void givesAWorkerNothingAndNamesEveryPlaceItLookedWhereThereIsNoBrowser() {
        assertThat(browser().environmentFor(TASK)).isEmpty();
        assertThat(browser().whyNoneStarts()).hasValue("The workers have no browser to open a page in: none of google-chrome, google-chrome-stable, chromium"
                + " is on the PATH, and none was fetched in " + directory.resolve("caches/puppeteer/chrome") + " nor in " + directory.resolve("caches/ms-playwright")
                + "; install Google Chrome or Chromium, or fetch one with npx playwright install chromium.");
    }

    private Path fetched(String release, String content) throws IOException {
        return StandInScripts.installed(directory.resolve("caches").resolve(release).resolve("chrome-linux64/chrome"), content);
    }

    private WorkersBrowser browser() {
        return browserWithin(Patience.FOR_REAL_WORK);
    }

    private WorkersBrowser browserWithin(Duration patience) {
        return new WorkersBrowser(new ExternalPrograms(), new EdiHome(directory), directory.resolve("bin").toString(), directory.resolve("caches"), patience);
    }
}
