package io.github.ythibos.edi.domain.personality;

import java.util.List;

public sealed interface ExampleChange {

    CaptainsExamples examples();

    record Kept(CaptainsExamples examples, CaptainsExample kept, List<MadeRoom> madeRoom) implements ExampleChange {

        public Kept {
            madeRoom = List.copyOf(madeRoom);
        }
    }

    record Forgotten(CaptainsExamples examples, int number, CaptainsExample forgotten) implements ExampleChange {
    }

    record MadeRoom(Scale trait, CaptainsExample gone) {
    }
}
