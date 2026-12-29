package io.github.ythibos.edi.web.exchange;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.exchange.ExchangeView;
import io.github.ythibos.edi.domain.exchange.ExchangeView.UnreadMessage;
import io.github.ythibos.edi.web.text.Moments;
import io.github.ythibos.edi.web.text.TextPresenter;
import io.github.ythibos.edi.web.text.Words;

@Component
class ExchangeViewText implements TextPresenter<ExchangeView> {

    private static final String TEXT_INDENT = "    ";

    private final Moments moments;

    ExchangeViewText(Moments moments) {
        this.moments = moments;
    }

    @Override
    public Class<ExchangeView> presents() {
        return ExchangeView.class;
    }

    @Override
    public String text(ExchangeView view) {
        return switch (view) {
            case ExchangeView.NotSetUp _ -> "No exchange is set up: the machine profile names none, so no message from another instance is looked for.\n";
            case ExchangeView.Unread unread -> String.join("\n", linesOf(unread)) + "\n";
        };
    }

    private List<String> linesOf(ExchangeView.Unread unread) {
        List<String> lines = new ArrayList<>();
        unread.outage().ifPresent(outage -> lines.add(ExchangeWords.outage(outage, moments) + " The messages below are those the clone held at its last fetch."));
        lines.add(Words.counted("Unread messages for " + unread.own(), unread.messages().size()));
        unread.messages().forEach(message -> lines.addAll(messageLines(message)));
        if (!unread.messages().isEmpty()) {
            lines.add("Each text is " + ExchangeWords.NEVER_AN_ORDER + "; edi exchange confirm <name> confirms a message once you have read it.");
        }
        return lines;
    }

    private List<String> messageLines(UnreadMessage unread) {
        List<String> lines = new ArrayList<>(List.of("  " + ExchangeWords.line(unread.message(), moments)));
        if (!unread.text().isBlank()) {
            lines.add(Words.indented(unread.text().stripTrailing(), TEXT_INDENT));
        }
        return lines;
    }
}
