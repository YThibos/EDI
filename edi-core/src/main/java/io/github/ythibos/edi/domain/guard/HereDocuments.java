package io.github.ythibos.edi.domain.guard;

import java.util.List;

record HereDocuments(List<HereDocument> documents, int bodiesStart) {

    HereDocuments {
        documents = List.copyOf(documents);
    }

    record HereDocument(String delimiterAsWritten, String program) {
    }
}
