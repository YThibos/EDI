package io.github.ythibos.edi.domain.validation;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

public record ProxySettings(Map<String, String> variables) {

    private static final List<String> PROXY_VARIABLES = List.of("HTTP_PROXY", "HTTPS_PROXY", "NO_PROXY");

    public ProxySettings {
        variables = Map.copyOf(namedProxyVariables(variables));
    }

    public static ProxySettings none() {
        return new ProxySettings(Map.of());
    }

    public List<ProxyDifference> differencesFrom(ProxySettings machine) {
        return PROXY_VARIABLES.stream().flatMap(variable -> differenceOf(variable, machine).stream()).toList();
    }

    private Optional<ProxyDifference> differenceOf(String variable, ProxySettings machine) {
        Optional<WrittenVariable> service = writtenAs(variable);
        Optional<WrittenVariable> own = machine.writtenAs(variable);
        if (service.map(WrittenVariable::value).equals(own.map(WrittenVariable::value))) {
            return Optional.empty();
        }
        String name = service.or(() -> own).orElseThrow().name();
        return Optional.of(new ProxyDifference(name, service.map(WrittenVariable::value).orElse(null), own.map(WrittenVariable::value).orElse(null)));
    }

    private Optional<WrittenVariable> writtenAs(String variable) {
        return Stream.of(variable, variable.toLowerCase(Locale.ROOT))
                .filter(variables::containsKey)
                .map(name -> new WrittenVariable(name, variables.get(name)))
                .findFirst();
    }

    private static Map<String, String> namedProxyVariables(Map<String, String> all) {
        Map<String, String> proxies = new HashMap<>();
        all.forEach((name, value) -> {
            if (isAProxyVariable(name) && value != null && !value.isBlank()) {
                proxies.put(name, value.strip());
            }
        });
        return proxies;
    }

    private static boolean isAProxyVariable(String name) {
        String upper = name.toUpperCase(Locale.ROOT);
        return PROXY_VARIABLES.contains(upper) && (name.equals(upper) || name.equals(name.toLowerCase(Locale.ROOT)));
    }

    private record WrittenVariable(String name, String value) {
    }
}
