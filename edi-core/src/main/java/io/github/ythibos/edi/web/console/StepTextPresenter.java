package io.github.ythibos.edi.web.console;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;

import io.github.ythibos.edi.application.fleet.TaskFiles;
import io.github.ythibos.edi.application.fleet.TaskLinks;
import io.github.ythibos.edi.application.fleet.TaskLinksQuery;
import io.github.ythibos.edi.domain.delivery.StepPiece;
import io.github.ythibos.edi.domain.delivery.StepPiece.Code;
import io.github.ythibos.edi.domain.delivery.StepPiece.Link;
import io.github.ythibos.edi.domain.delivery.StepPiece.Prose;
import io.github.ythibos.edi.domain.delivery.StepReference.ToAHeading;
import io.github.ythibos.edi.domain.delivery.StepReference.ToAPathOnTheMachine;
import io.github.ythibos.edi.domain.delivery.StepReference.ToARepositoryFile;
import io.github.ythibos.edi.domain.delivery.StepReference.ToTheWeb;
import io.github.ythibos.edi.domain.delivery.StepText;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.web.console.ConsoleSitrep.Piece;

@Component
public class StepTextPresenter {

    private static final String TASK_PANELS = "/task/";
    private static final String THE_NOTES_TAB = "/report";
    private static final String THE_TASKS_FILES = "/files/";

    private final TaskFiles files;
    private final FileAddresses addresses;

    public StepTextPresenter(TaskFiles files, FileAddresses addresses) {
        this.files = files;
        this.addresses = addresses;
    }

    public List<Piece> piecesOf(TaskId task, String wording, TaskLinks links) {
        return StepText.piecesOf(wording).stream().map(piece -> shown(task, piece, links)).toList();
    }

    private Piece shown(TaskId task, StepPiece piece, TaskLinks links) {
        return switch (piece) {
            case Prose prose -> text(prose.text());
            case Code code -> code.namesAPathOnTheMachine() ? pathOnTheMachine(code.asAPathOnTheMachine()) : code(code.code());
            case Link link -> linkShown(task, link, links);
        };
    }

    private static Piece text(String text) {
        return new Piece(Piece.PROSE, text, null, null, null);
    }

    private Piece pathOnTheMachine(ToAPathOnTheMachine written) {
        return new Piece(Piece.PATH, written.path(), null, null, addresses.addressOf(addresses.pathOf(written)));
    }

    private static Piece code(String code) {
        return new Piece(Piece.CODE, code, null, null, null);
    }

    private Piece linkShown(TaskId task, Link link, TaskLinks links) {
        return switch (link.reference()) {
            case ToAHeading heading -> new Piece(Piece.HEADING, link.text(), theNoteOf(task), heading.anchor(), null);
            case ToTheWeb web -> link(link.text(), web.address());
            case ToARepositoryFile file -> fileOfTheRepository(link.text(), file, links);
            case ToAPathOnTheMachine path -> fileOfTheTaskOrPathOnTheMachine(task, link.text(), path);
        };
    }

    private static String theNoteOf(TaskId task) {
        return TASK_PANELS + task.value() + THE_NOTES_TAB;
    }

    private static Piece link(String text, String href) {
        return new Piece(Piece.LINK, text, href, null, null);
    }

    private static Piece fileOfTheRepository(String text, ToARepositoryFile file, TaskLinks links) {
        if (links == null || links.filesAsLanded() == null) {
            return code(file.path());
        }
        return link(text, links.filesAsLanded() + file.path());
    }

    private Piece fileOfTheTaskOrPathOnTheMachine(TaskId task, String text, ToAPathOnTheMachine written) {
        Path path = addresses.pathOf(written);
        return files.pathInTheDirectoryOf(task, path).map(inTheDirectory -> link(text, fileOfTheTask(task, inTheDirectory)))
                .orElseGet(() -> pathOnTheMachine(written));
    }

    private static String fileOfTheTask(TaskId task, String inTheDirectory) {
        return TaskLinksQuery.TASK_PAGES + task.value() + THE_TASKS_FILES + UriUtils.encodePath(inTheDirectory, StandardCharsets.UTF_8);
    }
}
