package io.github.ythibos.edi.domain.task;

public record ReasonToRetire(String words, boolean promotionOwed) {

    public static final ReasonToRetire REPORT_DELIVERY_ACCEPTED = because("its report delivery is accepted");

    public static ReasonToRetire because(String words) {
        return new ReasonToRetire(words, false);
    }

    public static ReasonToRetire owingItsPromotion(String words) {
        return new ReasonToRetire(words, true);
    }
}
