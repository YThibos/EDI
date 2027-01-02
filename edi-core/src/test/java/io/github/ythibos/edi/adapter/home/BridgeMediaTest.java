package io.github.ythibos.edi.adapter.home;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.domain.bridge.BridgeMedium;

@Tag("adapter")
class BridgeMediaTest {

    @TempDir
    private Path directory;

    @Test
    void namesNoFileWithoutABridgeSection() throws IOException {
        BridgeMedia media = mediaNamedBy("machine: laptop\n");

        assertThat(BridgeMedium.values()).allSatisfy(medium -> assertThat(media.fileOf(medium)).isEmpty());
    }

    @Test
    void findsEachFileTheProfileNamesInTheHomeAndLeavesOutAMissingOne() throws IOException {
        BridgeMedia media = mediaNamedBy("bridge:\n  still: bridge/still.webp\n  arrival: bridge/arrival.mp4\n  loop: ' '\n");
        Path still = written("home/bridge/still.webp");

        assertThat(media.fileOf(BridgeMedium.STILL)).hasValue(new BridgeFile(still, "image/webp"));
        assertThat(media.fileOf(BridgeMedium.ARRIVAL)).isEmpty();
        assertThat(media.fileOf(BridgeMedium.LOOP)).isEmpty();
    }

    @Test
    void leavesOutAFileThatLiesOutsideTheHomeBehindALink() throws IOException {
        BridgeMedia media = mediaNamedBy("bridge:\n  still: bridge/still.webp\n");
        Path outside = written("elsewhere/still.webp");
        Files.createSymbolicLink(Files.createDirectories(directory.resolve("home/bridge")).resolve("still.webp"), outside);

        assertThat(media.fileOf(BridgeMedium.STILL)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = { "/pictures/still.webp", "../still.webp", "bridge/../../still.webp" })
    void refusesAPathOutsideTheHome(String written) throws IOException {
        BridgeMedia media = mediaNamedBy("bridge:\n  still: " + written + "\n");

        assertThatThrownBy(() -> media.fileOf(BridgeMedium.STILL)).isInstanceOf(InvalidConfiguration.class)
                .hasMessageContaining("bridge.still is \"" + written + "\", which is not a path inside the EDI home.");
    }

    @Test
    void refusesAFileOfAKindTheMediumDoesNotTake() throws IOException {
        BridgeMedia media = mediaNamedBy("bridge:\n  loop: bridge/idle.gif\n");

        assertThatThrownBy(() -> media.fileOf(BridgeMedium.LOOP)).isInstanceOf(InvalidConfiguration.class)
                .hasMessageContaining("bridge.loop is \"bridge/idle.gif\", while it takes .mp4, .webm.");
    }

    private BridgeMedia mediaNamedBy(String profile) throws IOException {
        EdiHome home = new EdiHome(directory.resolve("home"));
        Files.createDirectories(home.machineProfile().getParent());
        Files.writeString(home.machineProfile(), profile);
        return new BridgeMedia(home, new MachineProfile(home));
    }

    private Path written(String file) throws IOException {
        Path path = directory.resolve(file);
        Files.createDirectories(path.getParent());
        return Files.writeString(path, "a picture");
    }
}
