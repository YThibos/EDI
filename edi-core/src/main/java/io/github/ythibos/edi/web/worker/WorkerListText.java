package io.github.ythibos.edi.web.worker;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.application.worker.WorkerList;
import io.github.ythibos.edi.domain.status.WorkerWords;
import io.github.ythibos.edi.domain.worker.Worker;
import io.github.ythibos.edi.web.text.Table;
import io.github.ythibos.edi.web.text.TextPresenter;
import io.github.ythibos.edi.web.text.Words;

@Component
public class WorkerListText implements TextPresenter<WorkerList> {

    private final HealthWords healthWords;

    public WorkerListText(HealthWords healthWords) {
        this.healthWords = healthWords;
    }

    @Override
    public Class<WorkerList> presents() {
        return WorkerList.class;
    }

    @Override
    public String text(WorkerList workers) {
        Table table = new Table("  ").line(Words.counted("Workers", workers.entries().size()));
        workers.entries().forEach(entry -> table.row(
                entry.worker().id().toString(),
                healthWords.of(entry.health()),
                entry.worker().category().value(),
                entry.worker().route().toString(),
                lastStatusOf(entry.worker())));
        return table.text();
    }

    public static String lastStatusOf(Worker worker) {
        return worker.lastStatus() == null
                ? "no status yet"
                : worker.lastStatus().report().state().word() + ", " + WorkerWords.quoted(worker.lastStatus().report().text());
    }
}
