package io.github.ythibos.edi.domain.speech;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public record SpeechChange(Optional<Boolean> switchedOn, Map<SpeechSetting, String> values) {

    public static final String HOW_TO_CHANGE = "A speech change names settings with their values, such as speed 1.0 pitch -1; the settings are "
            + SpeechSetting.listed() + ".";

    public SpeechChange {
        values = Map.copyOf(values);
    }

    public static SpeechChange switchingTo(boolean on) {
        return new SpeechChange(Optional.of(on), Map.of());
    }

    public static SpeechChange parse(Optional<Boolean> switchedOn, List<String> words) {
        if (words.size() % 2 != 0 || (switchedOn.isEmpty() && words.isEmpty())) {
            throw new IllegalArgumentException(HOW_TO_CHANGE);
        }
        return new SpeechChange(switchedOn, valuesIn(words));
    }

    public SpeechSettings appliedTo(SpeechSettings settings) {
        return new SpeechSettings(switchedOn.orElse(settings.on()), settings.spoken(), appliedTo(settings.delivery()));
    }

    public Delivery appliedTo(Delivery delivery) {
        Delivery changed = delivery;
        for (Map.Entry<SpeechSetting, String> value : values.entrySet()) {
            changed = changed.changed(value.getKey(), value.getValue());
        }
        return changed;
    }

    public boolean switches() {
        return switchedOn.isPresent();
    }

    public boolean changes(SpeechSetting setting) {
        return values.containsKey(setting);
    }

    private static Map<SpeechSetting, String> valuesIn(List<String> words) {
        Map<SpeechSetting, String> values = new EnumMap<>(SpeechSetting.class);
        for (int setting = 0; setting < words.size(); setting += 2) {
            SpeechSetting named = SpeechSetting.named(words.get(setting));
            if (values.put(named, words.get(setting + 1)) != null) {
                throw new IllegalArgumentException("The change names " + named.word() + " twice; name each setting once.");
            }
        }
        return values;
    }
}
