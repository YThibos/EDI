package io.github.ythibos.edi.application.fleet;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.home.WorkersRoot;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;
import io.github.ythibos.edi.domain.task.TaskId;

@Service
public class DeliveryNotesQuery {

    private final WorkersRoot workersRoot;

    public DeliveryNotesQuery(WorkersRoot workersRoot) {
        this.workersRoot = workersRoot;
    }

    public Map<TaskId, DeliveryNote> notesOf(Collection<TaskId> tasks) {
        Map<TaskId, DeliveryNote> notes = new LinkedHashMap<>();
        tasks.forEach(task -> notes.computeIfAbsent(task, this::noteOf));
        return notes;
    }

    public DeliveryNote noteOf(TaskId task) {
        Path note = noteFileOf(task);
        if (!Files.isRegularFile(note)) {
            return DeliveryNote.BLANK;
        }
        try {
            return noteReadFrom(Files.readString(note));
        } catch (IOException unreadable) {
            return DeliveryNote.BLANK;
        }
    }

    private Path noteFileOf(TaskId task) {
        return workersRoot.taskDirectory(task).resolve(TaskLinksQuery.REPORT);
    }

    private static DeliveryNote noteReadFrom(String markdown) {
        return DeliveryNote.of(markdown, NoteHeadings.of(markdown));
    }
}
