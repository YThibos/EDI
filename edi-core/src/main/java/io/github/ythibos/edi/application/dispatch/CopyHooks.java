package io.github.ythibos.edi.application.dispatch;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.context.annotation.ImportRuntimeHints;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.git.Git;
import io.github.ythibos.edi.adapter.git.WorkersCopy;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.publish.AgentAttribution;
import io.github.ythibos.edi.domain.publish.SubjectLength;
import io.github.ythibos.edi.domain.task.BaseBranch;

@Component
@ImportRuntimeHints(CopyHooks.HookTemplates.class)
public class CopyHooks {

    private static final String COMMIT_MSG = "commit-msg";
    private static final String PRE_PUSH = "pre-push";
    private static final String TEMPLATES = "git-hooks/";

    private final WorkersRoot workersRoot;
    private final Git git;

    public CopyHooks(WorkersRoot workersRoot, Git git) {
        this.workersRoot = workersRoot;
        this.git = git;
    }

    public void installFor(WorkersCopy copy, BaseBranch base) {
        Path hooks = workersRoot.hooksOf(copy.task());
        write(hooks.resolve(COMMIT_MSG), commitMsgHookFor(copy.branch().workKey()));
        write(hooks.resolve(PRE_PUSH), template(PRE_PUSH).replace("@BASE_REF@", "origin/" + base));
        git.setIn(copy.configuration(), "core.hooksPath", hooks.toString());
    }

    public static String commitMsgHookFor(WorkKey workKey) {
        return template(COMMIT_MSG)
                .replace("@WORK_KEY@", workKey.toString())
                .replace("@SUBJECT_BOUND@", Integer.toString(SubjectLength.BOUND))
                .replace("@SUBJECT_ADVICE@", SubjectLength.ADVICE)
                .replace("@ATTRIBUTION_CHECKS@", attributionChecks());
    }

    private static String template(String hook) {
        try (InputStream content = CopyHooks.class.getClassLoader().getResourceAsStream(TEMPLATES + hook)) {
            if (content == null) {
                throw new IllegalStateException(TEMPLATES + hook + " is missing from the core's resources.");
            }
            return new String(content.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private static String attributionChecks() {
        return Arrays.stream(AgentAttribution.values()).map(CopyHooks::attributionCheck).collect(Collectors.joining("\n"));
    }

    private static String attributionCheck(AgentAttribution attribution) {
        return String.join(" ", "refuse_attribution", shellQuoted(attribution.rule().id()), shellQuoted(attribution.linePattern()),
                shellQuoted(attribution.rule().protects()));
    }

    private static String shellQuoted(String word) {
        return "'" + word.replace("'", "'\\''") + "'";
    }

    private static void write(Path hook, String script) {
        try {
            Files.createDirectories(hook.getParent());
            Files.writeString(hook, script, StandardCharsets.UTF_8);
            Files.setPosixFilePermissions(hook, PosixFilePermissions.fromString("rwxr-x---"));
        } catch (IOException unwritable) {
            throw new UncheckedIOException(unwritable);
        }
    }

    static final class HookTemplates implements RuntimeHintsRegistrar {

        @Override
        public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
            List.of(COMMIT_MSG, PRE_PUSH).forEach(hook -> hints.resources().registerPattern(TEMPLATES + hook));
        }
    }
}
