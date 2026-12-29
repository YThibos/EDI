package io.github.ythibos.edi.web.task;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.commonmark.node.Heading;
import org.commonmark.node.Node;
import org.commonmark.renderer.html.AttributeProvider;
import org.commonmark.renderer.html.HtmlRenderer;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.fleet.NoteHeadings;
import io.github.ythibos.edi.application.fleet.TaskFiles;
import io.github.ythibos.edi.domain.decision.TaskReference;
import io.github.ythibos.edi.domain.delivery.NoteHeading;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class TaskPagesController {

    private static final String READ_ONLY_PAGE = "default-src 'none'; style-src 'unsafe-inline'; img-src 'self'";
    private static final String READ_ONLY_FILE = "sandbox; " + READ_ONLY_PAGE;
    private static final MediaType HTML = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);
    private static final MediaType TEXT = new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8);
    private static final String MARKDOWN = "md";
    private static final Map<String, MediaType> SHOWN_AS = Map.of(
            "html", HTML,
            "htm", HTML,
            "json", MediaType.APPLICATION_JSON,
            "png", MediaType.IMAGE_PNG,
            "jpg", MediaType.IMAGE_JPEG,
            "jpeg", MediaType.IMAGE_JPEG,
            "gif", MediaType.IMAGE_GIF,
            "svg", MediaType.valueOf("image/svg+xml"),
            "pdf", MediaType.APPLICATION_PDF);

    private final WorkersRoot workersRoot;
    private final TaskStore tasks;
    private final TaskFiles files;

    TaskPagesController(WorkersRoot workersRoot, TaskStore tasks, TaskFiles files) {
        this.workersRoot = workersRoot;
        this.tasks = tasks;
        this.files = files;
    }

    @GetMapping("/api/tasks/{reference}/pages/report")
    ResponseEntity<String> report(@PathVariable String reference, Caller caller) {
        return page(reference, "report.md", "report", caller);
    }

    @GetMapping("/api/tasks/{reference}/pages/brief")
    ResponseEntity<String> brief(@PathVariable String reference, Caller caller) {
        return page(reference, "brief.md", "brief", caller);
    }

    @GetMapping("/api/tasks/{reference}/files/{*path}")
    ResponseEntity<byte[]> file(@PathVariable String reference, @PathVariable String path, Caller caller) {
        requireTheCaptainOrThePrimary(caller, "Reading a file of a task's directory");
        TaskId task = tasks.get(TaskReference.parse(reference)).id();
        String written = path.substring(1);
        Optional<Path> file = files.fileOf(task, written);
        if (file.isEmpty()) {
            return refused(HttpStatus.FORBIDDEN, written + " leaves the directory of " + task + "; the console serves only the task's own files.\n");
        }
        if (!Files.isRegularFile(file.get())) {
            return refused(HttpStatus.NOT_FOUND, task + " has no file " + written + ".\n");
        }
        return shown(task, written, file.get());
    }

    private ResponseEntity<String> page(String reference, String file, String what, Caller caller) {
        requireTheCaptainOrThePrimary(caller, "Reading a task's " + what);
        TaskId task = tasks.get(TaskReference.parse(reference)).id();
        Path page = workersRoot.taskDirectory(task).resolve(file);
        if (!Files.isRegularFile(page)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(TEXT).body(task + " has no " + what + " yet.\n");
        }
        return ResponseEntity.ok().contentType(HTML).cacheControl(CacheControl.noStore()).header("Content-Security-Policy", READ_ONLY_PAGE)
                .body(rendered(task + " " + what, page));
    }

    private static void requireTheCaptainOrThePrimary(Caller caller, String reading) {
        if (!(caller instanceof Caller.Captain)) {
            caller.requireThePrimaryOrTheTerminal(reading);
        }
    }

    private static ResponseEntity<byte[]> refused(HttpStatus status, String why) {
        return ResponseEntity.status(status).contentType(TEXT).body(why.getBytes(StandardCharsets.UTF_8));
    }

    private ResponseEntity<byte[]> shown(TaskId task, String written, Path file) {
        String extension = extensionOf(file);
        boolean isANote = extension.equals(MARKDOWN);
        byte[] body = isANote ? rendered(task + " " + written, file).getBytes(StandardCharsets.UTF_8) : bytesOf(file);
        return ResponseEntity.ok().contentType(isANote ? HTML : SHOWN_AS.getOrDefault(extension, TEXT)).cacheControl(CacheControl.noStore())
                .header("Content-Security-Policy", READ_ONLY_FILE).header("X-Content-Type-Options", "nosniff").body(body);
    }

    private static String rendered(String title, Path note) {
        Node parsed = NoteHeadings.parsed(contentOf(note));
        return document(title, rendererAnchoring(NoteHeadings.in(parsed)).render(parsed));
    }

    private static HtmlRenderer rendererAnchoring(List<NoteHeading> headings) {
        return HtmlRenderer.builder().escapeHtml(true).sanitizeUrls(true).attributeProviderFactory(_ -> anchored(headings)).build();
    }

    private static AttributeProvider anchored(List<NoteHeading> headings) {
        Iterator<NoteHeading> inOrder = headings.iterator();
        return (node, _, attributes) -> {
            if (node instanceof Heading) {
                attributes.put("id", inOrder.next().anchor());
            }
        };
    }

    private static String extensionOf(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String contentOf(Path page) {
        return new String(bytesOf(page), StandardCharsets.UTF_8);
    }

    private static byte[] bytesOf(Path file) {
        try {
            return Files.readAllBytes(file);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    private static String document(String title, String body) {
        return "<!doctype html>\n<html lang=\"en\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<title>" + escaped(title) + " · EDI</title><style>body{font-family:system-ui,sans-serif;max-width:52rem;margin:2rem auto;padding:0 1rem;"
                + "line-height:1.5;color:#1b2440;background:#fbfcff}pre,code{font-family:ui-monospace,monospace;background:#eef1fa}pre{padding:.75rem;"
                + "overflow-x:auto}@media (prefers-color-scheme:dark){body{color:#dfe6ff;background:#0a1126}pre,code{background:#111d3d}a{color:#56c8ff}}"
                + "</style></head><body>\n" + body + "</body></html>\n";
    }

    private static String escaped(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
