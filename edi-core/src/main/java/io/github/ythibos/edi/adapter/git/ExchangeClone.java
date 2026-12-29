package io.github.ythibos.edi.adapter.git;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import io.github.ythibos.edi.adapter.process.ExternalPrograms;
import io.github.ythibos.edi.adapter.process.Program;
import io.github.ythibos.edi.adapter.process.ProgramCall;
import io.github.ythibos.edi.adapter.process.ProgramFailure;
import io.github.ythibos.edi.adapter.process.ProgramRun;
import io.github.ythibos.edi.adapter.home.ExchangeSetup;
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
    private static final String MESSAGES = "messages/";
    private static final String TREE_ENTRY_NAME = "\t";
    private static final String FILE_MODE = "100644 blob ";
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
        return otherBranches(exchange).flatMap(branch -> messagesOn(exchange.localClone(), branch)).toList();
    }

    public Optional<String> textOf(Path clone, MessageFile message) {
        return contentAt(clone, published(message.branch()), MESSAGES + message.name());
    }

    public ReadList readListOf(ExchangeSetup exchange) {
        return ReadList.of(Stream.of(published(exchange.own()), LOCAL_BRANCHES + exchange.own())
                .flatMap(branch -> contentAt(exchange.localClone(), branch, ReadList.FILE).stream()));
    }

    public void confirm(ExchangeSetup exchange, MessageName name) {
        String published = publishedHeadOf(exchange);
        requireNothingUnpushed(exchange, published);
        String confirmed = commitConfirming(exchange.localClone(), published, name);
        reached(exchange, "push", "--quiet", ORIGIN, confirmed + ":" + LOCAL_BRANCHES + exchange.own());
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

    private Stream<InstanceName> otherBranches(ExchangeSetup exchange) {
        return git(exchange.localClone(), "for-each-ref", "--format=%(refname:strip=3)", PUBLISHED_BRANCHES).lines()
                .map(String::strip)
                .filter(branch -> !branch.isEmpty() && !branch.equals(SYMBOLIC_HEAD) && !branch.equals(exchange.own().value()))
                .map(InstanceName::new);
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

    private void requireNothingUnpushed(ExchangeSetup exchange, String published) {
        String local = LOCAL_BRANCHES + exchange.own();
        if (run(exchange.localClone(), "rev-parse", "--verify", "--quiet", local).succeeded()
                && !run(exchange.localClone(), "merge-base", "--is-ancestor", local, published).succeeded()) {
            throw new ProgramFailure("the branch " + exchange.own() + " in " + exchange.localClone() + " holds commits the exchange does not have;"
                    + " push them first, as an instance branch only ever grows, and nothing was confirmed.");
        }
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

    private String git(Path clone, String... arguments) {
        return run(clone, arguments).outputOfSuccess();
    }

    private ProgramRun run(Path clone, String... arguments) {
        return programs.run(Program.GIT, clone, List.of(arguments));
    }
}
