package io.github.ythibos.edi.domain.delivery;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record AccountedCriteria(NumberedCriteria criteria, CriteriaAccount account) {

    public static final AccountedCriteria NONE = new AccountedCriteria(NumberedCriteria.NONE, CriteriaAccount.UNWRITTEN);

    public AccountedCriteria {
        Objects.requireNonNull(criteria, "An account is held against the numbered criteria of an item.");
        Objects.requireNonNull(account, "The numbered criteria of an item are held against an account, if only an unwritten one.");
    }

    public boolean isAskedFor() {
        return !criteria.isEmpty();
    }

    public List<String> gapsIn(String note) {
        return Stream.concat(missingLinesIn(note).stream(), missingReasonsIn(note).stream()).toList();
    }

    public List<CriteriaAccount.Line> notMet() {
        return criteria.numbers().stream().flatMap(number -> account.linesOn(number).stream()).filter(CriteriaAccount.Line::saysNotMet).toList();
    }

    private Optional<String> missingLinesIn(String note) {
        List<Integer> missing = criteria.numbers().stream().filter(number -> account.linesOn(number).isEmpty()).toList();
        return missing.isEmpty() ? Optional.empty() : Optional.of(sectionOf(note) + " has no line for " + named(missing) + " of the item, so give each a line `"
                + CriteriaAccount.SHOWN_FORM + "`, or `" + CriteriaAccount.NOT_MET_FORM + "`");
    }

    private Optional<String> missingReasonsIn(String note) {
        List<Integer> unexplained = notMet().stream().filter(line -> line.reasonNotMet().isEmpty()).map(CriteriaAccount.Line::criterion).distinct().toList();
        return unexplained.isEmpty() ? Optional.empty() : Optional.of(sectionOf(note) + " reports " + named(unexplained)
                + " as not met without a reason, so write `" + CriteriaAccount.NOT_MET_FORM + "`");
    }

    private static String sectionOf(String note) {
        return "the `## " + CriteriaAccount.HEADING + "` section of the delivery note " + note;
    }

    private static String named(List<Integer> numbers) {
        if (numbers.size() == 1) {
            return "criterion " + numbers.getFirst();
        }
        return "criteria " + numbers.subList(0, numbers.size() - 1).stream().map(String::valueOf).collect(Collectors.joining(", ")) + " and " + numbers.getLast();
    }
}
