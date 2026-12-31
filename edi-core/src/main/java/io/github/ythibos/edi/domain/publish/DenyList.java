package io.github.ythibos.edi.domain.publish;

import java.util.List;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public record DenyList(List<DeniedTerm> terms) {

    private static final String COMMENT = "#";
    private static final String MACHINE_WIDE = "deny-list";

    public DenyList {
        terms = List.copyOf(terms);
    }

    public static DenyList empty() {
        return new DenyList(List.of());
    }

    public static DenyList machineWide(String entries) {
        return parse(MACHINE_WIDE, entries);
    }

    public static DenyList named(DenyListName name, String entries) {
        return parse(MACHINE_WIDE + " " + name, entries);
    }

    public DenyList sparing(OwnNames ownNames) {
        return new DenyList(terms.stream().filter(term -> !ownNames.include(term)).toList());
    }

    public DenyList and(DenyList other) {
        return new DenyList(Stream.concat(terms.stream(), other.terms.stream()).toList());
    }

    public boolean holdsNoTerm() {
        return terms.isEmpty();
    }

    public List<PublishFinding> findIn(OutgoingChanges changes) {
        return changes.commits().stream().flatMap(this::findIn).toList();
    }

    boolean appearsIn(String text) {
        return termsIn(text).findAny().isPresent();
    }

    private static DenyList parse(String list, String entries) {
        List<String> lines = entries.lines().map(String::strip).toList();
        return new DenyList(IntStream.range(0, lines.size())
                .filter(index -> declaresATerm(lines.get(index)))
                .mapToObj(index -> new DeniedTerm(list, index + 1, lines.get(index)))
                .toList());
    }

    private static boolean declaresATerm(String line) {
        return !line.isEmpty() && !line.startsWith(COMMENT);
    }

    private Stream<PublishFinding> findIn(OutgoingCommit commit) {
        return Stream.of(
                        inCommitPart("author", commit.author(), commit),
                        inCommitPart("committer", commit.committer(), commit),
                        inCommitPart("message", commit.message(), commit),
                        commit.paths().stream().flatMap(path -> onPath(path, commit)),
                        commit.addedLines().stream().flatMap(line -> onAddedLine(line, commit)))
                .flatMap(Function.identity());
    }

    private Stream<PublishFinding> inCommitPart(String part, String text, OutgoingCommit commit) {
        return termsIn(text).map(term ->
                PublishFinding.onCommit(PublishRule.DENIED_TERM, part, commit.id(), term.reason()));
    }

    private Stream<PublishFinding> onPath(String path, OutgoingCommit commit) {
        return termsIn(path).map(term ->
                PublishFinding.onPath(PublishRule.DENIED_TERM, path, commit.id(), term.reason()));
    }

    private Stream<PublishFinding> onAddedLine(AddedLine line, OutgoingCommit commit) {
        return termsIn(line.text()).map(term ->
                PublishFinding.onLine(PublishRule.DENIED_TERM, line.path(), line.number(), commit.id(), term.reason()));
    }

    Stream<DeniedTerm> termsIn(String text) {
        return terms.stream().filter(term -> term.appearsIn(text));
    }
}
