package io.github.ythibos.edi;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import io.github.ythibos.edi.adapter.home.MachineProfile;
import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.registry.UnreadableRegistry;
import io.github.ythibos.edi.domain.Refusal;

final class StartCheck {

    private static final String ASKED_FOR = "check-start";

    private StartCheck() {
    }

    static boolean isAskedForBy(String... arguments) {
        return List.of(arguments).equals(List.of(ASKED_FOR));
    }

    static Optional<String> refusalOf(EdiHome home, String placeWithoutAnEntry) {
        try {
            MachineProfile machine = new MachineProfile(home);
            WorkersRoot workersRoot = new WorkersRoot(home, machine, placeWithoutAnEntry);
            CopiesOutsideTheHome.requireNoOpenTaskWithACopyElsewhere(home, workersRoot);
            workersRoot.requireThePlaceTheProfileNames();
            new ProjectRegistry(home, machine).requireEveryProjectValidatedByEdi();
            return Optional.empty();
        } catch (Refusal | UnreadableRegistry refused) {
            return Optional.of(refused.getMessage());
        }
    }

    static int run() {
        Optional<String> refusal = refusalOf(new EdiHome(homeOfThisMachine()), settingOf("EDI_WORKERS_DIRECTORY").orElse(""));
        refusal.ifPresent(System.err::println);
        return refusal.isPresent() ? 1 : 0;
    }

    private static Path homeOfThisMachine() {
        return settingOf("EDI_HOME").map(Path::of).orElseGet(() -> Path.of(System.getProperty("user.home"), ".edi")).toAbsolutePath();
    }

    private static Optional<String> settingOf(String variable) {
        return Optional.ofNullable(System.getenv(variable)).filter(value -> !value.isBlank());
    }
}
