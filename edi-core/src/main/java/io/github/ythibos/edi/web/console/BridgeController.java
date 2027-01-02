package io.github.ythibos.edi.web.console;

import java.nio.file.Path;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.adapter.home.BridgeMedia;
import io.github.ythibos.edi.application.visor.ShowTheVisor;
import io.github.ythibos.edi.domain.bridge.BridgeMedium;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class BridgeController {

    private static final String BRIDGE = "/api/bridge";
    private static final String THE_BRIDGE_VIEW = "The bridge view";

    private final ShowTheVisor visor;
    private final BridgeMedia media;

    BridgeController(ShowTheVisor visor, BridgeMedia media) {
        this.visor = visor;
        this.media = media;
    }

    @GetMapping(BRIDGE)
    ConsoleBridge bridge(Caller caller) {
        caller.requireThePrimaryOrTheCaptain(THE_BRIDGE_VIEW);
        return new ConsoleBridge(visor.shown().word(), addressOf(BridgeMedium.STILL), addressOf(BridgeMedium.LOOP), addressOf(BridgeMedium.ARRIVAL));
    }

    @GetMapping(BRIDGE + "/{word}")
    ResponseEntity<Resource> medium(@PathVariable String word, Caller caller) {
        caller.requireThePrimaryOrTheCaptain(THE_BRIDGE_VIEW);
        return BridgeMedium.named(word)
                .flatMap(medium -> media.fileOf(medium).flatMap(file -> medium.contentTypeOf(file.toString()).map(type -> served(file, type))))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private String addressOf(BridgeMedium medium) {
        return media.fileOf(medium).map(_ -> BRIDGE + "/" + medium.word()).orElse(null);
    }

    private static ResponseEntity<Resource> served(Path file, String type) {
        return ResponseEntity.ok().contentType(MediaType.valueOf(type)).cacheControl(CacheControl.noCache()).lastModified(file.toFile().lastModified())
                .header("X-Content-Type-Options", "nosniff").body(new FileSystemResource(file));
    }
}
