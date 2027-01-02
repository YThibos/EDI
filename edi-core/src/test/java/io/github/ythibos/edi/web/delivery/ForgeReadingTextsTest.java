package io.github.ythibos.edi.web.delivery;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.github.ythibos.edi.domain.delivery.CheckOnTheHead;
import io.github.ythibos.edi.domain.delivery.FailedCheckLog;
import io.github.ythibos.edi.domain.delivery.FailedChecks;
import io.github.ythibos.edi.domain.delivery.ForgeKind;
import io.github.ythibos.edi.domain.delivery.ForgeRepository;
import io.github.ythibos.edi.domain.delivery.HeadChecks;
import io.github.ythibos.edi.domain.delivery.Issue;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestReading;
import io.github.ythibos.edi.domain.delivery.MergeRequestState;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.Mergeability;
import io.github.ythibos.edi.domain.delivery.Remark;
import io.github.ythibos.edi.domain.publish.RequestText;
import io.github.ythibos.edi.web.PresenterFixtures;

class ForgeReadingTextsTest {

    private static final MergeRequestAddress LAMP = new MergeRequestAddress(ForgeRepository.registered(ForgeKind.GITHUB, null, "example-owner/harness"), 7);
    private static final CheckOnTheHead FAILED_BUILD = new CheckOnTheHead("CI / build", "failure", "https://ci.example.org/12");

    private final RemarksText remarks = new RemarksText(PresenterFixtures.moments());

    @Test
    void writesAnIssueWithItsTextAndItsComments() {
        Issue issue = new Issue(3, "https://github.com/example-owner/harness/issues/3", "open", "keeper", List.of("backlog", "urgent"), "HRN-3 Fit the lamp",
                "Brass.\n\nIn the hall.\n", List.of(Remark.onTheWhole("rigger", Instant.parse("2026-10-21T12:37:04Z"), "Which hall?\nThe long one?")));

        assertThat(new IssueText(remarks).text(issue)).isEqualTo("""
                HRN-3 Fit the lamp
                https://github.com/example-owner/harness/issues/3
                State: open, opened by keeper
                Labels: backlog, urgent

                Brass.

                In the hall.

                Comments (1)

                rigger at 2026-10-21 12:37 UTC
                  Which hall?
                  The long one?
                """);
    }

    @Test
    void writesARequestWithItsChecksAndTheRemarksOnItsLines() {
        MergeRequestView view = new MergeRequestView(LAMP, MergeRequestState.OPEN, true, "feature/HRN-3", "main", "1111111", HeadChecks.FAILED,
                Mergeability.MERGEABLE, null, null, List.of());
        MergeRequestReading reading = new MergeRequestReading(view, "rigger", new RequestText("HRN-3 Fit the lamp", ""), List.of(FAILED_BUILD),
                List.of(new Remark("keeper", Instant.parse("2026-10-21T13:00:00Z"), "lamp.txt:4", "Polish this."),
                        new Remark("keeper", Instant.parse("2026-10-21T14:00:00Z"), "review, approved", "")));

        assertThat(new MergeRequestReadingText(remarks).text(reading)).isEqualTo("""
                HRN-3 Fit the lamp
                https://github.com/example-owner/harness/pull/7
                State: open, a draft, opened by rigger
                From feature/HRN-3 at 1111111 into main

                Checks on its head (1)
                  failure  CI / build  https://ci.example.org/12

                Comments (2)

                keeper at 2026-10-21 13:00 UTC, lamp.txt:4
                  Polish this.

                keeper at 2026-10-21 14:00 UTC, review, approved
                """);
    }

    @Test
    void writesTheFailedLogOfEachFailingCheckAndSaysWhyOneIsMissing() {
        FailedChecks failed = new FailedChecks(LAMP, "1111111", List.of(FailedCheckLog.of(FAILED_BUILD, "build\tThe lamp does not light."),
                FailedCheckLog.keptElsewhere(new CheckOnTheHead("licences", "failure", "https://ci.example.org/2")),
                FailedCheckLog.notGiven(new CheckOnTheHead("CI / native", "failure", "https://ci.example.org/13"), "run 11 is still in progress")));

        assertThat(new FailedChecksText().text(failed)).isEqualTo("""
                Failed checks on https://github.com/example-owner/harness/pull/7 at 1111111 (3)

                CI / build, failure: https://ci.example.org/12
                build\tThe lamp does not light.

                licences, failure: https://ci.example.org/2
                The forge keeps no log of it; its link tells more.

                CI / native, failure: https://ci.example.org/13
                The forge gave no log of it: run 11 is still in progress
                While a run is still going its logs may not be there yet, so ask again once it is complete.
                """);
    }
}
