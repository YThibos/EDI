package io.github.ythibos.edi.claude;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.testing.InstalledPrograms;
import io.github.ythibos.edi.testing.StandInGitHub;
import io.github.ythibos.edi.testing.StandInGitHub.Run;
import io.github.ythibos.edi.testing.TestProcesses;

@Tag("adapter")
class UpkeepSkillTest {

    private static final Path SCRIPT = Path.of(System.getProperty("edi.repository.root", "..")).toAbsolutePath().normalize()
            .resolve("claude/skills/edi-upkeep/versions.mjs");
    private static final String GRAALVM = "graalvm/graalvm-ce-builds";
    private static final String NODE = "nodejs/node";
    private static final String GITLEAKS = "gitleaks/gitleaks";
    private static final String MAVEN = "apache/maven";
    private static final String SPRING_BOOT = "spring-projects/spring-boot";
    private static final String SYSTEM_REQUIREMENTS = "documentation/spring-boot-docs/src/docs/antora/modules/ROOT/pages/system-requirements.adoc";
    private static final String MISE = """
            [tools]
            node = "26.13.1"
            "aqua:gitleaks/gitleaks" = "8.30.1"

            [tools."github:graalvm/graalvm-ce-builds"]
            version = "25.5.5.0.3"
            version_prefix = "graal-"

            [tools."github:graalvm/graalvm-ce-builds".platforms]
            linux-x64 = { asset_pattern = "graalvm-community-jdk-*_linux-x64_bin.tar.gz" }

            [env]
            JAVA_HOME = { value = "{{ tools['github:graalvm/graalvm-ce-builds'].path }}", tools = true }
            """;
    private static final String POM = """
            <project>
                <parent>
                    <groupId>org.springframework.boot</groupId>
                    <artifactId>spring-boot-starter-parent</artifactId>
                    <version>4.1.2</version>
                    <relativePath/>
                </parent>
                <artifactId>harbour</artifactId>
                <version>0.1.0</version>
            </project>
            """;
    private static final String MAVEN_WRAPPER = """
            wrapperVersion=3.3.4
            distributionType=only-script
            distributionUrl=https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/4.0.0-rc-7/apache-maven-4.0.0-rc-7-bin.zip
            """;
    private static final String PINNED_GRAALVM = graalVm("graal-25.5.5.0.3", "25i5-25.0.5.0.3", "2026-11-03");
    private static final String JDK_27_GRAALVM = graalVm("graal-27.1.0", "27i1-27.0.1", "2027-04-20");

    @RegisterExtension
    private final TestProcesses processes = new TestProcesses();

    @TempDir
    private Path directory;

    private Path repository;
    private final Map<String, List<String>> releases = new LinkedHashMap<>();
    private int highestJavaOfSpringBoot = 27;

    @BeforeEach
    void inventARepositoryWhosePinsAreAllCurrent() throws IOException {
        assumeTrue(InstalledPrograms.answers("node", "--version"), "node is not installed");
        repository = Files.createDirectories(directory.resolve("harbour"));
        Files.writeString(repository.resolve("mise.toml"), MISE);
        Files.writeString(repository.resolve("pom.xml"), POM);
        Files.writeString(Files.createDirectories(repository.resolve(".mvn/wrapper")).resolve("maven-wrapper.properties"), MAVEN_WRAPPER);
        releases.put(GRAALVM, List.of(PINNED_GRAALVM));
        releases.put(NODE, List.of(release("v26.13.1")));
        releases.put(GITLEAKS, List.of(release("v8.30.1")));
        releases.put(MAVEN, List.of(preRelease("maven-4.0.0-rc-7"), release("maven-3.10.2")));
    }

    @Test
    void everythingCurrentReportsNothingAndAsksSpringBootNothing() throws IOException, InterruptedException {
        StandInGitHub github = standIn();

        Run run = upkeep(github);

        assertThat(run.exitCode()).as(run.all()).isZero();
        assertThat(run.all()).isEmpty();
        assertThat(github.calls()).noneMatch(call -> call.contains(SPRING_BOOT));
    }

    @Test
    void preReleasesDraftsAndOlderLinesAreNoNewerStableRelease() throws IOException, InterruptedException {
        releases.put(NODE, List.of(release("v27.0.0-alpha.0.2.0"), preRelease("v27.0.0-alpha.0.1.0"), release("v24.30.0"), release("v26.13.1")));
        releases.put(GITLEAKS, List.of(draft("v8.31.0"), preRelease("v8.32.0"), release("v8.30.1")));
        releases.put(MAVEN, List.of(preRelease("maven-4.0.0-rc-8"), release("maven-4.0.0-rc-9"), release("maven-3.10.2")));

        Run run = upkeep(standIn());

        assertThat(run.exitCode()).as(run.all()).isZero();
        assertThat(run.all()).isEmpty();
    }

    @Test
    void aNewerGraalVmLineThatSpringBootSupportsMakesAJdkUpgradePossible() throws IOException, InterruptedException {
        releases.put(GRAALVM, List.of(JDK_27_GRAALVM, PINNED_GRAALVM));

        Run run = upkeep(standIn());

        assertThat(run.exitCode()).as(run.all()).isZero();
        assertThat(lines(run)).containsExactly("A JDK upgrade is possible: GraalVM Community graal-27.1.0 builds on JDK 27, which Spring Boot 4.1.2 supports,"
                + " up to and including Java 27; mise.toml pins GraalVM Community 25.5.5.0.3 on JDK 25.");
    }

    @Test
    void aNewerGraalVmLineThatSpringBootDoesNotSupportGivesNothing() throws IOException, InterruptedException {
        releases.put(GRAALVM, List.of(JDK_27_GRAALVM, PINNED_GRAALVM));
        highestJavaOfSpringBoot = 26;

        Run run = upkeep(standIn());

        assertThat(run.exitCode()).as(run.all()).isZero();
        assertThat(run.all()).isEmpty();
    }

    @Test
    void theNewestLineSpringBootSupportsIsNamedWhenGraalVmBuildsBeyondIt() throws IOException, InterruptedException {
        releases.put(GRAALVM, List.of(JDK_27_GRAALVM, graalVm("graal-26.2.1", "26i2-26.0.1", "2026-12-01"), graalVm("graal-26.1.0", "26i1-26.0.0", "2026-10-01"),
                PINNED_GRAALVM));
        highestJavaOfSpringBoot = 26;

        Run run = upkeep(standIn());

        assertThat(lines(run)).containsExactly("A JDK upgrade is possible: GraalVM Community graal-26.2.1 builds on JDK 26, which Spring Boot 4.1.2 supports,"
                + " up to and including Java 26; mise.toml pins GraalVM Community 25.5.5.0.3 on JDK 25.");
    }

    @Test
    void eachPinWithANewerStableReleaseIsNamedOnce() throws IOException, InterruptedException {
        releases.put(GRAALVM, List.of(graalVm("graal-25.6.5.1", "25i6-25.0.5.1", "2026-11-24"), PINNED_GRAALVM));
        releases.put(NODE, List.of(release("v26.14.0"), release("v26.13.2"), release("v26.13.1")));
        releases.put(GITLEAKS, List.of(release("v8.31.0"), release("v8.30.1")));
        releases.put(MAVEN, List.of(release("maven-4.0.0"), preRelease("maven-4.0.0-rc-7"), release("maven-3.10.2")));

        Run run = upkeep(standIn());

        assertThat(run.exitCode()).as(run.all()).isZero();
        assertThat(lines(run)).containsExactly(
                "node 26.13.1, pinned in mise.toml, has a newer stable release: 26.14.0.",
                "aqua:gitleaks/gitleaks 8.30.1, pinned in mise.toml, has a newer stable release: 8.31.0.",
                "github:graalvm/graalvm-ce-builds 25.5.5.0.3, pinned in mise.toml, has a newer stable release: 25.6.5.1.",
                "Maven 4.0.0-rc-7, pinned in .mvn/wrapper/maven-wrapper.properties, has a newer stable release: 4.0.0.");
    }

    @Test
    void aJdkUpgradeLeadsAndTheGraalVmPinIsComparedOnItsOwnLine() throws IOException, InterruptedException {
        releases.put(GRAALVM, List.of(JDK_27_GRAALVM, graalVm("graal-25.6.5.1", "25i6-25.0.5.1", "2026-11-24"), PINNED_GRAALVM));
        releases.put(NODE, List.of(release("v26.14.0"), release("v26.13.1")));

        Run run = upkeep(standIn());

        assertThat(lines(run)).hasSize(3).first().asString().startsWith("A JDK upgrade is possible: GraalVM Community graal-27.1.0");
        assertThat(lines(run)).contains("github:graalvm/graalvm-ce-builds 25.5.5.0.3, pinned in mise.toml, has a newer stable release: 25.6.5.1.",
                "node 26.13.1, pinned in mise.toml, has a newer stable release: 26.14.0.");
    }

    @Test
    void aFailedLookupIsNeverReadAsEverythingCurrent() throws IOException, InterruptedException {
        releases.remove(MAVEN);

        Run run = upkeep(standIn());

        assertThat(run.exitCode()).isEqualTo(1);
        assertThat(run.output()).isEmpty();
        assertThat(run.errors()).contains("no releases of apache/maven");
    }

    @Test
    void aPinWithNoStableReleaseToCompareWithIsRefused() throws IOException, InterruptedException {
        releases.put(GITLEAKS, List.of(preRelease("v8.30.1"), release("v9.0.0-beta.1")));

        Run run = upkeep(standIn());

        assertThat(run.exitCode()).isEqualTo(1);
        assertThat(run.errors()).contains("aqua:gitleaks/gitleaks has no stable release among the latest published releases of gitleaks/gitleaks.");
    }

    @Test
    void aMiseToolWhoseReleasesCannotBeFoundIsRefused() throws IOException, InterruptedException {
        Files.writeString(repository.resolve("mise.toml"), MISE.replace("[tools]\n", "[tools]\nlantern = \"1.2.3\"\n"));

        Run run = upkeep(standIn());

        assertThat(run.exitCode()).isEqualTo(1);
        assertThat(run.errors()).contains("mise.toml pins lantern, whose releases the upkeep cannot find");
    }

    @Test
    void aPinTheUpkeepCannotReadIsRefusedRatherThanPassedAsCurrent() throws IOException, InterruptedException {
        Files.writeString(repository.resolve("mise.toml"), MISE.replace("node = \"26.13.1\"", "node = \"26.13.1\" # the console build"));

        Run run = upkeep(standIn());

        assertThat(run.exitCode()).isEqualTo(1);
        assertThat(run.errors()).contains("mise.toml pins a tool in a form the upkeep cannot read: node = \"26.13.1\" # the console build");
    }

    @Test
    void aToolsHeaderWithACommentStillHasItsPinsChecked() throws IOException, InterruptedException {
        Files.writeString(repository.resolve("mise.toml"), MISE.replace("[tools]\n", "[tools] # the toolchain\n"));
        releases.put(NODE, List.of(release("v26.14.0"), release("v26.13.1")));

        Run run = upkeep(standIn());

        assertThat(run.exitCode()).as(run.all()).isZero();
        assertThat(lines(run)).containsExactly("node 26.13.1, pinned in mise.toml, has a newer stable release: 26.14.0.");
    }

    @Test
    void anUnknownArgumentIsRefused() throws IOException, InterruptedException {
        Run run = standIn().run(processes, directory, Map.of(), StandInGitHub.node(SCRIPT, "--all"));

        assertThat(run.exitCode()).isEqualTo(1);
        assertThat(run.errors()).contains("Usage: versions.mjs [--repository DIRECTORY]");
    }

    private Run upkeep(StandInGitHub github) throws IOException, InterruptedException {
        return github.run(processes, directory, Map.of(), StandInGitHub.node(SCRIPT, "--repository", repository.toString()));
    }

    private StandInGitHub standIn() throws IOException {
        String published = releases.entrySet().stream()
                .map(repositoryReleases -> "\"%s\": [%s]".formatted(repositoryReleases.getKey(), String.join(", ", repositoryReleases.getValue())))
                .collect(Collectors.joining(", "));
        String requirements = ("Spring Boot {version-spring-boot} requires at least https://www.java.com[Java 17]"
                + " and is compatible with versions up to and including Java %d.\\n").formatted(highestJavaOfSpringBoot);
        return StandInGitHub.serving(directory, """
                {"releases": {%s},
                 "contents": {"%s": {"v4.1.2": {"%s": "= System Requirements\\n\\n%s"}}}}"""
                .formatted(published, SPRING_BOOT, SYSTEM_REQUIREMENTS, requirements));
    }

    private static List<String> lines(Run run) {
        return run.output().lines().toList();
    }

    private static String release(String tag) {
        return published(tag, false, false, "2026-11-01", List.of());
    }

    private static String preRelease(String tag) {
        return published(tag, true, false, "2026-11-01", List.of());
    }

    private static String draft(String tag) {
        return published(tag, false, true, "2026-11-01", List.of());
    }

    private static String graalVm(String tag, String archiveVersion, String day) {
        return published(tag, false, false, day, List.of("graalvm-community-jdk-%s_linux-x64_bin.tar.gz".formatted(archiveVersion),
                "graalvm-community-jdk-%s_linux-x64_bin.tar.gz.sha256".formatted(archiveVersion)));
    }

    private static String published(String tag, boolean preRelease, boolean draft, String day, List<String> assets) {
        String assetList = assets.stream().map(asset -> "{\"name\": \"%s\"}".formatted(asset)).collect(Collectors.joining(", "));
        return "{\"tag_name\": \"%s\", \"prerelease\": %s, \"draft\": %s, \"published_at\": \"%sT12:00:00Z\", \"assets\": [%s]}"
                .formatted(tag, preRelease, draft, day, assetList);
    }
}
