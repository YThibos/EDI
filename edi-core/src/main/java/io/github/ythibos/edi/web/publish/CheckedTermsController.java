package io.github.ythibos.edi.web.publish;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.application.publish.CheckedTerms;
import io.github.ythibos.edi.application.publish.CheckedTermsQuery;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class CheckedTermsController {

    private final CheckedTermsQuery checkedTerms;

    CheckedTermsController(CheckedTermsQuery checkedTerms) {
        this.checkedTerms = checkedTerms;
    }

    @GetMapping("/api/publish-checks/terms")
    CheckedTerms terms(Caller caller) {
        caller.requireTheHomeToken("edi health");
        return checkedTerms.current();
    }
}
