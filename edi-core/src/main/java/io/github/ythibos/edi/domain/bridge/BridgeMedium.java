package io.github.ythibos.edi.domain.bridge;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

public enum BridgeMedium {
    STILL(ContentTypes.PICTURES),
    LOOP(ContentTypes.CLIPS),
    ARRIVAL(ContentTypes.CLIPS);

    private final Map<String, String> contentTypes;

    BridgeMedium(Map<String, String> contentTypes) {
        this.contentTypes = contentTypes;
    }

    public static Optional<BridgeMedium> named(String word) {
        return Arrays.stream(values()).filter(medium -> medium.word().equals(word)).findFirst();
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Optional<String> contentTypeOf(String file) {
        return Optional.ofNullable(contentTypes.get(extensionOf(file)));
    }

    public String takenExtensions() {
        return contentTypes.keySet().stream().sorted().map(extension -> "." + extension).collect(Collectors.joining(", "));
    }

    private static String extensionOf(String file) {
        return file.substring(file.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    private static final class ContentTypes {

        static final Map<String, String> PICTURES = Map.of(
                "avif", "image/avif",
                "jpeg", "image/jpeg",
                "jpg", "image/jpeg",
                "png", "image/png",
                "webp", "image/webp");
        static final Map<String, String> CLIPS = Map.of(
                "mp4", "video/mp4",
                "webm", "video/webm");
    }
}
