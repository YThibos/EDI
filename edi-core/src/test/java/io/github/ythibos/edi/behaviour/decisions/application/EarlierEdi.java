package io.github.ythibos.edi.behaviour.decisions.application;

import java.io.IOException;
import java.nio.file.Path;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.store.StoreFile;
import io.github.ythibos.edi.domain.decision.DecisionNumber;
import io.github.ythibos.edi.testing.TestHome;

record EarlierEdi(Path home, JdbcClient store) {

    private static final String KEPT_ONE_QUESTION_PER_TASK = "11";
    private static final DecisionNumber LAST_NUMBER_ISSUED = new DecisionNumber(7);

    static EarlierEdi keepingOneQuestionPerTaskIn(Path home) throws IOException {
        DataSource store = StoreFile.disposableAt(new EdiHome(home).store());
        Flyway.configure().dataSource(store).target(KEPT_ONE_QUESTION_PER_TASK).load().migrate();
        return new EarlierEdi(home, JdbcClient.create(store));
    }

    DecisionNumber asked(String question, String task) {
        storeTheTask(task);
        storeTheQuestion(question, task);
        offer("A", "LED", 0);
        offer("B", "Oil", 1);
        store.sql("update meta set value = :number where name = 'decision_seq'").param("number", LAST_NUMBER_ISSUED.value()).update();
        return LAST_NUMBER_ISSUED;
    }

    private void storeTheTask(String task) {
        store.sql("insert into task (id, kind, title, state, notes, created_at) values (:task, 'ship', 'Fit the lamp', 'queued', '', :at)")
                .param("task", task).param("at", TestHome.START.toString()).update();
        store.sql("insert into task_project (task_id, position, project) values (:task, 0, 'harness')").param("task", task).update();
    }

    private void storeTheQuestion(String question, String task) {
        store.sql("insert into captain_hold (task_id, kind, reason, set_at) values (:task, 'decision', :question, :at)")
                .param("task", task).param("question", question).param("at", TestHome.START.toString()).update();
        store.sql("""
                        insert into decision (number, task_id, title, context, recommended, recommended_because, raised_at)
                        values (:number, :task, :question, '', 'A', 'it lasts', :at)""")
                .param("number", LAST_NUMBER_ISSUED.value()).param("task", task).param("question", question)
                .param("at", TestHome.START.toString()).update();
    }

    private void offer(String key, String text, int position) {
        store.sql("insert into decision_option (decision_number, position, option_key, option_text) values (:number, :position, :key, :text)")
                .param("number", LAST_NUMBER_ISSUED.value()).param("position", position).param("key", key).param("text", text).update();
    }
}
