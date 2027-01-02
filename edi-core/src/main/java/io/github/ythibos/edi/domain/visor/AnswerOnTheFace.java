package io.github.ythibos.edi.domain.visor;

import java.util.Optional;

public interface AnswerOnTheFace {

    Optional<Expression> to(String message);
}
