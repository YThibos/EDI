package io.github.ythibos.edi.domain.delivery;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record CriteriaAccount(List<Line> lines) {

    public static final String HEADING = "Acceptance criteria";
    public static final String SHOWN_FORM = "<number>. <the test or the command that shows it>";
    public static final String NOT_MET_FORM = "<number>. Not met: <why>";
    public static final CriteriaAccount UNWRITTEN = new CriteriaAccount(List.of());

    private static final Pattern LINE = Pattern.compile("^(?:[-*+]\\s+)?(?<number>\\d{1,3})[.):]\\s+(?<account>\\S.*)$");

    public CriteriaAccount {
        lines = List.copyOf(lines);
    }

    static CriteriaAccount in(List<String> sectionBody) {
        List<Line> lines = new ArrayList<>();
        for (String text : CodeFence.outsideFences(sectionBody)) {
            Matcher line = LINE.matcher(text);
            if (line.matches()) {
                lines.add(new Line(Integer.parseInt(line.group("number")), line.group("account")));
            } else if (!lines.isEmpty() && !text.isBlank() && Character.isWhitespace(text.charAt(0))) {
                lines.add(lines.removeLast().continuedWith(text));
            }
        }
        return new CriteriaAccount(lines);
    }

    public List<Line> linesOn(int criterion) {
        return lines.stream().filter(line -> line.criterion() == criterion).toList();
    }

    public record Line(int criterion, String account) {

        private static final Pattern NOT_MET = Pattern.compile("^[^\\p{L}\\p{N}]*not\\s+met\\b(?<reason>.*)$", Pattern.CASE_INSENSITIVE);
        private static final Pattern SIGNS_BEFORE_THE_REASON = Pattern.compile("^[\\s:;,.*_`\"')\\]-]+");

        public Line {
            account = account.strip();
        }

        public boolean saysNotMet() {
            return NOT_MET.matcher(account).matches();
        }

        public String reasonNotMet() {
            Matcher notMet = NOT_MET.matcher(account);
            return notMet.matches() ? SIGNS_BEFORE_THE_REASON.matcher(notMet.group("reason")).replaceFirst("").strip() : "";
        }

        private Line continuedWith(String text) {
            return new Line(criterion, account + " " + text.strip());
        }
    }
}
