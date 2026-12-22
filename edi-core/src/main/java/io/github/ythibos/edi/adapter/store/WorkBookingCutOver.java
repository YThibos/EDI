package io.github.ythibos.edi.adapter.store;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class WorkBookingCutOver {

    private final JdbcClient store;

    public WorkBookingCutOver(JdbcClient store) {
        this.store = store;
    }

    public boolean precedes(LoggedEvent event) {
        return event.sequence() > lastEventBeforeTheCoreBooked();
    }

    private long lastEventBeforeTheCoreBooked() {
        return store.sql("select coalesce(max(sequence), 0) from work_booking_cut_over").query((row, _) -> row.getLong(1)).single();
    }
}
