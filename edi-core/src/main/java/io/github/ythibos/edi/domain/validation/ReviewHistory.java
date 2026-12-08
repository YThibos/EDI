package io.github.ythibos.edi.domain.validation;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public record ReviewHistory(List<Validation> ofRecord) {

    public ReviewHistory {
        ofRecord = List.copyOf(ofRecord);
    }

    public static ReviewHistory before(ValidationId current, List<Validation> ofTheTask) {
        return new ReviewHistory(ofTheTask.stream()
                .filter(Validation::isOfRecord)
                .filter(validation -> validation.id().value() < current.value())
                .toList());
    }

    public static ReviewHistory of(List<Validation> ofTheTask) {
        return new ReviewHistory(ofTheTask.stream().filter(Validation::isOfRecord).toList());
    }

    public Optional<Validation> lastJudged() {
        return ofRecord.reversed().stream().filter(Validation::judgedItsHead).findFirst();
    }

    public List<KeyedFinding> answersToJudge() {
        return Stream.concat(dismissals(), fixesOfTheLastJudged()).distinct().sorted(ReviewHistory::inTheirOrder).toList();
    }

    public Optional<KeyedFinding> dismissal(FindingKey key) {
        return dismissals().filter(dismissed -> dismissed.key().equals(key)).findFirst();
    }

    private Stream<KeyedFinding> dismissals() {
        return ofRecord.stream().flatMap(validation -> validation.keyedFindings().stream()).filter(KeyedFinding::isADismissal);
    }

    private Stream<KeyedFinding> fixesOfTheLastJudged() {
        return lastJudged().stream().flatMap(validation -> validation.keyedFindings().stream())
                .filter(keyed -> keyed.finding().answer() != null && !keyed.isADismissal());
    }

    private static int inTheirOrder(KeyedFinding first, KeyedFinding second) {
        int byValidation = Long.compare(first.key().validation().value(), second.key().validation().value());
        if (byValidation != 0) {
            return byValidation;
        }
        int byStage = first.key().stage().compareTo(second.key().stage());
        return byStage != 0 ? byStage : Integer.compare(first.key().number(), second.key().number());
    }
}
