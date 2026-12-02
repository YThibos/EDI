package io.github.ythibos.edi.domain.guard;

import java.util.List;
import java.util.regex.Pattern;

record HereDocuments(List<String> delimitersAsWritten, boolean bodiesExpand) {

    private static final Pattern PLAIN_DELIMITER = Pattern.compile("[A-Za-z0-9_]+|'[A-Za-z0-9_]+'|\"[A-Za-z0-9_]+\"");

    HereDocuments {
        delimitersAsWritten = List.copyOf(delimitersAsWritten);
    }

    boolean arePlain() {
        return !bodiesExpand && delimitersAsWritten.stream().allMatch(delimiter -> PLAIN_DELIMITER.matcher(delimiter).matches());
    }
}
