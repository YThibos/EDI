package io.github.ythibos.edi.web.validation;

import java.util.List;

record FindingsAnswerRequest(String stage, String answer, List<Integer> findings, String why) {
}
