package io.github.ythibos.edi.speech.kokoro;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import io.github.ythibos.edi.speech.InstalledSpeech;
import io.github.ythibos.edi.speech.NeedsSpeechFiles;
import io.github.ythibos.edi.speech.ParityFixtures;
import io.github.ythibos.edi.speech.SpeechDevice;
import tools.jackson.databind.JsonNode;

@NeedsSpeechFiles
class KokoroTokensTest {

    private static KokoroEngine kokoro;

    @BeforeAll
    static void loadKokoro() {
        kokoro = KokoroEngine.load(InstalledSpeech.files(), SpeechDevice.CPU, 4, "bf_emma", 0.9f);
    }

    @AfterAll
    static void closeKokoro() {
        kokoro.close();
    }

    @TestFactory
    List<DynamicTest> givesTheTokenIdsKokoroOnnxGivesForEachInventedReply() {
        return ParityFixtures.json("kokoro-tokens.json").valueStream()
                .map(reply -> DynamicTest.dynamicTest(reply.path("text").asString(), () -> assertSameTokens(reply)))
                .toList();
    }

    private static void assertSameTokens(JsonNode reply) {
        String text = reply.path("text").asString();
        List<String> phonemes = reply.path("phonemes").valueStream().map(JsonNode::asString).toList();
        List<List<Long>> tokens = reply.path("tokens").valueStream().map(batch -> batch.valueStream().map(JsonNode::asLong).toList()).toList();

        assertThat(kokoro.phonemesOf(text)).isEqualTo(String.join(" ", phonemes));
        assertThat(kokoro.tokensOf(text)).map(KokoroTokensTest::boxed).isEqualTo(tokens);
    }

    private static List<Long> boxed(long[] tokens) {
        return java.util.Arrays.stream(tokens).boxed().toList();
    }
}
