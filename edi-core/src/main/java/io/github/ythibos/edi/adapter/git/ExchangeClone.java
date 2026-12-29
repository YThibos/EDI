package io.github.ythibos.edi.adapter.git;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.home.ExchangeSetup;
import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.adapter.process.Program;
import io.github.ythibos.edi.adapter.process.ProgramCall;
import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.adapter.process.ProgramRun;
import io.github.ythibos.edi.domain.exchange.InstanceName;
import io.github.ythibos.edi.domain.exchange.MessageFile;
import io.github.ythibos.edi.domain.exchange.MessageName;
import io.github.ythibos.edi.domain.exchange.ReadList;

@Component
public class ExchangeClone {

    private static final String NUL = "\0";
    private static final String ORIGIN = "origin";
    private static final String PUBLISHED_BRANCHES = "refs/remotes/origin/";
    private static final String LOCAL_BRANCHES = "refs/heads/";
    private static final String SYMBOLIC_HEAD = "HEAD";
    private static final String DEFAULT_BRANCH_WITHOUT_A_HEAD = "master";
    private static final String BRANCH_OF_A_BRANCH = "/";
    private static final String MESSAGES = "messages/";
    private static final String TREE_ENTRY_NAME = "\t";
    private static final String FILE_MODE = "100644 blob ";
    private static final int STATUS_COLUMNS = 3;
    private static final String SSH = "ssh";
    private static final List<String> CAUSE_MARKS = List.of("ssh:", "fatal:", "error:", "!");
    private static final String NO_SSH_PROMPT = " -o BatchMode=yes";
    private static final Map<String, String> NO_PROMPT_FOR_A_CREDENTIAL = Map.of("GIT_TERMINAL_PROMPT", "0", "GCM_INTERACTIVE", "never");

    private final ExternalPrograms programs;

    public ExchangeClone(ExternalPrograms programs) {
        this.programs = programs;
    }

    public void fetch(ExchangeSetup exchange) {
        requireTheClone(exchange);
        reached(exchange, "fetch", "--quiet", "--prune", ORIGIN);
    }

    public List<MessageFile> messagesBesidesOwn(ExchangeSetup exchange) {
        return otherInstances(exchange).flatMap(branch -> messagesOn(exchange.localClone(), branch)).toList();
    }

    public Optional<String> textOf(Path clone, MessageFile message) {
        return contentAt(clone, published(message.branch()), MESSAGES + message.name());
    }

    public ReadList readListOf(ExchangeSetup exchange) {
        return ReadList.of(Stream.of(published(exchange.own()), local(exchange.own()))
                .flatMap(branch -> contentAt(exchange.localClone(), branch, ReadList.FILE).stream()));
    }

    public void confirm(ExchangeSetup exchange, MessageName name) {
        String published = publishedHeadOf(exchange);
        Optional<String> ownHead = localHeadOf(exchange);
        ownHead.ifPresent(head -> requireAFastForward(exchange, head, published));
        String confirmed = commitConfirming(exchange.localClone(), published, name);
        reached(exchange, "push", "--quiet", ORIGIN, confirmed + ":" + local(exchange.own()));
        ownHead.ifPresent(head -> fastForward(exchange, head, confirmed));
    }

    private static void requireTheClone(ExchangeSetup exchange) {
        if (!Files.isDirectory(exchange.localClone())) {
            throw new ExchangeUnreachable("its clone " + exchange.localClone() + " does not exist");
        }
    }

    private void reached(ExchangeSetup exchange, String... arguments) {
        ProgramRun run = withoutAPrompt(exchange.localClone(), arguments);
        if (!run.succeeded()) {
            throw new ExchangeUnreachable(causeIn(run.errors(), run.exitCode()));
        }
    }

    private ProgramRun withoutAPrompt(Path clone, String... arguments) {
        ProgramCall call = ProgramCall.of(Program.GIT, null, clone, List.of(arguments))
                .withVariables(NO_PROMPT_FOR_A_CREDENTIAL)
                .withVariables(Map.of("GIT_SSH_COMMAND", sshCommandOf(clone) + NO_SSH_PROMPT));
        try {
            return programs.runWithin(call, ExchangeSetup.PATIENCE);
        } catch (ProgramFailure unfinished) {
            throw new ExchangeUnreachable(unfinished.getMessage());
        }
    }

    private String sshCommandOf(Path clone) {
        return Optional.ofNullable(System.getenv("GIT_SSH_COMMAND"))
                .or(() -> configured(clone, "core.sshCommand"))
                .filter(command -> !command.isBlank())
                .orElse(SSH);
    }

    private Optional<String> configured(Path clone, String key) {
        ProgramRun value = run(clone, "config", "--get", key);
        return value.succeeded() ? Optional.of(value.output().strip()) : Optional.empty();
    }

    private static String causeIn(String errors, int exitCode) {
        List<String> lines = errors.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
        return lines.stream().filter(ExchangeClone::namesACause).findFirst().or(() -> lines.stream().findFirst()).orElse("git exited with " + exitCode);
    }

    private static boolean namesACause(String line) {
        return CAUSE_MARKS.stream().anyMatch(line::startsWith);
    }

    private Stream<InstanceName> otherInstances(ExchangeSetup exchange) {
        List<String> noInstances = List.of(SYMBOLIC_HEAD, defaultBranchOf(exchange.localClone()), exchange.own().value());
        return git(exchange.localClone(), "for-each-ref", "--format=%(refname:strip=3)", PUBLISHED_BRANCHES).lines()
                .map(String::strip)
                .filter(branch -> !branch.isEmpty() && !branch.contains(BRANCH_OF_A_BRANCH) && !noInstances.contains(branch))
                .map(InstanceName::new);
    }

    private String defaultBranchOf(Path clone) {
        ProgramRun head = run(clone, "symbolic-ref", "--quiet", PUBLISHED_BRANCHES + SYMBOLIC_HEAD);
        return head.succeeded() ? head.output().strip().substring(PUBLISHED_BRANCHES.length()) : DEFAULT_BRANCH_WITHOUT_A_HEAD;
    }

    private Stream<MessageFile> messagesOn(Path clone, InstanceName branch) {
        return Stream.of(git(clone, "ls-tree", "-z", "--name-only", published(branch), "--", MESSAGES).split(NUL))
                .filter(path -> path.startsWith(MESSAGES))
                .flatMap(path -> MessageName.ofFile(path.substring(MESSAGES.length())).stream())
                .map(name -> new MessageFile(branch, name));
    }

    private static String published(InstanceName branch) {
        return PUBLISHED_BRANCHES + branch;
    }

    private static String local(InstanceName branch) {
        return LOCAL_BRANCHES + branch;
    }

    private Optional<String> contentAt(Path clone, String ref, String path) {
        ProgramRun shown = run(clone, "show", ref + ":" + path);
        return shown.succeeded() ? Optional.of(shown.output()) : Optional.empty();
    }

    private String publishedHeadOf(ExchangeSetup exchange) {
        ProgramRun head = run(exchange.localClone(), "rev-parse", "--verify", "--quiet", published(exchange.own()) + "^{commit}");
        if (!head.succeeded()) {
            throw new ProgramFailure("the exchange holds no branch " + exchange.own() + " of this instance yet, so nothing was confirmed.");
        }
        return head.output().strip();
    }

    private Optional<String> localHeadOf(ExchangeSetup exchange) {
        ProgramRun head = run(exchange.localClone(), "rev-parse", "--verify", "--quiet", local(exchange.own()) + "^{commit}");
        return head.succeeded() ? Optional.of(head.output().strip()) : Optional.empty();
    }

    private void requireAFastForward(ExchangeSetup exchange, String ownHead, String published) {
        requireNothingUnpushed(exchange, ownHead, published);
        if (isCheckedOut(exchange)) {
            requireAnUntouchedCheckout(exchange, ownHead, published);
        }
    }

    private void requireNothingUnpushed(ExchangeSetup exchange, String ownHead, String published) {
        if (!run(exchange.localClone(), "merge-base", "--is-ancestor", ownHead, published).succeeded()) {
            throw new ProgramFailure("the branch " + exchange.own() + " in " + exchange.localClone() + " holds commits the exchange does not have;"
                    + " push them first, as an instance branch only ever grows, and nothing was confirmed.");
        }
    }

    private boolean isCheckedOut(ExchangeSetup exchange) {
        ProgramRun head = run(exchange.localClone(), "symbolic-ref", "--quiet", SYMBOLIC_HEAD);
        return head.succeeded() && head.output().strip().equals(local(exchange.own()));
    }

    private void requireAnUntouchedCheckout(ExchangeSetup exchange, String ownHead, String published) {
        List<String> touched = uncommittedChangesTo(exchange.localClone(), filesTheConfirmationChanges(exchange.localClone(), ownHead, published));
        if (!touched.isEmpty()) {
            throw new ProgramFailure("the checkout of " + exchange.own() + " in " + exchange.localClone() + " has uncommitted changes to "
                    + String.join(", ", touched) + ", which confirming would overwrite; commit and push them, or undo them, first, and nothing was confirmed.");
        }
    }

    private List<String> filesTheConfirmationChanges(Path clone, String ownHead, String published) {
        Stream<String> catchingUp = Stream.of(git(clone, "diff", "--no-renames", "--name-only", "-z", ownHead, published).split(NUL)).filter(path -> !path.isEmpty());
        return Stream.concat(Stream.of(ReadList.FILE), catchingUp).distinct().toList();
    }

    private List<String> uncommittedChangesTo(Path clone, List<String> files) {
        String[] arguments = Stream.concat(Stream.of("status", "--porcelain", "--untracked-files=all", "--"), files.stream()).toArray(String[]::new);
        return git(clone, arguments).lines().map(line -> line.substring(STATUS_COLUMNS)).toList();
    }

    private String commitConfirming(Path clone, String published, MessageName name) {
        String readList = contentAt(clone, published, ReadList.FILE).orElse("");
        String confirmations = withInput(clone, ReadList.confirming(readList, name), "hash-object", "-w", "--stdin").strip();
        String tree = withInput(clone, treeWith(git(clone, "ls-tree", "-z", published), confirmations), "mktree", "-z").strip();
        return git(clone, "commit-tree", tree, "-p", published, "-m", "Confirm " + name + " as read").strip();
    }

    private static String treeWith(String entries, String confirmations) {
        Stream<String> others = Stream.of(entries.split(NUL)).filter(entry -> !entry.isEmpty() && !entry.endsWith(TREE_ENTRY_NAME + ReadList.FILE));
        return Stream.concat(others, Stream.of(FILE_MODE + confirmations + TREE_ENTRY_NAME + ReadList.FILE)).map(entry -> entry + NUL)
                .reduce("", String::concat);
    }

    private String withInput(Path clone, String input, String... arguments) {
        return programs.run(ProgramCall.of(Program.GIT, null, clone, List.of(arguments)).withInput(input)).outputOfSuccess();
    }

    private void fastForward(ExchangeSetup exchange, String ownHead, String confirmed) {
        if (isCheckedOut(exchange)) {
            git(exchange.localClone(), "read-tree", "-m", "-u", ownHead, confirmed);
        }
        git(exchange.localClone(), "update-ref", local(exchange.own()), confirmed, ownHead);
    }

    private String git(Path clone, String... arguments) {
        return run(clone, arguments).outputOfSuccess();
    }

    private ProgramRun run(Path clone, String... arguments) {
        return programs.run(Program.GIT, clone, List.of(arguments));
    }
}
