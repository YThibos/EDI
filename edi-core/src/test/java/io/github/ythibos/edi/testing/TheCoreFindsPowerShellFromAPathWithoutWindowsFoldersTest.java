package io.github.ythibos.edi.testing;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.annotation.DirtiesContext.ClassMode;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.github.ythibos.edi.adapter.windows.OutlookCalendar;
import io.github.ythibos.edi.adapter.windows.WindowsToasts;
import io.github.ythibos.edi.domain.presence.CalendarEntry;
import io.github.ythibos.edi.domain.presence.CaptainNotice;

@Tag("adapter")
@KeepingTheCoresOwnOutlookCalendar
@SpringBootTest(webEnvironment = WebEnvironment.NONE)
@DirtiesContext(classMode = ClassMode.AFTER_CLASS)
class TheCoreFindsPowerShellFromAPathWithoutWindowsFoldersTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 31);
    private static final String CALENDAR = """
            [{"Subject":"Sprint review","Start":"2026-12-31T10:00:00Z","End":"2026-12-31T11:00:00Z","AllDay":false,"ResponseStatus":3,"BusyStatus":2}]""";
    private static final String WINDOWS_PROFILE = "notify:\n  windowsToast: true\npresence:\n  calendar: outlook\n";

    @TempDir
    private static Path home;

    private static Path windowsDrive;
    private static Path toolsOnThePath;

    @Autowired
    private OutlookCalendar calendar;

    @Autowired
    private WindowsToasts toasts;

    @DynamicPropertySource
    static void startTheCoreFromAShellWhoseOnlyToolsFolderHoldsNoWindowsFolder(DynamicPropertyRegistry properties) throws IOException {
        windowsDrive = Files.createDirectories(home.resolve("drive"));
        toolsOnThePath = Files.createDirectories(home.resolve("tools"));
        Files.createDirectories(home.resolve("config"));
        Files.writeString(home.resolve("config/projects.yaml"), Intakes.REGISTRY);
        properties.add("edi.home", () -> home.toString());
        properties.add("edi.workers.directory", () -> home.resolve("workers").toString());
        properties.add("edi.workers.socket", () -> "edi-test-" + UUID.randomUUID());
        properties.add("edi.supervision.round", () -> "PT1H");
        properties.add("edi.console.windows-directory", () -> windowsDrive.toString());
        properties.add("PATH", () -> String.join(File.pathSeparator, "/usr/bin", "/bin", toolsOnThePath.toString()));
    }

    @BeforeEach
    void startWithNoProgramAnywhere() throws IOException {
        Files.deleteIfExists(toolsOnThePath.resolve("powershell.exe"));
        Files.deleteIfExists(windowsDrive.resolve("Windows/System32/WindowsPowerShell/v1.0/powershell.exe"));
        Files.writeString(home.resolve("config/machine.yaml"), WINDOWS_PROFILE);
    }

    @Test
    void readsTheCalendarAndShowsANotificationFromTheProgramTheMachineProfileNames() throws IOException {
        WindowsStandIn named = WindowsStandIn.in(home.resolve("named")).showingTheCalendar(CALENDAR);
        Files.writeString(home.resolve("config/machine.yaml"), WINDOWS_PROFILE + "windows:\n  powershell: " + named.executable() + "\n");

        List<CalendarEntry> entries = calendar.entriesOn(DAY);
        boolean shown = toasts.show(new CaptainNotice("Ready for your review", "Fit the lamp"));

        assertThat(entries).extracting(CalendarEntry::subject).containsExactly("Sprint review");
        assertThat(entries).extracting(CalendarEntry::start).containsExactly(Instant.parse("2026-12-31T10:00:00Z"));
        assertThat(shown).isTrue();
        assertThat(named.toasts()).containsExactly("Ready for your review | Fit the lamp");
    }

    @Test
    void readsTheCalendarFromTheProgramThePathHoldsWhenTheProfileNamesNone() throws IOException {
        WindowsStandIn onThePath = WindowsStandIn.in(toolsOnThePath).showingTheCalendar(CALENDAR);

        List<CalendarEntry> entries = calendar.entriesOn(DAY);

        assertThat(entries).extracting(CalendarEntry::subject).containsExactly("Sprint review");
        assertThat(onThePath.calendarReads()).isEqualTo(1);
    }

    @Test
    void readsTheCalendarFromTheStandardPlaceUnderTheWindowsDriveWhenNeitherTheProfileNorThePathNamesTheProgram() throws IOException {
        WindowsStandIn standIn = WindowsStandIn.in(home.resolve("standard")).showingTheCalendar(CALENDAR);
        Path standardPlace = windowsDrive.resolve("Windows/System32/WindowsPowerShell/v1.0/powershell.exe");
        StandInScripts.copied(Path.of(standIn.executable()), standardPlace);

        List<CalendarEntry> entries = calendar.entriesOn(DAY);

        assertThat(entries).extracting(CalendarEntry::subject).containsExactly("Sprint review");
        assertThat(standIn.calendarReads()).isEqualTo(1);
    }
}
