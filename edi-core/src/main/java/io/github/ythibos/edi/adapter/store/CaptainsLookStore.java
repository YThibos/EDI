package io.github.ythibos.edi.adapter.store;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import io.github.ythibos.edi.domain.look.CaptainsLook;
import io.github.ythibos.edi.domain.look.LookSource;

@Component
public class CaptainsLookStore {

    private final JdbcClient store;

    public CaptainsLookStore(JdbcClient store) {
        this.store = store;
    }

    public void record(CaptainsLook look) {
        store.sql("insert into captains_look (source, at) values (:source, :at) on conflict (source) do update set at = excluded.at")
                .param("source", look.source().word())
                .param("at", Columns.text(look.at()))
                .update();
    }

    public Optional<CaptainsLook> latest() {
        return store.sql("select source, at from captains_look")
                .query((row, _) -> new CaptainsLook(LookSource.named(row.getString("source")), Columns.instant(row.getString("at"))))
                .list()
                .stream()
                .reduce(CaptainsLook::laterOf);
    }
}
