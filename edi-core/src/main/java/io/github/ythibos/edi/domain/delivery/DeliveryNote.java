package io.github.ythibos.edi.domain.delivery;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record DeliveryNote(List<WrittenStep> stepsAfterLanding, List<String> goodToKnow, List<String> provenBeforeLanding, String landingOrder,
        boolean hasTheSectionAfterLanding, List<String> linesOutsideTheStepsFormat, List<String> headingAnchors, String anchorOfTheSteps,
        AdditionsStatement additions, StopsLeftOut stopsLeftOut, CriteriaAccount criteriaAccount) {

    public static final String AFTER_THE_MERGE_HEADING = "After the merge";
    public static final String GOOD_TO_KNOW_HEADING = "Good to know after the merge";
    public static final String PROVEN_HEADING = "Proven before the merge";
    public static final String NO_STEPS_LINE = "Nothing.";
    public static final DeliveryNote BLANK = new DeliveryNote(List.of(), List.of(), List.of(), null, false, List.of(), List.of(), null,
            AdditionsStatement.UNWRITTEN, StopsLeftOut.NONE, CriteriaAccount.UNWRITTEN);

    static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s(.*)$");
    private static final Pattern LIST_ITEM = Pattern.compile("^\\s{0,3}(?:[-*+]|\\d{1,3}[.)])\\s(.*)$");
    private static final Pattern WORKED_LINE_START = Pattern.compile("^worked:\\s");
    private static final String WORKED_ARROW = "->";
    private static final Set<String> STEPS_HEADINGS = Set.of(AFTER_THE_MERGE_HEADING.toLowerCase(Locale.ROOT), "steps that remain after the merge");
    private static final String GOOD_TO_KNOW_TITLE = GOOD_TO_KNOW_HEADING.toLowerCase(Locale.ROOT);
    private static final String PROVEN_TITLE = PROVEN_HEADING.toLowerCase(Locale.ROOT);
    private static final String ORDER_HEADING = "merge order";
    private static final String ADDITIONS_TITLE = AdditionsStatement.HEADING.toLowerCase(Locale.ROOT);
    private static final String STOPS_LEFT_OUT_TITLE = StopsLeftOut.HEADING.toLowerCase(Locale.ROOT);
    private static final String CRITERIA_TITLE = CriteriaAccount.HEADING.toLowerCase(Locale.ROOT);

    public DeliveryNote {
        stepsAfterLanding = List.copyOf(stepsAfterLanding);
        goodToKnow = List.copyOf(goodToKnow);
        provenBeforeLanding = List.copyOf(provenBeforeLanding);
        linesOutsideTheStepsFormat = List.copyOf(linesOutsideTheStepsFormat);
        headingAnchors = List.copyOf(headingAnchors);
        landingOrder = landingOrder == null || landingOrder.isBlank() ? null : landingOrder.strip();
    }

    public static DeliveryNote of(String markdown, List<NoteHeading> headings) {
        List<Section> sections = sectionsOf(markdown.lines().toList());
        List<String> content = sectionHeaded(sections, STEPS_HEADINGS::contains).stream().filter(line -> !line.isBlank()).toList();
        StepsSection steps = StepsSection.read(saysNothing(content) ? List.of() : content);
        return new DeliveryNote(steps.steps(), itemsIn(withoutFences(sectionHeaded(sections, GOOD_TO_KNOW_TITLE::equals))),
                provenIn(sectionHeaded(sections, PROVEN_TITLE::equals)),
                landingOrderIn(withoutFences(sectionHeaded(sections, title -> title.contains(ORDER_HEADING)))), !content.isEmpty(),
                steps.linesOutsideTheFormat(), anchorsOf(headings), anchorOfTheSteps(headings), additionsIn(sections),
                StopsLeftOut.in(withoutFences(sectionHeaded(sections, STOPS_LEFT_OUT_TITLE::equals))),
                CriteriaAccount.in(withoutFences(sectionHeaded(sections, CRITERIA_TITLE::equals))));
    }

    public static String asAProjectsReadersSeeIt(String markdown) {
        return NoteAsItsReadersSeeIt.of(markdown.lines().toList());
    }

    public List<WrittenStep> stepsForTheCaptain() {
        return stepsAfterLanding.stream().filter(step -> step.kind() != StepKind.CHECK).toList();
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
                current = new Section(heading.group(2).strip().toLowerCase(Locale.ROOT), heading.group(1).length(), new ArrayList<>());
                sections.add(current);
            } else if (current != null) {
                current.body().add(line);
            }
        }
        return sections;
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

    private static List<String> provenIn(List<String> body) {
        List<String> content = body.stream().filter(line -> !line.isBlank()).toList();
        return saysNothing(content) ? List.of() : itemsIn(withoutFences(content));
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

    private static List<String> anchorsOf(List<NoteHeading> headings) {
        return headings.stream().map(NoteHeading::anchor).toList();
    }

    private static String anchorOfTheSteps(List<NoteHeading> headings) {
        return headings.stream().filter(DeliveryNote::headsTheSteps).map(NoteHeading::anchor).findFirst().orElse(null);
    }

    private static boolean headsTheSteps(NoteHeading heading) {
        return STEPS_HEADINGS.contains(heading.text().strip().toLowerCase(Locale.ROOT));
    }

    private static AdditionsStatement additionsIn(List<Section> sections) {
        boolean written = sections.stream().anyMatch(section -> section.title().equals(ADDITIONS_TITLE));
        return written ? AdditionsStatement.written(sectionHeaded(sections, ADDITIONS_TITLE::equals)) : AdditionsStatement.UNWRITTEN;
    }

    private record Section(String title, int level, List<String> body) {
    }
}
