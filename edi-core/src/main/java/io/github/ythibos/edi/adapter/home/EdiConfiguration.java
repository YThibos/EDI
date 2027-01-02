package io.github.ythibos.edi.adapter.home;

import java.nio.file.Path;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.delivery.ConfigurationFileName;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

@Component
public class EdiConfiguration {

    private static final String KEY_SEPARATOR = "\\.";

    private final EdiHome home;
    private final YAMLMapper yaml = new YAMLMapper();

    public EdiConfiguration(EdiHome home) {
        this.home = home;
    }

    public Optional<String> valueAt(ConfigurationFileName name, String key) {
        Path file = fileOf(name);
        return ConfigurationFile.contentOf(file).flatMap(content -> valueIn(treeOf(file, content), file, key));
    }

    private Path fileOf(ConfigurationFileName name) {
        return switch (name) {
            case MACHINE -> home.machineProfile();
            case PROJECTS -> home.projectRegistry();
            case PERSONAL -> home.personalConfiguration();
        };
    }

    private JsonNode treeOf(Path file, String content) {
        try {
            return yaml.readTree(content);
        } catch (JacksonException unreadable) {
            throw new InvalidConfiguration(file, UnreadableProfileReason.of(unreadable));
        }
    }

    private static Optional<String> valueIn(JsonNode document, Path file, String key) {
        JsonNode value = document;
        for (String part : key.split(KEY_SEPARATOR)) {
            value = value.isArray() ? entryNamed(part, value) : value.path(part);
        }
        if (value.isContainer()) {
            throw new InvalidConfiguration(file, key + " holds more than one value.");
        }
        return value.isMissingNode() || value.isNull() ? Optional.empty() : Optional.of(value.asString());
    }

    private static JsonNode entryNamed(String name, JsonNode entries) {
        return entries.valueStream().filter(entry -> name.equals(entry.path("name").asString(null))).findFirst().orElseGet(() -> entries.path(entries.size()));
    }
}
