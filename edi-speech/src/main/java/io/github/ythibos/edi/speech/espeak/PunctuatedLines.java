package io.github.ythibos.edi.speech.espeak;

import java.util.List;

record PunctuatedLines(List<String> chunks, List<List<LinePart>> lines) {

    String joined(List<Integer> group) {
        return String.join(" ", group.stream().map(chunks::get).toList());
    }
}
