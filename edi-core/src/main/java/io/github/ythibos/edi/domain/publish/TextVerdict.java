package io.github.ythibos.edi.domain.publish;

import java.util.List;
import java.util.stream.Stream;

public record TextVerdict(List<TextFinding> findings) {

    private static final String WHAT_THE_TASK_HOLDS = "the title or an acceptance criterion, which the task holds and not the delivery note";

    public TextVerdict {
        findings = List.copyOf(findings);
    }

    public static TextVerdict of(RequestText text, DenyList denyList, List<TextFinding> secrets) {
        return new TextVerdict(Stream.concat(secrets.stream(), text.lines().stream().flatMap(line -> findingsOn(line, denyList))).toList());
    }

    public TextVerdict andEdiVocabularyIn(RequestText text) {
        return new TextVerdict(Stream.concat(findings.stream(), text.lines().stream().flatMap(EdiVocabulary::findingsOn)).toList());
    }

    public boolean allowsPosting() {
        return findings.isEmpty();
    }

    public String refusal() {
        return "The publish check refuses the request's text: " + placesInOneLine() + "; rewrite it without what those places name,"
                + " since a request's text is published as a commit is. A worker raises a refused place in " + WHAT_THE_TASK_HOLDS
                + ", with edi status needs-decision.";
    }

    public String asAGapOf(String request) {
        return "the publish check refuses the text of " + request + " (" + placesInOneLine() + "), so rewrite your delivery note"
                + " without what those places name and validate again with edi validate, or raise a refused place in " + WHAT_THE_TASK_HOLDS
                + ", with edi status needs-decision";
    }

    public String afterAChangeTo(String request) {
        return "The text of " + request + " changed, and the publish check refuses it: " + placesInOneLine() + ". Rewrite your delivery note without"
                + " what those places name, acknowledge this message and validate again with edi validate; once that passes, report done again with edi"
                + " status done. Raise a refused place in " + WHAT_THE_TASK_HOLDS + ", with edi status needs-decision instead.";
    }

    public List<String> places() {
        return findings.stream().map(TextFinding::toString).toList();
    }

    private String placesInOneLine() {
        return String.join("; ", places());
    }

    private static Stream<TextFinding> findingsOn(RequestText.TextLine line, DenyList denyList) {
        return Stream.of(
                        denyList.termsIn(line.text()).map(term -> new TextFinding(PublishRule.DENIED_TERM, line.place(), term.reason())),
                        HomePaths.appearIn(line.text())
                                ? Stream.of(new TextFinding(PublishRule.PERSONAL_PATH, line.place(), "a home path"))
                                : Stream.<TextFinding>empty(),
                        NetworkAddresses.foundIn(line.text()).stream().map(what -> new TextFinding(PublishRule.NETWORK_ADDRESS, line.place(), what)),
                        AgentAttribution.findingsOn(line))
                .flatMap(findings -> findings);
    }
}
