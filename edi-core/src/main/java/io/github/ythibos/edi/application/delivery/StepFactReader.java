package io.github.ythibos.edi.application.delivery;

import java.util.Collection;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.EdiConfiguration;
import io.github.ythibos.edi.adapter.registry.ProjectEntry;
import io.github.ythibos.edi.adapter.registry.ProjectRegistry;
import io.github.ythibos.edi.adapter.store.DeliveryStore;
import io.github.ythibos.edi.adapter.store.TaskStore;
import io.github.ythibos.edi.application.tracker.PushStory;
import io.github.ythibos.edi.application.update.UpdateWorthQuery;
import io.github.ythibos.edi.domain.delivery.Delivery;
import io.github.ythibos.edi.domain.delivery.FactReading;
import io.github.ythibos.edi.domain.delivery.FactReading.Met;
import io.github.ythibos.edi.domain.delivery.FactReading.NotYet;
import io.github.ythibos.edi.domain.delivery.FactReading.Unreadable;
import io.github.ythibos.edi.domain.delivery.FactReadings;
import io.github.ythibos.edi.domain.delivery.MergeRequestAddress;
import io.github.ythibos.edi.domain.delivery.MergeRequestView;
import io.github.ythibos.edi.domain.delivery.RegisteredForge;
import io.github.ythibos.edi.domain.delivery.StepFact;
import io.github.ythibos.edi.domain.delivery.StepFact.ConfiguredSetting;
import io.github.ythibos.edi.domain.delivery.StepFact.InstalledChange;
import io.github.ythibos.edi.domain.delivery.StepFact.MergedRequest;
import io.github.ythibos.edi.domain.delivery.StepFact.PushedStory;
import io.github.ythibos.edi.domain.delivery.WrittenStep;
import io.github.ythibos.edi.domain.task.BaseBranch;
import io.github.ythibos.edi.domain.task.TaskId;
import io.github.ythibos.edi.domain.tracker.StoryPush.Pushed;

@Component
public class StepFactReader {

    private final UpdateWorthQuery updates;
    private final PushStory stories;
    private final TaskStore tasks;
    private final DeliveryStore deliveries;
    private final ProjectRegistry registry;
    private final Forges forges;
    private final EdiConfiguration configuration;

    public StepFactReader(UpdateWorthQuery updates, PushStory stories, TaskStore tasks, DeliveryStore deliveries, ProjectRegistry registry, Forges forges,
            EdiConfiguration configuration) {
        this.updates = updates;
        this.stories = stories;
        this.tasks = tasks;
        this.deliveries = deliveries;
        this.registry = registry;
        this.forges = forges;
        this.configuration = configuration;
    }

    public FactReadings readingsOf(Collection<WrittenStep> steps) {
        return FactReadings.of(steps, this::readingOf);
    }

    private FactReading readingOf(String fact) {
        return StepFact.written(fact).map(this::readOrSaidWhyNot).orElseGet(() -> new Unreadable("it is not on the closed list of facts"));
    }

    private FactReading readOrSaidWhyNot(StepFact fact) {
        try {
            return read(fact);
        } catch (RuntimeException unreadable) {
            return new Unreadable(Objects.requireNonNullElse(unreadable.getMessage(), "reading it failed without a reason"));
        }
    }

    private FactReading read(StepFact fact) {
        return switch (fact) {
            case InstalledChange(TaskId task) -> updates.installReadingOf(task);
            case PushedStory(TaskId task) -> storyReadingOf(task);
            case MergedRequest(String url) -> requestReadingOf(url);
            case ConfiguredSetting setting -> settingReadingOf(setting);
        };
    }

    private FactReading storyReadingOf(TaskId task) {
        return stories.outcomeOf(tasks.get(task).id()).filter(Pushed.class::isInstance).map(Pushed.class::cast)
                .<FactReading>map(pushed -> new Met("the story of " + pushed.key() + " was pushed to the tracker from " + pushed.file()))
                .orElseGet(NotYet::new);
    }

    private FactReading requestReadingOf(String url) {
        return deliveries.at(url).filter(Delivery::isLanded).isPresent()
                ? mergedIntoItsBase(url)
                : projectHolding(url).map(project -> readingOnTheForgeOf(url, project))
                        .orElseGet(() -> new Unreadable(url + " is a request of no registered project."));
    }

    private static FactReading mergedIntoItsBase(String url) {
        return new Met("the forge shows " + url + " merged into its base");
    }

    private Optional<ProjectEntry> projectHolding(String url) {
        return registry.entries().stream().filter(project -> project.forge() != null && project.forge().repository().holds(url)).findFirst();
    }

    private FactReading readingOnTheForgeOf(String url, ProjectEntry project) {
        RegisteredForge forge = project.requireForge();
        MergeRequestView request = forges.serving(forge).view(forge, MergeRequestAddress.parse(url, forge.repository()));
        return request.isMergedIntoTheBase(baseOf(url, project)) ? mergedIntoItsBase(url) : new NotYet();
    }

    private BaseBranch baseOf(String url, ProjectEntry project) {
        return deliveries.at(url).map(delivery -> tasks.get(delivery.task()).intake().base()).orElseGet(project::requireBase);
    }

    private FactReading settingReadingOf(ConfiguredSetting setting) {
        return configuration.valueAt(setting.file(), setting.key()).filter(setting.value()::equals)
                .<FactReading>map(value -> new Met(setting.file().written() + " in the config directory holds " + setting.key() + " = " + value))
                .orElseGet(NotYet::new);
    }
}
