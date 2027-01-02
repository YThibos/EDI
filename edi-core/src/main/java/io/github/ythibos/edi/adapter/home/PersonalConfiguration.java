package io.github.ythibos.edi.adapter.home;

import java.nio.file.Path;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import org.springframework.aot.hint.annotation.RegisterReflectionForBinding;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.home.PersonalitySection.Content;
import io.github.ythibos.edi.domain.personality.CaptainsExamples;
import io.github.ythibos.edi.domain.personality.CaptainsPersonality;
import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.EffectCharacter;
import io.github.ythibos.edi.domain.speech.LongestSpoken;
import io.github.ythibos.edi.domain.speech.SpeechChange;
import io.github.ythibos.edi.domain.speech.SpeechSetting;
import io.github.ythibos.edi.domain.speech.SpeechSettings;
import io.github.ythibos.edi.domain.speech.SpeechVoice;
import io.github.ythibos.edi.domain.speech.SpokenKinds;
import io.github.ythibos.edi.domain.status.CaptainAddress;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

@Component
@RegisterReflectionForBinding({PersonalConfiguration.PersonalDocument.class, PersonalConfiguration.IdentitySection.class,
    PersonalConfiguration.PresenceSection.class, PersonalConfiguration.SpeechSection.class})
public class PersonalConfiguration {

    private static final String SPEECH = "speech";
    private static final String ENABLED = "enabled";

    private final Path file;
    private final YAMLMapper yaml = new YAMLMapper();

    public PersonalConfiguration(EdiHome home) {
        this.file = home.personalConfiguration();
    }

    public CaptainAddress address() {
        try {
            return Optional.ofNullable(document().identity().address()).map(CaptainAddress::new).orElse(CaptainAddress.DEFAULT);
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    public PresenceSettings presence() {
        PresenceSection presence = document().presence();
        try {
            return new PresenceSettings(durationOf(presence.autoQuietAfter(), PresenceSettings.AUTO_QUIET_AFTER),
                    durationOf(presence.quietBatch(), PresenceSettings.QUIET_BATCH), Objects.requireNonNullElse(presence.calendarIgnore(), List.of()));
        } catch (DateTimeParseException invalid) {
            throw new InvalidConfiguration(file, "presence holds \"" + invalid.getParsedString() + "\", which is not a duration such as PT15M.");
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    public CaptainsPersonality personality() {
        return personalityIn(document());
    }

    public SpeechSettings speech() {
        SpeechSection speech = document().speech();
        try {
            return new SpeechSettings(Boolean.TRUE.equals(speech.enabled()), spokenKindsOf(speech.speaks()), deliveryOf(speech));
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    public CaptainsExamples examples() {
        return examplesIn(document());
    }

    public void choose(CaptainsPersonality personality) {
        writePersonality(new Content(personality, examples()));
    }

    public void keep(CaptainsExamples examples) {
        writePersonality(new Content(personality(), examples));
    }

    public void changeSpeech(SpeechChange change) {
        ObjectNode section = speechSectionChanged(change);
        write(new SectionChange(SPEECH, Optional.of(section), edited -> section.equals(yaml.readTree(edited).get(SPEECH))));
    }

    public String contentAddressing(CaptainAddress address) {
        return ConfigurationFile.contentOf(file).orElseGet(() -> addressing(address));
    }

    private PersonalDocument document() {
        try {
            return ConfigurationFile.contentOf(file).map(content -> yaml.readValue(content, PersonalDocument.class)).orElse(PersonalDocument.EMPTY);
        } catch (JacksonException unreadable) {
            throw new InvalidConfiguration(file, unreadable.getOriginalMessage());
        }
    }

    private static Duration durationOf(String written, Duration absent) {
        return written == null ? absent : Duration.parse(written.strip());
    }

    private static SpokenKinds spokenKindsOf(List<String> written) {
        return written == null ? SpokenKinds.UNNAMED : SpokenKinds.named(written);
    }

    private static Delivery deliveryOf(SpeechSection speech) {
        Delivery settled = Delivery.SETTLED;
        return new Delivery(
                speech.voice() == null ? settled.voice() : SpeechVoice.named(speech.voice()),
                Objects.requireNonNullElse(speech.speed(), settled.speed()),
                Objects.requireNonNullElse(speech.melody(), settled.melody()),
                Objects.requireNonNullElse(speech.pitch(), settled.pitch()),
                Objects.requireNonNullElse(speech.effect(), settled.effect()),
                speech.character() == null ? settled.character() : EffectCharacter.named(speech.character()),
                speech.longestSpoken() == null ? settled.longest() : new LongestSpoken(speech.longestSpoken()));
    }

    private CaptainsPersonality personalityIn(PersonalDocument document) {
        try {
            return PersonalitySection.personalityIn(document.personality());
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    private CaptainsExamples examplesIn(PersonalDocument document) {
        try {
            return PersonalitySection.examplesIn(document.personality());
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    private void writePersonality(Content content) {
        write(new SectionChange(PersonalitySection.NAME, PersonalitySection.sectionOf(content, ConfigurationYaml.writer()),
                edited -> contentIn(yaml.readValue(edited, PersonalDocument.class)).equals(content)));
    }

    private Content contentIn(PersonalDocument document) {
        return new Content(personalityIn(document), examplesIn(document));
    }

    private ObjectNode speechSectionChanged(SpeechChange change) {
        Delivery chosen = change.appliedTo(Delivery.SETTLED);
        ObjectNode section = writtenSpeechSection();
        change.switchedOn().ifPresent(on -> section.put(ENABLED, on));
        Arrays.stream(SpeechSetting.values()).filter(change::changes).forEach(setting -> keepTheSetting(section, setting, chosen));
        return section;
    }

    private ObjectNode writtenSpeechSection() {
        document();
        JsonNode written = ConfigurationFile.contentOf(file).map(yaml::readTree).map(configuration -> configuration.get(SPEECH)).orElse(null);
        return written instanceof ObjectNode mapping ? mapping.deepCopy() : yaml.createObjectNode();
    }

    private static void keepTheSetting(ObjectNode section, SpeechSetting setting, Delivery chosen) {
        String key = setting.word();
        switch (setting) {
            case VOICE -> section.put(key, chosen.voice().word());
            case SPEED -> section.put(key, chosen.speed());
            case MELODY -> section.put(key, chosen.melody());
            case PITCH -> section.put(key, chosen.pitch());
            case EFFECT -> section.put(key, chosen.effect());
            case CHARACTER -> section.put(key, chosen.character().word());
            case LONGEST_SPOKEN -> section.put(key, chosen.longest().characters());
        }
    }

    private void write(SectionChange change) {
        String section = sectionWriting(change);
        String written = ConfigurationFile.contentOf(file).map(existing -> writingIn(existing, section, change)).orElse(section);
        ConfigurationFile.replace(file, written);
    }

    private static String sectionWriting(SectionChange change) {
        YAMLMapper writer = ConfigurationYaml.writer();
        ObjectNode configuration = writer.createObjectNode();
        return change.section().map(section -> writer.writeValueAsString(configuration.set(change.name(), section))).orElse("");
    }

    private String writingIn(String written, String section, SectionChange change) {
        return withTheSectionIn(written, change.name(), section)
                .filter(edited -> readsAsTheConfigurationHolding(edited, written, change))
                .orElseGet(() -> rendered(written, change));
    }

    private static Optional<String> withTheSectionIn(String written, String name, String section) {
        List<String> lines = new ArrayList<>(written.lines().toList());
        List<Integer> mentions = IntStream.range(0, lines.size()).filter(line -> lines.get(line).startsWith(name + ":")).boxed().toList();
        if (mentions.isEmpty()) {
            return Optional.of(written + (written.endsWith("\n") ? "" : "\n") + section);
        }
        int start = mentions.getFirst();
        if (mentions.size() > 1 || !lines.get(start).stripTrailing().equals(name + ":")) {
            return Optional.empty();
        }
        lines.subList(start, endOfTheSection(lines, start)).clear();
        lines.addAll(start, section.lines().toList());
        return Optional.of(String.join("\n", lines) + "\n");
    }

    private static int endOfTheSection(List<String> lines, int start) {
        int end = start + 1;
        while (end < lines.size() && (lines.get(end).isBlank() || Character.isWhitespace(lines.get(end).charAt(0)))) {
            end++;
        }
        while (end > start + 1 && lines.get(end - 1).isBlank()) {
            end--;
        }
        return end;
    }

    private boolean readsAsTheConfigurationHolding(String edited, String written, SectionChange change) {
        try {
            return change.holdsTheSection().test(edited) && withoutTheSection(edited, change.name()).equals(withoutTheSection(written, change.name()));
        } catch (JacksonException | InvalidConfiguration unreadable) {
            return false;
        }
    }

    private JsonNode withoutTheSection(String content, String name) {
        JsonNode configuration = yaml.readTree(content);
        if (configuration instanceof ObjectNode object) {
            object.remove(name);
        }
        return configuration;
    }

    private String rendered(String written, SectionChange change) {
        YAMLMapper writer = ConfigurationYaml.writer();
        ObjectNode configuration = (ObjectNode) yaml.readTree(written);
        change.section().ifPresentOrElse(section -> configuration.set(change.name(), section), () -> configuration.remove(change.name()));
        return writer.writeValueAsString(configuration);
    }

    private static String addressing(CaptainAddress address) {
        YAMLMapper writer = ConfigurationYaml.writer();
        ObjectNode configuration = writer.createObjectNode();
        configuration.putObject("identity").put("address", address.word());
        return writer.writeValueAsString(configuration);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PersonalDocument(IdentitySection identity, PresenceSection presence, @JsonProperty(PersonalitySection.NAME) JsonNode personality,
            SpeechSection speech) {

        static final PersonalDocument EMPTY = new PersonalDocument(null, null, null, null);

        PersonalDocument {
            identity = Objects.requireNonNullElse(identity, new IdentitySection(null));
            presence = Objects.requireNonNullElse(presence, new PresenceSection(null, null, null));
            speech = Objects.requireNonNullElse(speech, new SpeechSection(null, null, null, null, null, null, null, null, null));
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SpeechSection(Boolean enabled, @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY) List<String> speaks, String voice,
            Double speed, Double melody, Double pitch, Double effect, String character, Integer longestSpoken) {
    }

    private record SectionChange(String name, Optional<ObjectNode> section, Predicate<String> holdsTheSection) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PresenceSection(String autoQuietAfter, String quietBatch, List<String> calendarIgnore) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record IdentitySection(String address) {
    }
}
