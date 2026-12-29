package io.github.ythibos.edi.adapter.git;

public class ExchangeUnreachable extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ExchangeUnreachable(String cause) {
        super(cause);
    }
}
