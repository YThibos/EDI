package io.github.ythibos.edi.domain.validation;

import java.util.List;
import java.util.stream.Collectors;

import io.github.ythibos.edi.domain.validation.ValidationServiceReading.Installed;
import io.github.ythibos.edi.domain.validation.ValidationServiceReading.NotInstalled;
import io.github.ythibos.edi.domain.validation.ValidationServiceReading.Unreadable;

public sealed interface ServiceProxyCheck {

    static ServiceProxyCheck of(ValidationServiceReading reading, ProxySettings machine) {
        return switch (reading) {
            case NotInstalled _ -> new Agreeing();
            case Unreadable unreadable -> new Unmade(unreadable.reason());
            case Installed installed -> comparison(installed, machine);
        };
    }

    private static ServiceProxyCheck comparison(Installed installed, ProxySettings machine) {
        List<ProxyDifference> differences = installed.proxies().differencesFrom(machine);
        return differences.isEmpty() ? new Agreeing() : new Differing(installed.service(), differences);
    }

    record Agreeing() implements ServiceProxyCheck {
    }

    record Differing(String service, List<ProxyDifference> differences) implements ServiceProxyCheck {

        public Differing {
            differences = List.copyOf(differences);
        }

        public String sentence() {
            return "The validation service " + service + " runs with proxy settings other than this machine's: "
                    + differences.stream().map(ProxyDifference::sentence).collect(Collectors.joining("; "))
                    + ". Correct or remove the proxy Environment lines of the service definition, then run systemctl --user daemon-reload"
                    + " and systemctl --user restart " + service + "; the repair is the captain's.";
        }
    }

    record Unmade(String reason) implements ServiceProxyCheck {

        public String sentence() {
            return "The proxy settings of the validation service could not be compared with this machine's: " + reason;
        }
    }
}
