package io.github.ythibos.edi;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.context.annotation.DependsOn;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.TaskDirectories;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.store.OpenTasks;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;

@Component(CopiesOutsideTheHome.BEAN)
@DependsOn(CoreInstanceLock.BEAN)
public class CopiesOutsideTheHome {

    public static final String BEAN = "copiesOutsideTheHome";

    public CopiesOutsideTheHome(EdiHome home, WorkersRoot workersRoot) {
        requireNoOpenTaskWithACopyElsewhere(home, workersRoot);
        workersRoot.requireItsPlace();
        new TaskDirectories(home, workersRoot).moveToTheWorkersRoot();
    }

    static void requireNoOpenTaskWithACopyElsewhere(EdiHome home, WorkersRoot workersRoot) {
        List<Path> elsewhere = Stream.concat(Stream.of(home.keptWorktrees()), new TaskDirectories(home, workersRoot).formerCopies().stream()).toList();
        List<Path> kept = OpenTasks.in(home.store()).stream().flatMap(task -> elsewhere.stream().flatMap(copies -> copiesOf(task, copies))).toList();
        if (!kept.isEmpty()) {
            throw new Refusal(Rule.ISOLATED_COPY, "This build keeps isolated copies in " + workersRoot.copies()
                    + ", and these open tasks still have a copy in another place: "
                    + kept.stream().map(copy -> copy.getFileName() + " in " + copy).collect(Collectors.joining("; "))
                    + ". Finish each task and clean it up, or drop it, with the build that made its copy, then update again.");
        }
    }

    private static Stream<Path> copiesOf(TaskId task, Path copies) {
        return directoriesIn(copies).stream().map(project -> project.resolve(task.value())).filter(copy -> Files.exists(copy, LinkOption.NOFOLLOW_LINKS));
    }

    private static List<Path> directoriesIn(Path copies) {
        if (!Files.isDirectory(copies)) {
            return List.of();
        }
        try (Stream<Path> projects = Files.list(copies)) {
            return projects.filter(Files::isDirectory).sorted().toList();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }
}
