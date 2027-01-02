package io.github.ythibos.edi.adapter.gitleaks;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

record TextScan(List<GitleaksFinding> secrets, Set<String> namesReadToTheEnd) {

    static TextScan of(GitleaksFinding[] findings) {
        return new TextScan(
                Stream.of(findings).filter(finding -> !finding.isTheEndOfAText()).toList(),
                Stream.of(findings).filter(GitleaksFinding::isTheEndOfAText).map(GitleaksFinding::fileName).collect(Collectors.toSet()));
    }

    boolean skipped(String name) {
        return !namesReadToTheEnd.contains(name);
    }
}
