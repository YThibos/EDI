package io.github.ythibos.edi.application.fleet;

import java.util.ArrayList;
import java.util.List;

import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.Code;
import org.commonmark.node.Heading;
import org.commonmark.node.Node;
import org.commonmark.node.Text;
import org.commonmark.parser.Parser;

import io.github.ythibos.edi.domain.delivery.HeadingAnchors;
import io.github.ythibos.edi.domain.delivery.NoteHeading;

public final class NoteHeadings {

    private static final Parser MARKDOWN = Parser.builder().build();

    private NoteHeadings() {
    }

    public static Node parsed(String markdown) {
        return MARKDOWN.parse(markdown);
    }

    public static List<NoteHeading> of(String markdown) {
        return in(parsed(markdown));
    }

    public static List<NoteHeading> in(Node note) {
        HeadingAnchors anchors = new HeadingAnchors();
        List<NoteHeading> headings = new ArrayList<>();
        note.accept(new AbstractVisitor() {

            @Override
            public void visit(Heading heading) {
                String text = textOf(heading);
                headings.add(new NoteHeading(text, anchors.anchorOfTheNext(text)));
            }
        });
        return List.copyOf(headings);
    }

    private static String textOf(Heading heading) {
        StringBuilder text = new StringBuilder();
        heading.accept(new AbstractVisitor() {

            @Override
            public void visit(Text literal) {
                text.append(literal.getLiteral());
            }

            @Override
            public void visit(Code code) {
                text.append(code.getLiteral());
            }
        });
        return text.toString();
    }
}
