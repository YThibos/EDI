package io.github.ythibos.edi.domain.authority;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public enum CaptainWordAct {
    PROMOTE("promote a scout to a ship", true),
    DROP("drop a task", true),
    DISCARD_WORK("discard work that has not landed", true),
    EFFORT_ABOVE_HIGH("run one task above high, the effort ceiling", false),
    SMALLER_MODEL("run one urgent task on a smaller model", false),
    TOUCH_A_SECRET("touch a secret", false),
    DELETE_UNLANDED_BRANCH("delete a branch that has not landed", false),
    STOP_RUNNING_WORKERS("stop the workers that are running", false),
    DO_IT_YOURSELF("do one task itself, without a worker", false);

    private static final Set<CaptainWordAct> RECORDED_FOR_THEMSELVES = EnumSet.of(EFFORT_ABOVE_HIGH, SMALLER_MODEL, DO_IT_YOURSELF);

    private final String sentence;
    private final boolean byAnOption;

    CaptainWordAct(String sentence, boolean byAnOption) {
        this.sentence = sentence;
        this.byAnOption = byAnOption;
    }

    public static CaptainWordAct authorisableByAnOption(String word) {
        return Arrays.stream(values())
                .filter(act -> act.byAnOption && act.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("A decision option authorises " + wordsOfTheActsAnOptionAuthorises() + ", not "
                        + word + "."));
    }

    public static CaptainWordAct recordableForAWord(String word) {
        return RECORDED_FOR_THEMSELVES.stream()
                .filter(act -> act.word().equals(word))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("The captain's word is recorded for " + wordsOf(RECORDED_FOR_THEMSELVES.stream())
                        + ", not " + word + "."));
    }

    public boolean mayBeSaidOnNoTask() {
        return this == DO_IT_YOURSELF;
    }

    public boolean mayBeSaidOnAPlan() {
        return this == EFFORT_ABOVE_HIGH;
    }

    public String subjects() {
        if (mayBeSaidOnAPlan()) {
            return "one task or on one plan";
        }
        return mayBeSaidOnNoTask() ? "one task or on none" : "one task";
    }

    public String sentence() {
        return sentence;
    }

    public String word() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static String wordsOfTheActsAnOptionAuthorises() {
        return wordsOf(Arrays.stream(values()).filter(act -> act.byAnOption));
    }

    private static String wordsOf(Stream<CaptainWordAct> acts) {
        return acts.map(CaptainWordAct::word).collect(Collectors.joining(", "));
    }
}
