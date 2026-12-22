package io.github.ythibos.edi.domain.personality;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

public record CaptainsExamples(List<CaptainsExample> inOrderKept) {

    public static final CaptainsExamples NONE = new CaptainsExamples(List.of());
    public static final int MOST_PER_TRAIT = 20;
    public static final int SHOWN_EVERY = 8;

    public CaptainsExamples {
        inOrderKept = List.copyOf(inOrderKept);
    }

    public boolean isEmpty() {
        return inOrderKept.isEmpty();
    }

    public int countOf(Scale trait) {
        return showing(trait).size();
    }

    public ExampleChange.Kept keeping(CaptainsExample example) {
        refuseTwice(example);
        List<CaptainsExample> kept = new ArrayList<>(inOrderKept);
        List<ExampleChange.MadeRoom> madeRoom = example.traits().stream().flatMap(trait -> roomMadeFor(trait, kept).stream()).toList();
        kept.add(example);
        return new ExampleChange.Kept(new CaptainsExamples(kept), example, madeRoom);
    }

    public ExampleChange.Forgotten forgetting(int number) {
        CaptainsExample forgotten = numbered(number);
        List<CaptainsExample> kept = new ArrayList<>(inOrderKept);
        kept.remove(number - 1);
        return new ExampleChange.Forgotten(new CaptainsExamples(kept), number, forgotten);
    }

    public Optional<ExampleShown> shownOn(int typedMessage, Optional<Mood> mood) {
        return mood.flatMap(signed -> ofTheMood(signed, typedMessage)).or(() -> ofTheTraitWhoseTurnItIs(typedMessage));
    }

    private List<CaptainsExample> showing(Scale trait) {
        return inOrderKept.stream().filter(example -> example.shows(trait)).toList();
    }

    private void refuseTwice(CaptainsExample example) {
        IntStream.range(0, inOrderKept.size())
                .filter(index -> inOrderKept.get(index).isTheExchangeOf(example))
                .findFirst()
                .ifPresent(index -> {
                    throw new IllegalArgumentException("This exchange is kept already, as example " + (index + 1) + ".");
                });
    }

    private static List<ExampleChange.MadeRoom> roomMadeFor(Scale trait, List<CaptainsExample> kept) {
        List<ExampleChange.MadeRoom> madeRoom = new ArrayList<>();
        while (kept.stream().filter(example -> example.shows(trait)).count() >= MOST_PER_TRAIT) {
            CaptainsExample oldest = kept.stream().filter(example -> example.shows(trait)).findFirst().orElseThrow();
            kept.remove(oldest);
            madeRoom.add(new ExampleChange.MadeRoom(trait, oldest));
        }
        return madeRoom;
    }

    private CaptainsExample numbered(int number) {
        if (inOrderKept.isEmpty()) {
            throw new IllegalArgumentException("No example of the captain's is kept, so there is no example " + number + " to forget.");
        }
        if (number < 1 || number > inOrderKept.size()) {
            throw new IllegalArgumentException("There is no example " + number + "; the examples run from 1 to " + inOrderKept.size() + ".");
        }
        return inOrderKept.get(number - 1);
    }

    private Optional<ExampleShown> ofTheMood(Mood mood, int typedMessage) {
        List<CaptainsExample> inTheMood = inOrderKept.stream().filter(example -> example.carries(mood)).toList();
        return inTurn(inTheMood, typedMessage - 1).map(example -> new ExampleShown.OfTheMood(mood, example));
    }

    private static Optional<CaptainsExample> inTurn(List<CaptainsExample> examples, int turn) {
        return examples.isEmpty() ? Optional.empty() : Optional.of(examples.get(Math.floorMod(turn, examples.size())));
    }

    private Optional<ExampleShown> ofTheTraitWhoseTurnItIs(int typedMessage) {
        List<Scale> traits = Arrays.stream(Scale.values()).filter(trait -> countOf(trait) > 0).toList();
        if (typedMessage % SHOWN_EVERY != 0 || traits.isEmpty()) {
            return Optional.empty();
        }
        int turn = typedMessage / SHOWN_EVERY - 1;
        Scale trait = traits.get(Math.floorMod(turn, traits.size()));
        return inTurn(showing(trait), Math.floorDiv(turn, traits.size())).map(example -> new ExampleShown.OfTheTrait(trait, example));
    }
}
