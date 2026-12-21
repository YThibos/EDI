package io.github.ythibos.edi.testing;

import io.github.ythibos.edi.application.fleet.NoteHeadings;
import io.github.ythibos.edi.domain.delivery.DeliveryNote;

public final class DeliveryNotes {

    private DeliveryNotes() {
    }

    public static DeliveryNote read(String markdown) {
        return DeliveryNote.of(markdown, NoteHeadings.of(markdown));
    }
}
