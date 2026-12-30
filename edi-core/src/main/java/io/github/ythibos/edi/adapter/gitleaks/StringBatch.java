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

    static final int LONGEST_PIECE = 50_000;
    static final int OVERLAP = 25_000;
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
            if (bytes + piece.bytes() > Gitleaks.BYTES_READ_WHOLE) {
                batches.add(new StringBatch(file, batch));
                batch = lastBytesOf(batch);
                bytes = bytesOf(batch);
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

    private static List<Piece> lastBytesOf(List<Piece> batch) {
        List<Piece> carried = new ArrayList<>();
        int bytes = 0;
        for (int at = batch.size() - 1; at >= 0 && bytes < OVERLAP; at--) {
            Piece tail = batch.get(at).lastBytes(OVERLAP - bytes);
            carried.addFirst(tail);
            bytes += tail.bytes();
        }
        return carried;
    }

    private static int bytesOf(List<Piece> batch) {
        return batch.stream().mapToInt(Piece::bytes).sum();
    }

    record Piece(int string, String text) {

        int bytes() {
            return text.length() + BETWEEN_PIECES.length();
        }

        Piece lastBytes(int bytes) {
            return text.length() <= bytes ? this : new Piece(string, text.substring(text.length() - bytes));
        }
    }
}
