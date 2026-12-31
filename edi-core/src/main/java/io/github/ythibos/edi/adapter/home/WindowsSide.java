package io.github.ythibos.edi.adapter.home;

import java.nio.file.Path;
import java.util.Optional;

public record WindowsSide(boolean toasts, boolean outlookCalendar, Optional<Path> powershell) {

    static final WindowsSide NONE = new WindowsSide(false, false, Optional.empty());

    public boolean isUsed() {
        return toasts || outlookCalendar;
    }
}
