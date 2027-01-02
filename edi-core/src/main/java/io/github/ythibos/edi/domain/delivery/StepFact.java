package io.github.ythibos.edi.domain.delivery;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.ythibos.edi.domain.task.TaskId;

public sealed interface StepFact {

    String MARKER = "Met once:";
    String FORMS = "`installed <task>`, when the installed build holds the change of EDI that task merged; `story <task>`, when that task's story was pushed to the"
            + " tracker; `merged <the request's full URL>`, when a request of a registered project is merged into its base; or `setting <file> <key> = <value>`,"
            + " when " + ConfigurationFileName.NAMES + " in the `config` directory holds that value, the key written as in `walkThrough.mostStops`";

    Pattern KIND_AND_SUBJECT = Pattern.compile("(?<kind>installed|story|merged|setting)\\s++(?<subject>\\S.*)");

    static Optional<StepFact> written(String words) {
        Matcher fact = KIND_AND_SUBJECT.matcher(words.strip());
        return fact.matches() ? about(fact.group("kind"), fact.group("subject")) : Optional.empty();
    }

    private static Optional<StepFact> about(String kind, String subject) {
        return switch (kind) {
            case "installed" -> taskNamed(subject).map(InstalledChange::new);
            case "story" -> taskNamed(subject).map(PushedStory::new);
            case "merged" -> MergedRequest.at(subject);
            case "setting" -> ConfiguredSetting.written(subject);
            default -> Optional.empty();
        };
    }

    private static Optional<TaskId> taskNamed(String subject) {
        return Optional.of(subject).filter(TaskId::isWritten).map(TaskId::new);
    }

    record InstalledChange(TaskId task) implements StepFact {
    }

    record PushedStory(TaskId task) implements StepFact {
    }

    record MergedRequest(String url) implements StepFact {

        private static final Pattern WEB_ADDRESS = Pattern.compile("https://\\S+");

        private static Optional<StepFact> at(String url) {
            return WEB_ADDRESS.matcher(url).matches() ? Optional.of(new MergedRequest(url)) : Optional.empty();
        }
    }

    record ConfiguredSetting(ConfigurationFileName file, String key, String value) implements StepFact {

        private static final Pattern SETTING = Pattern.compile("(?<file>\\S++)\\s++(?<key>[\\w-]++(?:\\.[\\w-]++)*+)\\s*+=\\s*+(?<value>\\S.*)");

        private static Optional<StepFact> written(String words) {
            Matcher setting = SETTING.matcher(words);
            return setting.matches()
                    ? ConfigurationFileName.named(setting.group("file").toLowerCase(Locale.ROOT))
                            .map(file -> new ConfiguredSetting(file, setting.group("key"), setting.group("value").strip()))
                    : Optional.empty();
        }
    }
}
