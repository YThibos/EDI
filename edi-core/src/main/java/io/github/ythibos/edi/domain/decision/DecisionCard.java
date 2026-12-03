package io.github.ythibos.edi.domain.decision;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.authority.CaptainWordAct;

public record DecisionCard(String title, String context, List<DecisionOption> options, Recommendation recommendation, boolean urgent) {

    public DecisionCard {
        title = title.strip();
        context = context.strip();
        options = List.copyOf(options);
        if (title.isEmpty()) {
            throw new IllegalArgumentException("A decision card has a title.");
        }
        if (options.isEmpty()) {
            throw new IllegalArgumentException("A decision card offers at least one option.");
        }
        if (options.stream().map(DecisionOption::key).distinct().count() < options.size()) {
            throw new IllegalArgumentException("A decision card gives each option its own letter.");
        }
        if (!offers(options, recommendation.key())) {
            throw new IllegalArgumentException("The card recommends option " + recommendation.key() + ", which it does not offer.");
        }
    }

    public DecisionCard(String title, String context, List<DecisionOption> options, Recommendation recommendation) {
        this(title, context, options, recommendation, false);
    }

    public boolean offers(OptionKey key) {
        return offers(options, key);
    }

    public DecisionOption recommendedOption() {
        return optionOf(recommendation.key());
    }

    public DecisionOption optionOf(OptionKey key) {
        return options.stream().filter(option -> option.key().equals(key)).findFirst().orElseThrow();
    }

    public boolean asksTheSameAs(DecisionCard other) {
        return title.equals(other.title);
    }

    public List<String> howItsChoicesDifferFrom(DecisionCard other) {
        if (options.size() != other.options.size()) {
            return List.of("it offers " + options.size() + " options, not " + other.options.size());
        }
        return IntStream.range(0, options.size()).boxed()
                .flatMap(position -> differencesBetween(position, options.get(position), other.options.get(position)))
                .toList();
    }

    public boolean authorises(OptionKey chosen, CaptainWordAct act) {
        return options.stream().anyMatch(option -> option.key().equals(chosen) && option.authorises(act));
    }

    public String wording() {
        return String.join("\n", Stream.concat(Stream.of(title, context, recommendation.why()), options.stream().map(DecisionOption::text)).toList());
    }

    private static boolean offers(List<DecisionOption> options, OptionKey key) {
        return options.stream().anyMatch(option -> option.key().equals(key));
    }

    private static Stream<String> differencesBetween(int position, DecisionOption offered, DecisionOption expected) {
        Stream<String> key = offered.key().equals(expected.key()) ? Stream.empty()
                : Stream.of("its option " + (position + 1) + " is " + offered.key() + ", not " + expected.key());
        Stream<String> authorisation = offered.authorises() == expected.authorises() ? Stream.empty()
                : Stream.of("its option " + offered.key() + " authorises " + authorisationOf(offered) + ", not " + authorisationOf(expected));
        return Stream.concat(key, authorisation);
    }

    private static String authorisationOf(DecisionOption option) {
        return option.authorises() == null ? "nothing" : option.authorises().word();
    }
}
