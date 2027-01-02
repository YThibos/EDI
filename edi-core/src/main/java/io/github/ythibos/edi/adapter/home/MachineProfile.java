package io.github.ythibos.edi.adapter.home;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import org.springframework.aot.hint.annotation.RegisterReflectionForBinding;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import io.github.ythibos.edi.EdiHome;
import io.github.ythibos.edi.adapter.home.TrackerSettings.Credentials;
import io.github.ythibos.edi.domain.bridge.BridgeMedium;
import io.github.ythibos.edi.domain.delivery.WalkThroughLimit;
import io.github.ythibos.edi.domain.dispatch.ModelId;
import io.github.ythibos.edi.domain.dispatch.ModelRoster;
import io.github.ythibos.edi.domain.dispatch.ModelRoster.AllowedModel;
import io.github.ythibos.edi.domain.exchange.InstanceName;
import io.github.ythibos.edi.domain.project.WorkKey;
import io.github.ythibos.edi.domain.speech.SpeechDevice;
import io.github.ythibos.edi.domain.speech.SpeechMachine;
import io.github.ythibos.edi.domain.speech.SpeechPlayer;
import io.github.ythibos.edi.domain.tracker.TrackerKind;
import io.github.ythibos.edi.domain.tracker.Workflow;
import io.github.ythibos.edi.domain.visor.Expression;
import io.github.ythibos.edi.domain.visor.ExpressionSettings;
import io.github.ythibos.edi.domain.worker.LoginName;
import io.github.ythibos.edi.domain.worker.PermissionMode;
import io.github.ythibos.edi.domain.worker.SupervisionRules;
import io.github.ythibos.edi.domain.worker.WorkerAccount;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

@Component
@RegisterReflectionForBinding({MachineProfile.ProfileDocument.class, MachineProfile.WorkersSection.class, MachineProfile.ModelEntry.class,
    MachineProfile.SupervisionSection.class, MachineProfile.TrackerSection.class, MachineProfile.CredentialsSection.class,
    MachineProfile.TimeSection.class, MachineProfile.MemorySection.class, MachineProfile.NotifySection.class,
    MachineProfile.PresenceSection.class, MachineProfile.ConsoleSection.class, MachineProfile.ClaudeSection.class, MachineProfile.LoginEntry.class,
    MachineProfile.SpeechSection.class, MachineProfile.ExchangeSection.class, MachineProfile.WalkThroughSection.class, MachineProfile.WindowsSection.class,
    MachineProfile.BridgeSection.class, MachineProfile.VisorSection.class})
public class MachineProfile {

    private static final ProfileDocument EMPTY = new ProfileDocument(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    private static final String OUTLOOK = "outlook";
    private static final int STARTUP_MEMORY_BUDGET_TOKENS = 18_000;
    private static final String UNNAMED = "this machine";

    private final Path file;
    private final YAMLMapper yaml = new YAMLMapper();
    private final YAMLMapper writer = ConfigurationYaml.writer();
    private final AtomicReference<ReadProfile> lastRead = new AtomicReference<>(ReadProfile.NONE);

    public MachineProfile(EdiHome home) {
        this.file = home.machineProfile();
    }

    public String name() {
        String machine = document().machine();
        return machine == null || machine.isBlank() ? UNNAMED : machine.strip();
    }

    public WorkerSettings workers() {
        WorkersSection workers = Objects.requireNonNullElse(document().workers(), WorkersSection.NONE);
        try {
            return new WorkerSettings(roster(workers), disallowedTools(workers), permissionMode(workers));
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    public Optional<WorkerAccount> workerAccount() {
        WorkersSection workers = Objects.requireNonNullElse(document().workers(), WorkersSection.NONE);
        try {
            return Optional.ofNullable(workers.user()).map(String::strip).map(WorkerAccount::new);
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    public Optional<Path> workersDirectory() {
        WorkersSection workers = Objects.requireNonNullElse(document().workers(), WorkersSection.NONE);
        return Optional.ofNullable(workers.directory()).map(String::strip).filter(written -> !written.isEmpty()).map(this::absoluteWorkersDirectory);
    }

    public ClaudeLogins claudeLogins() {
        ClaudeSection claude = Objects.requireNonNullElse(document().claude(), ClaudeSection.NONE);
        try {
            return new ClaudeLogins(configDirectoriesOf(claude));
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    public SupervisionRules supervision() {
        SupervisionSection supervision = Objects.requireNonNullElse(document().supervision(), SupervisionSection.NONE);
        try {
            return new SupervisionRules(
                    durationOf(supervision.staleAfter(), SupervisionRules.STALE_AFTER),
                    durationOf(supervision.pauseResurface(), SupervisionRules.PAUSE_RESURFACE),
                    SupervisionRules.BUSY_CEILING,
                    durationOf(supervision.questionReminder(), SupervisionRules.QUESTION_REMINDER),
                    durationOf(supervision.reviewerSilentAfter(), SupervisionRules.REVIEWER_SILENT_AFTER));
        } catch (DateTimeParseException invalid) {
            throw new InvalidConfiguration(file, "supervision holds \"" + invalid.getParsedString()
                    + "\", which is not a duration such as PT20M.");
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    public TrackerSettings tracker() {
        TrackerSection tracker = document().tracker();
        if (tracker == null) {
            return TrackerSettings.none();
        }
        try {
            return tracker.settings();
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    public TimeSettings time() {
        TimeSection time = document().time();
        return time == null ? TimeSettings.NONE : new TimeSettings(Boolean.TRUE.equals(time.fleetLedger()), Boolean.TRUE.equals(time.requireWorkedLine()));
    }

    public WindowsSide windowsSide() {
        ProfileDocument profile = document();
        boolean toasts = profile.notifications() != null && Boolean.TRUE.equals(profile.notifications().windowsToast());
        boolean outlook = profile.presence() != null && OUTLOOK.equals(profile.presence().calendar());
        return toasts || outlook ? new WindowsSide(toasts, outlook, powershellOf(profile)) : WindowsSide.NONE;
    }

    public int startupMemoryBudgetTokens() {
        MemorySection memory = document().memory();
        return memory == null || memory.startupBudgetTokens() == null ? STARTUP_MEMORY_BUDGET_TOKENS : memory.startupBudgetTokens();
    }

    public boolean opensTheSitrepAtSessionStart() {
        ConsoleSection console = document().console();
        return console == null || !Boolean.FALSE.equals(console.openSitrepAtSessionStart());
    }

    public Optional<String> wslDistribution() {
        return Optional.ofNullable(document().console()).map(ConsoleSection::wslDistribution).map(String::strip).filter(name -> !name.isEmpty());
    }

    public Optional<Path> bridgeMedium(BridgeMedium medium) {
        return Optional.ofNullable(document().bridge()).map(bridge -> bridge.fileNamedFor(medium)).map(String::strip).filter(written -> !written.isEmpty())
                .map(written -> bridgeFileOf(medium, written));
    }

    public ExpressionSettings expressions() {
        VisorSection visor = Objects.requireNonNullElse(document().visor(), VisorSection.NONE);
        try {
            return new ExpressionSettings(!Boolean.FALSE.equals(visor.expressions()), durationOf(visor.shownFor(), ExpressionSettings.SHOWN_FOR),
                    picturesOf(visor));
        } catch (DateTimeParseException invalid) {
            throw new InvalidConfiguration(file, "visor.shownFor holds \"" + invalid.getParsedString() + "\", which is not a duration such as PT10S.");
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    public SpeechDevice speechDevice() {
        SpeechSection speech = Objects.requireNonNullElse(document().speech(), SpeechSection.NONE);
        if (speech.device() == null) {
            return SpeechDevice.UNNAMED;
        }
        try {
            return SpeechDevice.named(speech.device().strip());
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    public SpeechMachine speechMachine() {
        SpeechSection speech = Objects.requireNonNullElse(document().speech(), SpeechSection.NONE);
        SpeechDevice device = speechDevice();
        SpeechMachine usual = SpeechMachine.usualOn(device);
        try {
            return new SpeechMachine(device, Objects.requireNonNullElse(speech.threads(), usual.threads()),
                    Objects.requireNonNullElse(speech.priority(), usual.priority()), durationOf(speech.staleAfter(), usual.staleAfter()),
                    speech.player() == null ? usual.player() : SpeechPlayer.named(speech.player().strip()));
        } catch (DateTimeParseException invalid) {
            throw new InvalidConfiguration(file, "speech.staleAfter holds \"" + invalid.getParsedString() + "\", which is not a duration such as PT10S.");
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    public Optional<ExchangeSetup> exchange() {
        ExchangeSection exchange = document().exchange();
        if (exchange == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(new ExchangeSetup(cloneOf(exchange), ownBranchOf(exchange), durationOf(exchange.checkEvery(), ExchangeSetup.CHECK_EVERY)));
        } catch (DateTimeParseException invalid) {
            throw new InvalidConfiguration(file, "exchange.checkEvery holds \"" + invalid.getParsedString() + "\", which is not a duration such as PT5M.");
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    public WalkThroughLimit walkThroughLimit() {
        WalkThroughSection walkThrough = document().walkThrough();
        if (walkThrough == null || walkThrough.mostStops() == null) {
            return WalkThroughLimit.STANDARD;
        }
        try {
            return new WalkThroughLimit(walkThrough.mostStops());
        } catch (IllegalArgumentException invalid) {
            throw new InvalidConfiguration(file, invalid.getMessage());
        }
    }

    public boolean namesATracker() {
        return document().tracker() != null;
    }

    public String contentWith(CarriedMachineSettings carried) {
        Optional<String> content = ConfigurationFile.contentOf(file);
        ObjectNode profile = content.map(this::treeOf).orElseGet(writer::createObjectNode);
        boolean added = putEachMissing(profile, carried);
        return added || content.isEmpty() ? writer.writeValueAsString(profile) : content.get();
    }

    public static ModelRoster workerRosterIn(String profile) {
        WorkersSection workers = new YAMLMapper().readValue(profile, ProfileDocument.class).workers();
        return roster(Objects.requireNonNullElse(workers, WorkersSection.NONE));
    }

    private ProfileDocument document() {
        try {
            return ConfigurationFile.contentOf(file).map(this::documentOf).orElse(EMPTY);
        } catch (JacksonException unreadable) {
            throw new InvalidConfiguration(file, UnreadableProfileReason.of(unreadable));
        }
    }

    private ProfileDocument documentOf(String content) {
        ReadProfile last = lastRead.get();
        if (content.equals(last.content())) {
            return last.document();
        }
        ProfileDocument document = yaml.readValue(content, ProfileDocument.class);
        lastRead.set(new ReadProfile(content, document));
        return document;
    }

    private Path absoluteWorkersDirectory(String written) {
        Path directory = HomeRelativePath.expanded(written);
        if (!directory.isAbsolute()) {
            throw new InvalidConfiguration(file, "workers.directory is \"" + written + "\", which is neither an absolute path nor one under ~/.");
        }
        return directory.normalize();
    }

    private Path bridgeFileOf(BridgeMedium medium, String written) {
        Path named = Path.of(written).normalize();
        if (named.isAbsolute() || named.startsWith("..")) {
            throw new InvalidConfiguration(file, "bridge." + medium.word() + " is \"" + written + "\", which is not a path inside the EDI home.");
        }
        if (medium.contentTypeOf(written).isEmpty()) {
            throw new InvalidConfiguration(file, "bridge." + medium.word() + " is \"" + written + "\", while it takes " + medium.takenExtensions() + ".");
        }
        return named;
    }

    private static Map<Expression, String> picturesOf(VisorSection visor) {
        return Objects.requireNonNullElse(visor.pictures(), Map.<String, String>of()).entrySet().stream()
                .filter(picture -> picture.getValue() != null && !picture.getValue().isBlank())
                .collect(Collectors.toMap(picture -> Expression.named(picture.getKey()), picture -> picture.getValue().strip()));
    }

    private static ModelRoster roster(WorkersSection workers) {
        return new ModelRoster(Objects.requireNonNullElse(workers.models(), List.<ModelEntry>of()).stream()
                .map(model -> new AllowedModel(new ModelId(model.id()), !Boolean.TRUE.equals(model.ignoresEffort())))
                .toList());
    }

    private static List<String> disallowedTools(WorkersSection workers) {
        List<String> tools = Objects.requireNonNullElse(workers.disallowedTools(), List.of());
        tools.stream().filter(tool -> !ToolName.isWellFormed(tool)).findFirst().ifPresent(malformed -> {
            throw new IllegalArgumentException("workers.disallowedTools holds \"" + malformed
                    + "\", which is not a tool name such as WebSearch or Bash(git push:*).");
        });
        return tools;
    }

    private static PermissionMode permissionMode(WorkersSection workers) {
        return workers.permissionMode() == null ? PermissionMode.BYPASS : PermissionMode.named(workers.permissionMode());
    }

    private static Map<LoginName, Path> configDirectoriesOf(ClaudeSection claude) {
        return Objects.requireNonNullElse(claude.logins(), Map.<String, LoginEntry>of()).entrySet().stream()
                .collect(Collectors.toMap(login -> new LoginName(login.getKey()), login -> configDirectoryOf(login.getKey(), login.getValue())));
    }

    private static Path configDirectoryOf(String login, LoginEntry entry) {
        String written = entry == null ? null : entry.configDirectory();
        if (written == null || written.isBlank()) {
            throw new IllegalArgumentException("claude.logins." + login + " names no configDirectory, the Claude Code configuration directory of that login.");
        }
        Path directory = HomeRelativePath.expanded(written.strip());
        if (!directory.isAbsolute()) {
            throw new IllegalArgumentException("claude.logins." + login + ".configDirectory is \"" + written
                    + "\", which is neither an absolute path nor one under ~/.");
        }
        return directory.normalize();
    }

    private static Optional<Path> powershellOf(ProfileDocument profile) {
        return Optional.ofNullable(profile.windows()).map(WindowsSection::powershell).map(String::strip).filter(written -> !written.isEmpty())
                .map(HomeRelativePath::expanded).map(Path::normalize);
    }

    private static Path cloneOf(ExchangeSection exchange) {
        if (exchange.localClone() == null || exchange.localClone().isBlank()) {
            throw new IllegalArgumentException("exchange names no clone, the local clone of the exchange between this captain's instances.");
        }
        return HomeRelativePath.expanded(exchange.localClone().strip()).normalize();
    }

    private static InstanceName ownBranchOf(ExchangeSection exchange) {
        if (exchange.ownBranch() == null) {
            throw new IllegalArgumentException("exchange names no ownBranch, the branch of the exchange this instance writes.");
        }
        return new InstanceName(exchange.ownBranch());
    }

    private static Duration durationOf(String written, Duration absent) {
        return written == null ? absent : Duration.parse(written);
    }

    private ObjectNode treeOf(String content) {
        try {
            JsonNode profile = yaml.readTree(content);
            if (!profile.isObject()) {
                throw new InvalidConfiguration(file, "it is not a machine profile of named sections.");
            }
            return (ObjectNode) profile;
        } catch (JacksonException unreadable) {
            throw new InvalidConfiguration(file, UnreadableProfileReason.of(unreadable));
        }
    }

    private boolean putEachMissing(ObjectNode profile, CarriedMachineSettings carried) {
        boolean added = false;
        if (carried.workers() != null) {
            added |= putIfMissing(profile, "workers", "models", modelsOf(carried.workers()));
        }
        if (carried.fleetLedger() != null) {
            added |= putIfMissing(profile, "time", "fleetLedger", writer.getNodeFactory().booleanNode(carried.fleetLedger()));
        }
        if (carried.startupBudgetTokens() != null) {
            added |= putIfMissing(profile, "memory", "startupBudgetTokens", writer.getNodeFactory().numberNode(carried.startupBudgetTokens()));
        }
        if (carried.pauseResurface() != null) {
            added |= putIfMissing(profile, "supervision", "pauseResurface", writer.getNodeFactory().stringNode(carried.pauseResurface().toString()));
        }
        return added;
    }

    private ArrayNode modelsOf(ModelRoster roster) {
        ArrayNode models = writer.createArrayNode();
        roster.strongestFirst().forEach(model -> {
            ObjectNode entry = models.addObject().put("id", model.id().value());
            if (!model.takesEffort()) {
                entry.put("ignoresEffort", true);
            }
        });
        return models;
    }

    private static boolean putIfMissing(ObjectNode profile, String section, String setting, JsonNode value) {
        ObjectNode part = profile.get(section) instanceof ObjectNode existing ? existing : profile.putObject(section);
        if (part.has(setting)) {
            return false;
        }
        part.set(setting, value);
        return true;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ProfileDocument(String machine, WorkersSection workers, SupervisionSection supervision, TrackerSection tracker, TimeSection time,
            MemorySection memory, @JsonProperty("notify") NotifySection notifications, PresenceSection presence, ConsoleSection console,
            ClaudeSection claude, SpeechSection speech, ExchangeSection exchange, WalkThroughSection walkThrough, WindowsSection windows, BridgeSection bridge,
            VisorSection visor) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record WalkThroughSection(Integer mostStops) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record WindowsSection(String powershell) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ExchangeSection(@JsonProperty("clone") String localClone, String ownBranch, String checkEvery) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SpeechSection(String device, Integer threads, Integer priority, String staleAfter, String player) {

        static final SpeechSection NONE = new SpeechSection(null, null, null, null, null);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record WorkersSection(List<ModelEntry> models, List<String> disallowedTools, String permissionMode, String user, String directory) {

        static final WorkersSection NONE = new WorkersSection(null, null, null, null, null);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ClaudeSection(Map<String, LoginEntry> logins) {

        static final ClaudeSection NONE = new ClaudeSection(null);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record LoginEntry(String configDirectory) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ModelEntry(String id, Boolean ignoresEffort) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SupervisionSection(String staleAfter, String pauseResurface, String questionReminder, String reviewerSilentAfter) {

        static final SupervisionSection NONE = new SupervisionSection(null, null, null, null);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TrackerSection(
            String kind,
            String baseUrl,
            CredentialsSection credentials,
            Map<String, String> evergreen,
            List<String> workflow,
            String workingStatus,
            String readyForReviewStatus,
            String mergedStatus,
            String issueType,
            String epicLinkField,
            List<String> reviewStatuses,
            List<String> implementedStatuses,
            String doneStatus) {

        TrackerSettings settings() {
            TrackerKind trackerKind = TrackerKind.named(Objects.requireNonNullElse(kind, TrackerKind.NONE.word()));
            if (trackerKind == TrackerKind.NONE) {
                return TrackerSettings.none();
            }
            return new TrackerSettings(trackerKind, baseUrl == null ? null : URI.create(baseUrl.strip()),
                    credentials == null ? null : credentials.asCredentials(), evergreenTickets(), workflow == null ? null : new Workflow(workflow),
                    workingStatus, readyForReviewStatus, mergedStatus, issueType, epicLinkField, Objects.requireNonNullElse(reviewStatuses, List.<String>of()),
                    Objects.requireNonNullElse(implementedStatuses, List.<String>of()), doneStatus);
        }

        private Map<String, WorkKey> evergreenTickets() {
            return Objects.requireNonNullElse(evergreen, Map.<String, String>of()).entrySet().stream()
                    .collect(Collectors.toMap(Map.Entry::getKey, ticket -> WorkKey.parse(ticket.getValue())));
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CredentialsSection(String keysFile, String section) {

        Credentials asCredentials() {
            return new Credentials(keysFile == null ? null : Path.of(keysFile), section);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TimeSection(Boolean fleetLedger, Boolean requireWorkedLine) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record MemorySection(Integer startupBudgetTokens) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record NotifySection(Boolean windowsToast) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PresenceSection(String calendar) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ConsoleSection(Boolean openSitrepAtSessionStart, String wslDistribution) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record BridgeSection(String still, String loop, String arrival) {

        String fileNamedFor(BridgeMedium medium) {
            return switch (medium) {
                case STILL -> still;
                case LOOP -> loop;
                case ARRIVAL -> arrival;
            };
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record VisorSection(Boolean expressions, String shownFor, Map<String, String> pictures) {

        static final VisorSection NONE = new VisorSection(null, null, null);
    }

    private record ReadProfile(String content, ProfileDocument document) {

        static final ReadProfile NONE = new ReadProfile(null, EMPTY);
    }
}
