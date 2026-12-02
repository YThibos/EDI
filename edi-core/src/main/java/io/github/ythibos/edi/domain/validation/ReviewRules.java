package io.github.ythibos.edi.domain.validation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

public record ReviewRules(String commit, List<Section> sections) {

    public static final String FILE = ".edi/review.md";
    public static final ReviewRules NONE = new ReviewRules(null, List.of());

    private static final String SECTION_HEADING = "## ";
    private static final String EVERYWHERE = "Everywhere";

    public ReviewRules {
        commit = commit == null || commit.isBlank() ? null : commit.strip();
        sections = List.copyOf(sections);
    }

    public static ReviewRules read(String text, String commit) {
        List<Section> sections = new ArrayList<>();
        String heading = null;
        StringBuilder rules = new StringBuilder();
        for (String line : text.split("\n", -1)) {
            if (line.startsWith(SECTION_HEADING)) {
                addSection(sections, heading, rules);
                heading = line.substring(SECTION_HEADING.length()).strip();
                rules.setLength(0);
            } else if (heading != null) {
                rules.append(line).append('\n');
            }
        }
        addSection(sections, heading, rules);
        return new ReviewRules(commit, sections);
    }

    public List<Section> applyingTo(List<String> changedPaths) {
        return sections.stream().filter(section -> section.appliesToAnyOf(changedPaths)).toList();
    }

    private static void addSection(List<Section> sections, String heading, StringBuilder rules) {
        if (heading != null && !rules.toString().isBlank()) {
            sections.add(new Section(heading, rules.toString().strip()));
        }
    }

    public record Section(String heading, String rules) {

        public boolean appliesToEverything() {
            return heading.equals(EVERYWHERE);
        }

        public boolean appliesToAnyOf(List<String> paths) {
            return appliesToEverything() || paths.stream().anyMatch(path -> scopes().stream().anyMatch(scope -> scope.matcher(path).matches()));
        }

        private List<Pattern> scopes() {
            return Arrays.stream(heading.split(",")).map(String::strip).map(scope -> scope.replace("`", "")).filter(scope -> !scope.isEmpty())
                    .map(Section::pathPattern).toList();
        }

        private static Pattern pathPattern(String glob) {
            StringBuilder pattern = new StringBuilder();
            for (int index = 0; index < glob.length(); index++) {
                char next = glob.charAt(index);
                if (glob.startsWith("**/", index)) {
                    pattern.append("(?:.*/)?");
                    index += 2;
                } else if (glob.startsWith("**", index)) {
                    pattern.append(".*");
                    index++;
                } else if (next == '*') {
                    pattern.append("[^/]*");
                } else if (next == '?') {
                    pattern.append("[^/]");
                } else {
                    pattern.append(Pattern.quote(String.valueOf(next)));
                }
            }
            return Pattern.compile(pattern.toString());
        }
    }
}
