package io.github.ythibos.edi.web.report;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.github.ythibos.edi.domain.reply.TopicHeadings;
import io.github.ythibos.edi.web.access.Caller;

@RestController
class HeadingController {

    @PostMapping("/api/headings")
    TopicHeadings headings(@RequestBody HeadingsRequest request, Caller caller) {
        caller.requireTheHomeToken("edi heading");
        return request.headings();
    }
}
