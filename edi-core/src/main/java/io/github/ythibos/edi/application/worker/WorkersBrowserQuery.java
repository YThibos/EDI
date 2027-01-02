package io.github.ythibos.edi.application.worker;

import org.springframework.stereotype.Service;

import io.github.ythibos.edi.adapter.browser.WorkersBrowser;

@Service
public class WorkersBrowserQuery {

    private final WorkersBrowser browser;

    public WorkersBrowserQuery(WorkersBrowser browser) {
        this.browser = browser;
    }

    public WorkersBrowserReport current() {
        return new WorkersBrowserReport(browser.whyNoneStarts());
    }
}
