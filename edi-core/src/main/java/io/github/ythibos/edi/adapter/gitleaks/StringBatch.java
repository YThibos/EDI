package io.github.ythibos.edi.adapter.gitleaks;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import io.github.ythibos.edi.domain.publish.HandOutFile;

record StringBatch(HandOutFile file, List<StringBatch.Piece> pieces) {

    static final int BYTES_READ_WHOLE = 100_000;
    static final int LONGEST_PIECE = 40_000;
    static final int OVERLAP = 8_000;
    private static final String BETWEEN_PIECES = "\n\n";
    private static final int LINES_PER_PIECE = 2;

    StringBatch {
        pieces = List.copyOf(pieces);
    }

    static List<StringBatch> of(List<HandOutFile> files) {
        return files.stream().flatMap(StringBatch::batchesOf).toList();
    }

    int stringOnLine(int line) {
        return pieces.get((line - 1) / LINES_PER_PIECE).string();
    }

    void writeTo(Path target) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(target)) {
            for (Piece piece : pieces) {
                writer.write(piece.text());
                writer.write(BETWEEN_PIECES);
            }
        }
    }

    private static Stream<StringBatch> batchesOf(HandOutFile file) {
        List<StringBatch> batches = new ArrayList<>();
        List<Piece> batch = new ArrayList<>();
        int bytes = 0;
        for (Piece piece : piecesOf(file)) {
            if (bytes + piece.bytes() > BYTES_READ_WHOLE) {
                batches.add(new StringBatch(file, batch));
                batch = new ArrayList<>();
                bytes = 0;
            }
            batch.add(piece);
            bytes += piece.bytes();
        }
        if (!batch.isEmpty()) {
            batches.add(new StringBatch(file, batch));
        }
        return batches.stream();
    }

    private static List<Piece> piecesOf(HandOutFile file) {
        return IntStream.range(0, file.strings().size()).boxed().flatMap(string -> piecesOf(string, file.strings().get(string))).toList();
    }

    private static Stream<Piece> piecesOf(int string, String text) {
        if (text.length() <= LONGEST_PIECE) {
            return Stream.of(new Piece(string, text));
        }
        return IntStream.iterate(0, start -> start + OVERLAP < text.length(), start -> start + LONGEST_PIECE - OVERLAP)
                .mapToObj(start -> new Piece(string, text.substring(start, Math.min(text.length(), start + LONGEST_PIECE))));
    }

    record Piece(int string, String text) {

        int bytes() {
            return text.length() + BETWEEN_PIECES.length();
        }
    }
}
