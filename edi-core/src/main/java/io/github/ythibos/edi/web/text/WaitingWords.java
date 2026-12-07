package io.github.ythibos.edi.web.text;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.ythibos.edi.application.fleet.ChangingRequest;
import io.github.ythibos.edi.application.fleet.FinishingTask;
import io.github.ythibos.edi.application.fleet.OngoingTask;
import io.github.ythibos.edi.domain.board.Board;
import io.github.ythibos.edi.domain.call.CallKey;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.status.WorkerWords;

public final class WaitingWords {

    private static final int FEW_WORDS = 12;
    private static final long MINUTES_IN_AN_HOUR = 60;

    private WaitingWords() {
    }

    public static String board(String task, int questions, String link) {
        return "Board for " + task + ": " + waiting(questions) + " at " + link;
    }

    public static String settledBoard(Board board) {
        return board.isListening() ? "round answered" : "the board ended";
    }

    public static String review(String task, String address, String stackedOn, int stepsAfterLanding) {
        return "Ready for your review: " + task + " - " + address + targeting(stackedOn) + stepsFollowing(stepsAfterLanding);
    }

    public static String stepAfterLanding(String task, int number, String text, CallKey call) {
        return "Yours after the merge: " + task + " - step " + number + ": " + text + " (" + call + ")";
    }

    private static String stepsFollowing(int steps) {
        if (steps == 0) {
            return "";
        }
        return steps == 1 ? " (1 step follows the merge)" : " (" + steps + " steps follow the merge)";
    }

    public static String changing(String why, Optional<ChangingRequest> comingBack) {
        return comingBack.map(request -> comingBack(request.delivery().address().url(), why, request.delivery().stackedOn())).orElse(changing(why));
    }

    private static String comingBack(String address, String why, String stackedOn) {
        return changing(why) + " - " + address + targeting(stackedOn);
    }

    private static String changing(String why) {
        return "changing, back to you when it is ready (" + why + ")";
    }

    public static String finishing(String title, FinishingTask finishing) {
        return Stream.concat(Stream.of(title + " - " + finishing.standing().word()), detailsOf(finishing).stream()).collect(Collectors.joining(": "));
    }

    public static List<String> detailsOf(FinishingTask finishing) {
        return Stream.of(offTheBase(finishing), finishing.whatHasNotLanded()).flatMap(Optional::stream).toList();
    }

    public static Optional<String> offTheBase(FinishingTask finishing) {
        return finishing.requestMergedElsewhere().map(WaitingWords::mergedElsewhere);
    }

    public static String ongoing(String title, OngoingTask ongoing) {
        return offTheBase(ongoing).map(note -> title + ": " + note).orElse(title);
    }

    public static String doing(String activity, OngoingTask ongoing) {
        return offTheBase(ongoing).map(note -> activity + " - " + note).orElse(activity);
    }

    private static Optional<String> offTheBase(OngoingTask ongoing) {
        return ongoing.stackedRequest().map(WaitingWords::noteOn);
    }

    public static String target(String stackedOn) {
        return "targets " + stackedOn + ", not the base: merging it does not land the work";
    }

    private static String targeting(String stackedOn) {
        return stackedOn == null ? "" : " (" + target(stackedOn) + ")";
    }

    private static String noteOn(Delivery stackedRequest) {
        return stackedRequest.isMerged() ? mergedElsewhere(stackedRequest) : target(stackedRequest.stackedOn());
    }

    private static String mergedElsewhere(Delivery stackedRequest) {
        return "its request merged into " + stackedRequest.stackedOn() + ", so the work did not land through its own request;"
                + " once " + stackedRequest.stackedOn() + " lands on the base and its worker is stopped, edi cleanup " + stackedRequest.task() + " retires it";
    }

    public static String changingAgain(String task, String address, String why, String stackedOn) {
        return "Hold the merge, changing again: " + task + " (" + why + ") - " + address + targeting(stackedOn);
    }

    public static String inTheRound(String closesAt) {
        return "waits in the console for your round at " + closesAt;
    }

    public static String workerQuestion(String task, String question, Duration waited) {
        return "Waiting on EDI: " + task + " - " + WorkerWords.quoted(inAFewWords(question)) + " - waiting " + forHowLong(waited);
    }

    public static String errorStopped(String task, Duration stoppedFor) {
        return "Failed, needs EDI: " + task + " - its worker stopped on an error and does nothing - stopped " + forHowLong(stoppedFor) + " ago";
    }

    private static String waiting(int questions) {
        return questions > 0 ? Words.quantity(questions, "question") + " waiting" : "waiting";
    }

    private static String inAFewWords(String question) {
        List<String> words = Arrays.asList(question.strip().split("\\s+"));
        return words.size() <= FEW_WORDS ? String.join(" ", words) : String.join(" ", words.subList(0, FEW_WORDS)) + " ...";
    }

    private static String forHowLong(Duration waited) {
        long minutes = Math.max(0, waited.toMinutes());
        if (minutes == 0) {
            return "under a minute";
        }
        if (minutes < MINUTES_IN_AN_HOUR) {
            return Words.quantity((int) minutes, "minute");
        }
        long hours = minutes / MINUTES_IN_AN_HOUR;
        long rest = minutes % MINUTES_IN_AN_HOUR;
        return Words.quantity((int) hours, "hour") + (rest == 0 ? "" : " " + Words.quantity((int) rest, "minute"));
    }
}
