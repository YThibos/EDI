package io.github.ythibos.edi.domain.visor;

public sealed interface Face permits Visor, Expression {

    String word();
}
