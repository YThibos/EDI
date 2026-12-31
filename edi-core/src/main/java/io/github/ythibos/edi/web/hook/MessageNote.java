package io.github.ythibos.edi.web.hook;

import java.util.Optional;
import java.util.UUID;

public interface MessageNote {

    int place();

    Optional<String> lineFor(UUID session, String message);

    default boolean actsWithoutBeingTold() {
        return false;
    }
}
