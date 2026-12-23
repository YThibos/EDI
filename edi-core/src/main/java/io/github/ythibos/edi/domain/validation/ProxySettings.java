package io.github.ythibos.edi.domain.validation;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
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
        return PROXY_VARIABLES.stream().flatMap(variable -> differencesOf(variable, machine)).toList();
    }

    private Stream<ProxyDifference> differencesOf(String variable, ProxySettings machine) {
        List<String> inTheService = spellingsHeldOf(variable);
        List<String> compared = inTheService.isEmpty() ? machine.spellingsHeldOf(variable) : inTheService;
        return compared.stream()
                .filter(spelling -> !Objects.equals(valueOf(spelling), machine.valueOf(spelling)))
                .map(spelling -> new ProxyDifference(spelling, valueOf(spelling), machine.valueOf(spelling)));
    }

    private List<String> spellingsHeldOf(String variable) {
        return Stream.of(variable, variable.toLowerCase(Locale.ROOT)).filter(variables::containsKey).toList();
    }

    private String valueOf(String spelling) {
        return variables.getOrDefault(spelling, variables.get(otherSpellingOf(spelling)));
    }

    private static String otherSpellingOf(String spelling) {
        String upper = spelling.toUpperCase(Locale.ROOT);
        return spelling.equals(upper) ? spelling.toLowerCase(Locale.ROOT) : upper;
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
}
