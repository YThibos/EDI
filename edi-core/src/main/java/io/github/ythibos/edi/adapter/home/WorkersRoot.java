package io.github.ythibos.edi.adapter.home;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.Refusal;
import io.github.ythibos.edi.domain.project.ProjectName;
import io.github.ythibos.edi.domain.rule.Rule;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.validation.ValidationId;

@Component
public class WorkersRoot {

    static final String COPIES = "copies";
    private static final String BESIDE_THE_HOME = "-work";

    private final EdiHome home;
    private final MachineProfile machine;
    private final Optional<Path> placeWithoutAnEntry;
    private final AtomicReference<Path> found = new AtomicReference<>();

    @Autowired
    public WorkersRoot(EdiHome home, MachineProfile machine, @Value("${edi.workers.directory:}") String placeWithoutAnEntry) {
        this.home = home;
        this.machine = machine;
        this.placeWithoutAnEntry = Optional.of(placeWithoutAnEntry).filter(place -> !place.isBlank()).map(Path::of);
    }

    public WorkersRoot(EdiHome home, MachineProfile machine) {
        this(home, machine, "");
    }

    public Path directory() {
        Path known = found.get();
        if (known != null) {
            return known;
        }
        found.compareAndSet(null, machine.workersDirectory().or(() -> placeWithoutAnEntry).orElseGet(this::besideTheHome));
        return found.get();
    }

    public void requireItsPlace() {
        if (machine.workersDirectory().isEmpty()) {
            PrivateHome.createdForItsOwnerAlone(directory());
        }
        requireToWriteIn(directory());
    }

    public void requireThePlaceTheProfileNames() {
        machine.workersDirectory().ifPresent(WorkersRoot::requireToWriteIn);
    }

    public Path copies() {
        return directory().resolve(COPIES);
    }

    public Path copyOf(ProjectName project, TaskId task) {
        return copies().resolve(project.value()).resolve(task.value());
    }

    public Path taskDirectories() {
        return directory().resolve("tasks");
    }

    public Path taskDirectory(TaskId task) {
        return taskDirectories().resolve(task.value());
    }

    public Path validationDirectory(TaskId task, ValidationId validation) {
        return taskDirectory(task).resolve("validations").resolve(String.valueOf(validation.value()));
    }

    public Path objectsOf(ProjectName project) {
        return directory().resolve("objects").resolve(project.value() + ".git");
    }

    public Path hooksOf(TaskId task) {
        return directory().resolve("hooks").resolve(task.value());
    }

    private static void requireToWriteIn(Path place) {
        if (!Files.isDirectory(place) || !Files.isWritable(place)) {
            throw new Refusal(Rule.ISOLATED_COPY, "The isolated copies and task directories belong in " + place + ", and "
                    + (Files.isDirectory(place) ? "I cannot write in it" : "no such directory exists") + "; run ops/install.sh in a terminal and confirm its root steps,"
                    + " or name another directory under workers.directory in the machine profile.");
        }
    }

    private Path besideTheHome() {
        Path root = home.root().toAbsolutePath().normalize();
        return root.resolveSibling(root.getFileName() + BESIDE_THE_HOME);
    }
}
