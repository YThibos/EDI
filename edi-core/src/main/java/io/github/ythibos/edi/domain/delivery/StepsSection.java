package io.github.ythibos.edi.domain.delivery;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class StepsSection {

    private static final Pattern NUMBERED_STEP = Pattern.compile("^(\\s{0,3})\\d{1,3}[.)]\\s(.*)$");
    private static final Pattern LIST_ITEM = Pattern.compile("^(\\s*)(?:[-*+]|\\d{1,3}[.)])\\s(.*)$");

    private final List<StepInWriting> steps = new ArrayList<>();
    private final List<String> linesOutsideTheFormat = new ArrayList<>();
    private final CodeFence fence = new CodeFence();
    private boolean inAStep;
    private int stepIndentation;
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
        switch (fence.read(line)) {
            case OPENS_A_FENCE -> openTheCodeUnderTheStep(line);
            case CLOSES_THE_FENCE -> endTheCodeUnderTheStep();
            case CODE -> readTheCode(line);
            case TEXT -> readAfterTheCode(line);
        }
    }

    private void openTheCodeUnderTheStep(String fenceLine) {
        if (inAStep && isUnderTheStep(CodeFence.indentationOf(fenceLine))) {
            codeUnderTheStep = new ArrayList<>();
        }
    }

    private void endTheCodeUnderTheStep() {
        if (codeUnderTheStep != null) {
            foldTheCodeIntoTheStep();
            codeUnderTheStep = null;
        }
    }

    private void foldTheCodeIntoTheStep() {
        if (!codeUnderTheStep.isEmpty()) {
            steps.getLast().continueWith(CodeSpans.around(String.join(" ", codeUnderTheStep)));
        }
    }

    private void readTheCode(String line) {
        if (codeUnderTheStep == null) {
            readOutsideACodeBlock(line);
        } else if (!line.isBlank()) {
            codeUnderTheStep.add(line.strip());
        }
    }

    private void readAfterTheCode(String line) {
        endTheCodeUnderTheStep();
        readOutsideACodeBlock(line);
    }

    private void readOutsideACodeBlock(String line) {
        Matcher item = LIST_ITEM.matcher(line);
        Matcher step = NUMBERED_STEP.matcher(line);
        if (inAStep && item.matches() && isUnderTheStep(item.group(1).length())) {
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

    private boolean isUnderTheStep(int indentation) {
        return indentation > stepIndentation;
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
