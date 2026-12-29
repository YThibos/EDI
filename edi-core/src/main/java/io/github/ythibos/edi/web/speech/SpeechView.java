package io.github.ythibos.edi.web.speech;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.ythibos.edi.domain.speech.Delivery;
import io.github.ythibos.edi.domain.speech.EffectCharacter;
import io.github.ythibos.edi.domain.speech.SpeechRange;
import io.github.ythibos.edi.domain.speech.SpeechSetting;
import io.github.ythibos.edi.domain.speech.SpeechSettings;
import io.github.ythibos.edi.domain.speech.SpeechVoice;

public record SpeechView(boolean on, DeliveryView delivery, DeliveryView settled, List<String> voices, List<String> characters,
        Map<String, RangeView> ranges) {

    public SpeechView {
        voices = List.copyOf(voices);
        characters = List.copyOf(characters);
        ranges = Map.copyOf(ranges);
    }

    static SpeechView of(SpeechSettings settings) {
        return new SpeechView(settings.on(), DeliveryView.of(settings.delivery()), DeliveryView.of(Delivery.SETTLED),
                Arrays.stream(SpeechVoice.values()).map(SpeechVoice::word).toList(),
                Arrays.stream(EffectCharacter.values()).map(EffectCharacter::word).toList(), numberRanges());
    }

    private static Map<String, RangeView> numberRanges() {
        Map<String, RangeView> ranges = new LinkedHashMap<>();
        ranges.put(SpeechSetting.SPEED.word(), RangeView.of(Delivery.SPEED));
        ranges.put(SpeechSetting.MELODY.word(), RangeView.of(Delivery.MELODY));
        ranges.put(SpeechSetting.PITCH.word(), RangeView.of(Delivery.PITCH));
        ranges.put(SpeechSetting.EFFECT.word(), RangeView.of(Delivery.EFFECT));
        ranges.put(SpeechSetting.LONGEST_SPOKEN.word(), RangeView.of(Delivery.LONGEST_SPOKEN));
        return ranges;
    }

    public record DeliveryView(String voice, double speed, double melody, double pitch, double effect, String character, int longestSpoken) {

        static DeliveryView of(Delivery delivery) {
            return new DeliveryView(delivery.voice().word(), delivery.speed(), delivery.melody(), delivery.pitch(), delivery.effect(),
                    delivery.character().word(), delivery.longest().characters());
        }
    }

    public record RangeView(double lowest, double highest) {

        static RangeView of(SpeechRange range) {
            return new RangeView(range.lowest(), range.highest());
        }
    }
}
