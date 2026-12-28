package io.github.ythibos.edi.speech.espeak;

sealed interface LinePart {

    record Chunk(int index) implements LinePart {
    }

    record Mark(String text) implements LinePart {
    }
}
