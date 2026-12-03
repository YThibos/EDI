package io.github.ythibos.edi.domain.delivery;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record DeliveryNote(List<String> stepsAfterLanding, String landingOrder, boolean hasTheSectionAfterLanding,
        List<String> linesOutsideTheStepsFormat) {

    public static final String AFTER_THE_MERGE_HEADING = "After the merge";
    public static final String NO_STEPS_LINE = "Nothing.";
    public static final DeliveryNote BLANK = new DeliveryNote(List.of(), null, false, List.of());

    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s(.*)$");
    private static final Pattern NUMBERED_ITEM = Pattern.compile("^\\s{0,3}\\d{1,3}[.)]\\s(.*)$");
    private static final Pattern LIST_ITEM = Pattern.compile("^\\s{0,3}(?:[-*+]|\\d{1,3}[.)])\\s(.*)$");
    private static final Pattern FENCE = Pattern.compile("^\\s*(?:```|~~~).*$");
    private static final Pattern WORKED_LINE_START = Pattern.compile("^worked:\\s");
    private static final String WORKED_ARROW = "->";
    private static final Set<String> STEPS_HEADINGS = Set.of(AFTER_THE_MERGE_HEADING.toLowerCase(Locale.ROOT), "steps that remain after the merge");
    private static final String ORDER_HEADING = "merge order";

    public DeliveryNote {
        stepsAfterLanding = List.copyOf(stepsAfterLanding);
        linesOutsideTheStepsFormat = List.copyOf(linesOutsideTheStepsFormat);
        landingOrder = landingOrder == null || landingOrder.isBlank() ? null : landingOrder.strip();
    }

    public static DeliveryNote of(String markdown) {
        List<Section> sections = sectionsOf(markdown.lines().toList());
        List<String> body = sectionHeaded(sections, title -> STEPS_HEADINGS.contains(title));
        List<String> content = body.stream().filter(line -> !line.isBlank()).toList();
        return new DeliveryNote(numberedStepsIn(content), landingOrderIn(sectionHeaded(sections, title -> title.contains(ORDER_HEADING))), !content.isEmpty(),
                linesOutsideTheStepsFormat(content));
    }

    public boolean statesTheStepsAfterLanding() {
        return hasTheSectionAfterLanding && linesOutsideTheStepsFormat.isEmpty();
    }

    private static List<String> linesOutsideTheStepsFormat(List<String> content) {
        if (content.size() == 1 && content.getFirst().strip().equals(NO_STEPS_LINE)) {
            return List.of();
        }
        List<String> outside = new ArrayList<>();
        boolean inAStep = false;
        for (String line : content) {
            boolean numbered = NUMBERED_ITEM.matcher(line).matches();
            if (!numbered && !(inAStep && continuesAnItem(line))) {
                outside.add(line.strip());
            }
            inAStep = numbered || inAStep && continuesAnItem(line);
        }
        return outside;
    }

    private static List<String> numberedStepsIn(List<String> body) {
        List<String> steps = new ArrayList<>();
        boolean inAStep = false;
        for (String line : body) {
            Matcher item = NUMBERED_ITEM.matcher(line);
            if (item.matches()) {
                steps.add(item.group(1).strip());
                inAStep = true;
            } else if (inAStep && continuesAnItem(line)) {
                steps.set(steps.size() - 1, steps.getLast() + " " + line.strip());
            } else {
                inAStep = false;
            }
        }
        return steps;
    }

    private static List<Section> sectionsOf(List<String> lines) {
        List<Section> sections = new ArrayList<>();
        Section current = null;
        boolean inAFence = false;
        for (String line : lines) {
            Matcher heading = HEADING.matcher(line);
            if (!inAFence && heading.matches()) {
                current = new Section(heading.group(2).toLowerCase(Locale.ROOT), heading.group(1).length(), new ArrayList<>());
                sections.add(current);
            } else if (current != null) {
                current.body().add(line);
            }
            inAFence ^= isAFence(line);
        }
        return sections;
    }

    private static boolean isAFence(String line) {
        return FENCE.matcher(line).matches();
    }

    private static List<String> sectionHeaded(List<Section> sections, Predicate<String> isTheTitle) {
        List<String> body = new ArrayList<>();
        int level = 0;
        for (Section section : sections) {
            if (level > 0 && section.level() <= level) {
                break;
            }
            if (level == 0 && isTheTitle.test(section.title().strip().toLowerCase(Locale.ROOT))) {
                level = section.level();
            }
            if (level > 0) {
                body.addAll(section.body());
            }
        }
        return body.stream().filter(line -> !isTheWorkedLine(line) && !isAFence(line)).toList();
    }

    private static boolean isTheWorkedLine(String line) {
        String stripped = line.strip();
        return WORKED_LINE_START.matcher(stripped).lookingAt() && stripped.contains(WORKED_ARROW);
    }

    private static List<String> stepsIn(List<String> body) {
        List<String> steps = new ArrayList<>();
        boolean inAnItem = false;
        for (String line : body) {
            Matcher item = LIST_ITEM.matcher(line);
            if (item.matches()) {
                steps.add(item.group(1).strip());
                inAnItem = true;
            } else if (inAnItem && continuesAnItem(line)) {
                steps.set(steps.size() - 1, steps.getLast() + " " + line.strip());
            } else {
                inAnItem = false;
                if (!line.isBlank()) {
                    steps.add(line.strip());
                }
            }
        }
        return steps;
    }

    private static boolean continuesAnItem(String line) {
        return !line.isBlank() && Character.isWhitespace(line.charAt(0));
    }

    private static String landingOrderIn(List<String> body) {
        return String.join(" ", stepsIn(body));
    }

    private record Section(String title, int level, List<String> body) {
    }
}
