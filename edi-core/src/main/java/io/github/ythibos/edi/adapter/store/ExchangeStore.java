package io.github.ythibos.edi.adapter.store;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.exchange.ExchangeMessage;
import io.github.ythibos.edi.domain.exchange.ExchangeOutage;
import io.github.ythibos.edi.domain.exchange.InstanceName;
import io.github.ythibos.edi.domain.exchange.MessageName;

@Component
public class ExchangeStore {

    private final JdbcClient store;

    public ExchangeStore(JdbcClient store) {
        this.store = store;
    }

    public boolean wasNoticed(MessageName name) {
        return store.sql("select exists (select 1 from exchange_message where name = :name)")
                .param("name", name.value())
                .query((row, _) -> row.getBoolean(1))
                .single();
    }

    public void notice(ExchangeMessage message, Instant at) {
        store.sql("insert into exchange_message (name, sender, sent, wants_reply, in_the_exchange, noticed_at)"
                        + " values (:name, :sender, :sent, :reply, :present, :noticed)")
                .param("name", message.name().value())
                .param("sender", message.sender().value())
                .param("sent", Columns.text(message.sent()))
                .param("reply", message.wantsAReply() ? 1 : 0)
                .param("present", message.inTheExchange() ? 1 : 0)
                .param("noticed", Columns.text(at))
                .update();
    }

    public List<ExchangeMessage> unconfirmed() {
        return store.sql("select name, sender, sent, wants_reply, in_the_exchange from exchange_message where confirmed_at is null order by sent, name")
                .query((row, _) -> message(row))
                .list();
    }

    public void confirm(MessageName name, Instant at) {
        store.sql("update exchange_message set confirmed_at = :at where name = :name and confirmed_at is null")
                .param("at", Columns.text(at))
                .param("name", name.value())
                .update();
    }

    public void recordWhetherItIsInTheExchange(MessageName name, boolean inTheExchange) {
        store.sql("update exchange_message set in_the_exchange = :present where name = :name")
                .param("present", inTheExchange ? 1 : 0)
                .param("name", name.value())
                .update();
    }

    public Optional<ExchangeOutage> openOutage() {
        return store.sql("select since, cause from exchange_outage where ended_at is null")
                .query((row, _) -> new ExchangeOutage(Columns.instant(row.getString("since")), row.getString("cause")))
                .optional();
    }

    public void open(ExchangeOutage outage) {
        store.sql("insert into exchange_outage (since, cause) values (:since, :cause)")
                .param("since", Columns.text(outage.since()))
                .param("cause", outage.cause())
                .update();
    }

    public void endTheOutage(Instant at) {
        store.sql("update exchange_outage set ended_at = :at where ended_at is null").param("at", Columns.text(at)).update();
    }

    private static ExchangeMessage message(ResultSet row) throws SQLException {
        return new ExchangeMessage(new MessageName(row.getString("name")), new InstanceName(row.getString("sender")),
                Columns.instant(row.getString("sent")), row.getInt("wants_reply") == 1, row.getInt("in_the_exchange") == 1);
    }
}
