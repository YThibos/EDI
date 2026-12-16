package io.github.ythibos.edi.domain.delivery;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class StepsSection {

    private static final Pattern NUMBERED_STEP = Pattern.compile("^(\\s{0,3})\\d{1,3}[.)]\\s(.*)$");
    private static final Pattern LIST_ITEM = Pattern.compile("^(\\s*)(?:[-*+]|\\d{1,3}[.)])\\s(.*)$");
    private static final Pattern FENCE = Pattern.compile("^(\\s*)(?:```|~~~).*$");

    private final List<StepInWriting> steps = new ArrayList<>();
    private final List<String> linesOutsideTheFormat = new ArrayList<>();
    private boolean inAStep;
    private int stepIndentation;
    private boolean inAFence;
    private List<String> codeUnderTheStep;

    private StepsSection() {
    }

    static StepsSection read(List<String> content) {
        StepsSection section = new StepsSection();
        content.forEach(section::read);
        section.endTheCodeUnderTheStep();
        return section;
    }

    List<WrittenStep> steps() {
        return steps.stream().map(StepInWriting::written).toList();
    }

    List<String> linesOutsideTheFormat() {
        return List.copyOf(linesOutsideTheFormat);
    }

    private void read(String line) {
        Matcher fence = FENCE.matcher(line);
        if (fence.matches()) {
            passTheFence(fence);
        } else if (codeUnderTheStep != null && !leavesTheStep(line)) {
            collectTheCode(line);
        } else {
            endTheCodeUnderTheStep();
            readOutsideACodeBlock(line);
        }
    }

    private void passTheFence(Matcher fence) {
        if (inAFence) {
            closeTheFence();
        } else {
            openTheFence(fence);
        }
    }

    private void closeTheFence() {
        inAFence = false;
        endTheCodeUnderTheStep();
    }

    private void endTheCodeUnderTheStep() {
        if (codeUnderTheStep != null) {
            inAFence = false;
            foldTheCodeIntoTheStep();
            codeUnderTheStep = null;
        }
    }

    private void foldTheCodeIntoTheStep() {
        if (!codeUnderTheStep.isEmpty()) {
            steps.getLast().continueWith(CodeSpans.around(String.join(" ", codeUnderTheStep)));
        }
    }

    private void openTheFence(Matcher fence) {
        inAFence = true;
        if (inAStep && isUnderTheStep(fence)) {
            codeUnderTheStep = new ArrayList<>();
        }
    }

    private boolean leavesTheStep(String line) {
        return !line.isBlank() && indentationOf(line) <= stepIndentation;
    }

    private void collectTheCode(String line) {
        if (!line.isBlank()) {
            codeUnderTheStep.add(line.strip());
        }
    }

    private void readOutsideACodeBlock(String line) {
        Matcher item = LIST_ITEM.matcher(line);
        Matcher step = NUMBERED_STEP.matcher(line);
        if (inAStep && item.matches() && isUnderTheStep(item)) {
            steps.getLast().addToItsChecklist(item.group(2).strip());
        } else if (step.matches()) {
            steps.add(new StepInWriting(step.group(2).strip()));
            stepIndentation = step.group(1).length();
            inAStep = true;
        } else if (inAStep && isIndented(line)) {
            steps.getLast().continueWith(line.strip());
        } else {
            linesOutsideTheFormat.add(line.strip());
            inAStep = false;
        }
    }

    private boolean isUnderTheStep(Matcher indented) {
        return indented.group(1).length() > stepIndentation;
    }

    private static int indentationOf(String line) {
        return line.length() - line.stripLeading().length();
    }

    private static boolean isIndented(String line) {
        return !line.isBlank() && Character.isWhitespace(line.charAt(0));
    }

    private static final class StepInWriting {

        private String text;
        private final List<String> checklist = new ArrayList<>();

        private StepInWriting(String text) {
            this.text = text;
        }

        private void addToItsChecklist(String item) {
            checklist.add(item);
        }

        private void continueWith(String line) {
            if (checklist.isEmpty()) {
                text = text + " " + line;
            } else {
                checklist.set(checklist.size() - 1, checklist.getLast() + " " + line);
            }
        }

        private WrittenStep written() {
            return WrittenStep.of(text, checklist);
        }
    }
}
