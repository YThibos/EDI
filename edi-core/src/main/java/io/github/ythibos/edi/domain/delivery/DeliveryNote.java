package io.github.ythibos.edi.domain.delivery;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

public record DeliveryNote(List<WrittenStep> stepsAfterLanding, List<String> goodToKnow, String landingOrder, boolean hasTheSectionAfterLanding,
        List<String> linesOutsideTheStepsFormat, List<String> headingAnchors, String anchorOfTheSteps) {

    public static final String AFTER_THE_MERGE_HEADING = "After the merge";
    public static final String GOOD_TO_KNOW_HEADING = "Good to know after the merge";
    public static final String NO_STEPS_LINE = "Nothing.";
    public static final DeliveryNote BLANK = new DeliveryNote(List.of(), List.of(), null, false, List.of(), List.of(), null);

    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s(.*)$");
    private static final Pattern CLOSING_HASHES = Pattern.compile("(?:^|\\s+)#+\\s*$");
    private static final Pattern INLINE_MARKUP = Pattern.compile(
            "(?<!`)(`+)(?!`)(.+?)(?<!`)\\1(?!`)|!?\\[([^\\]]*)\\]\\([^)]*\\)|(?<![\\p{L}\\p{N}])_+|_+(?![\\p{L}\\p{N}])");
    private static final Pattern LIST_ITEM = Pattern.compile("^\\s{0,3}(?:[-*+]|\\d{1,3}[.)])\\s(.*)$");
    private static final Pattern WORKED_LINE_START = Pattern.compile("^worked:\\s");
    private static final String WORKED_ARROW = "->";
    private static final Set<String> STEPS_HEADINGS = Set.of(AFTER_THE_MERGE_HEADING.toLowerCase(Locale.ROOT), "steps that remain after the merge");
    private static final String GOOD_TO_KNOW_TITLE = GOOD_TO_KNOW_HEADING.toLowerCase(Locale.ROOT);
    private static final String ORDER_HEADING = "merge order";

    public DeliveryNote {
        stepsAfterLanding = List.copyOf(stepsAfterLanding);
        goodToKnow = List.copyOf(goodToKnow);
        linesOutsideTheStepsFormat = List.copyOf(linesOutsideTheStepsFormat);
        headingAnchors = List.copyOf(headingAnchors);
        landingOrder = landingOrder == null || landingOrder.isBlank() ? null : landingOrder.strip();
    }

    public static DeliveryNote of(String markdown) {
        List<Section> sections = sectionsOf(markdown.lines().toList());
        List<String> content = sectionHeaded(sections, STEPS_HEADINGS::contains).stream().filter(line -> !line.isBlank()).toList();
        StepsSection steps = StepsSection.read(saysNothing(content) ? List.of() : content);
        List<String> anchors = anchorsOf(sections);
        return new DeliveryNote(steps.steps(), itemsIn(withoutFences(sectionHeaded(sections, GOOD_TO_KNOW_TITLE::equals))),
                landingOrderIn(withoutFences(sectionHeaded(sections, title -> title.contains(ORDER_HEADING)))), !content.isEmpty(), steps.linesOutsideTheFormat(),
                anchors, anchorOfTheSteps(sections, anchors));
    }

    public boolean statesTheStepsAfterLanding() {
        return hasTheSectionAfterLanding && linesOutsideTheStepsFormat.isEmpty();
    }

    private static List<Section> sectionsOf(List<String> lines) {
        List<Section> sections = new ArrayList<>();
        Section current = null;
        CodeFence fence = new CodeFence();
        for (String line : lines) {
            Matcher heading = HEADING.matcher(line);
            if (fence.read(line) == CodeFence.Line.TEXT && heading.matches()) {
                current = new Section(textOf(heading.group(2)).strip().toLowerCase(Locale.ROOT), heading.group(1).length(), new ArrayList<>());
                sections.add(current);
            } else if (current != null) {
                current.body().add(line);
            }
        }
        return sections;
    }

    private static String textOf(String heading) {
        return withoutInlineMarkup(CLOSING_HASHES.matcher(heading).replaceFirst(""));
    }

    private static String withoutInlineMarkup(String text) {
        return INLINE_MARKUP.matcher(text).replaceAll(markup -> Matcher.quoteReplacement(textOfTheMarkup(markup)));
    }

    private static String textOfTheMarkup(MatchResult markup) {
        if (markup.group(2) != null) {
            return markup.group(2);
        }
        return markup.group(3) != null ? withoutInlineMarkup(markup.group(3)) : "";
    }

    private static List<String> sectionHeaded(List<Section> sections, Predicate<String> isTheTitle) {
        List<String> body = new ArrayList<>();
        int level = 0;
        for (Section section : sections) {
            if (level > 0 && section.level() <= level) {
                break;
            }
            if (level == 0 && isTheTitle.test(section.title())) {
                level = section.level();
            }
            if (level > 0) {
                body.addAll(section.body());
            }
        }
        return body.stream().filter(line -> !isTheWorkedLine(line)).toList();
    }

    private static boolean isTheWorkedLine(String line) {
        String stripped = line.strip();
        return WORKED_LINE_START.matcher(stripped).lookingAt() && stripped.contains(WORKED_ARROW);
    }

    private static boolean saysNothing(List<String> content) {
        return content.size() == 1 && content.getFirst().strip().equals(NO_STEPS_LINE);
    }

    private static List<String> withoutFences(List<String> body) {
        return body.stream().filter(line -> !CodeFence.isAFence(line)).toList();
    }

    private static List<String> itemsIn(List<String> body) {
        List<String> items = new ArrayList<>();
        boolean inAnItem = false;
        for (String line : body) {
            Matcher item = LIST_ITEM.matcher(line);
            if (item.matches()) {
                items.add(item.group(1).strip());
                inAnItem = true;
            } else if (inAnItem && continuesAnItem(line)) {
                items.set(items.size() - 1, items.getLast() + " " + line.strip());
            } else {
                inAnItem = false;
                if (!line.isBlank()) {
                    items.add(line.strip());
                }
            }
        }
        return items;
    }

    private static boolean continuesAnItem(String line) {
        return !line.isBlank() && Character.isWhitespace(line.charAt(0));
    }

    private static String landingOrderIn(List<String> body) {
        return String.join(" ", itemsIn(body));
    }

    private static List<String> anchorsOf(List<Section> sections) {
        HeadingAnchors anchors = new HeadingAnchors();
        return sections.stream().map(section -> anchors.anchorOfTheNext(section.title())).toList();
    }

    private static String anchorOfTheSteps(List<Section> sections, List<String> anchors) {
        return IntStream.range(0, sections.size()).filter(index -> STEPS_HEADINGS.contains(sections.get(index).title())).mapToObj(anchors::get).findFirst()
                .orElse(null);
    }

    private record Section(String title, int level, List<String> body) {
    }
}
