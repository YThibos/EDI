package io.github.ythibos.edi.domain.publish;

import java.util.List;
import java.util.stream.Stream;

public record BuildMachine(List<MachineName> names) {

    public BuildMachine {
        names = names.stream().filter(MachineName::isKnown).toList();
    }

    Stream<MachineName> namesIn(String text) {
        return names.stream().filter(name -> text.contains(name.value()));
    }

    public record MachineName(String what, String value) {

        boolean isKnown() {
            return value != null && !value.isBlank();
        }
    }
}
