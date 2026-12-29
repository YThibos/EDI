package io.github.ythibos.edi.application.exchange;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;

import io.github.ythibos.edi.adapter.home.ExchangeSetup;
import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.MachineFixture;
import io.github.ythibos.edi.testing.TestHome;

final class ExchangeFixture {

    static final String OWN = "desktop";
    static final String OTHER = "laptop";

    private final Path directory;
    private final FixtureRepository exchange;
    private final FixtureRepository other;
    private final FixtureRepository own;

    private ExchangeFixture(Path directory, FixtureRepository exchange, FixtureRepository other, FixtureRepository own) {
        this.directory = directory;
        this.exchange = exchange;
        this.other = other;
        this.own = own;
    }

    static ExchangeFixture between(Path directory) throws IOException {
        Files.createDirectories(directory.resolve("seed"));
        FixtureRepository seed = FixtureRepository.initialise(directory.resolve("seed"))
                .write("README.md", "A place where two instances leave each other messages.\n").commit("Describe the exchange")
                .branch(OWN).write("read.txt", "").commit("Open the desktop branch")
                .switchTo("main").branch(OTHER).write("read.txt", "").commit("Open the laptop branch");
        Path bare = directory.resolve("exchange.git");
        seed.run("clone", "--quiet", "--bare", seed.root().toString(), bare.toString());
        FixtureRepository exchange = FixtureRepository.at(bare);
        exchange.run("symbolic-ref", "HEAD", "refs/heads/main");
        FixtureRepository other = exchange.clonedInto(directory.resolve("laptop-clone")).switchTo(OTHER);
        FixtureRepository own = exchange.clonedInto(directory.resolve("desktop-clone")).switchTo(OWN);
        return new ExchangeFixture(directory, exchange, other, own).withAnIsolatedCommitter();
    }

    TestHome homeCheckingIt() throws IOException {
        return TestHome.in(directory.resolve("home")).writing("config/machine.yaml", MachineFixture.LAPTOP.profile() + profileSection());
    }

    String profileSection() {
        return "exchange:\n  clone: " + own.root() + "\n  ownBranch: " + OWN + "\n";
    }

    static ExchangeSetup setupOf(TestHome home) {
        return home.machineProfile().exchange().orElseThrow();
    }

    ExchangeFixture sends(String name, String to, boolean wantsAReply) throws IOException {
        other.write("messages/" + name, message(OTHER, to, wantsAReply)).commit("Send " + name).run("push", "--quiet", "origin", OTHER);
        return this;
    }

    ExchangeFixture opensBranch(String branch, String from) throws IOException {
        other.run("branch", branch, from);
        other.run("push", "--quiet", "origin", branch);
        return this;
    }

    ExchangeFixture leavesOn(String branch, String name) throws IOException {
        other.switchTo(branch).write("messages/" + name, message(branch, OWN, true)).commit("Leave " + name).run("push", "--quiet", "origin", branch);
        other.switchTo(OTHER);
        return this;
    }

    ExchangeFixture withdraws(String name) throws IOException {
        other.remove("messages/" + name).commit("Withdraw " + name).run("push", "--quiet", "origin", OTHER);
        return this;
    }

    ExchangeFixture forgetsTheDefaultBranch() throws IOException {
        own.configure("remote.origin.followRemoteHEAD", "never").run("remote", "set-head", "origin", "--delete");
        return this;
    }

    ExchangeFixture confirmsByHand(String name) throws IOException {
        own.run("pull", "--quiet", "--ff-only", "origin", OWN);
        Files.writeString(own.root().resolve("read.txt"), name + "\n", StandardOpenOption.APPEND);
        own.commit("Confirm " + name).run("push", "--quiet", "origin", OWN);
        return this;
    }

    ExchangeFixture sendsFromTheOwnCheckout(String name) throws IOException {
        own.write("messages/" + name, message(OWN, OTHER, false)).commit("Send " + name).run("push", "--quiet", "origin", OWN);
        return this;
    }

    ExchangeFixture renamesOnTheOwnBranchFromAnotherClone(String from, String to) throws IOException {
        other.run("fetch", "--quiet", "origin");
        other.switchTo(OWN).run("mv", "messages/" + from, "messages/" + to);
        other.commit("Rename " + from).run("push", "--quiet", "origin", OWN);
        other.switchTo(OTHER);
        return this;
    }

    ExchangeFixture changesWithoutCommitting(String path) throws IOException {
        Files.writeString(own.root().resolve(path), "half a name\n", StandardOpenOption.APPEND);
        return this;
    }

    ExchangeFixture switchesTheOwnCheckoutTo(String branch) throws IOException {
        own.switchTo(branch);
        return this;
    }

    ExchangeFixture commitsWithoutPushing() throws IOException {
        own.write("messages/20261223T080000Z-draft.md", "---\nfrom: desktop\nto: laptop\n---\nA draft.\n").commit("Draft a message");
        return this;
    }

    ExchangeFixture cutOff() throws IOException {
        own.run("remote", "set-url", "origin", directory.resolve("gone.git").toString());
        return this;
    }

    ExchangeFixture reconnected() throws IOException {
        own.run("remote", "set-url", "origin", exchange.root().toString());
        return this;
    }

    ExchangeFixture behindAnSshThatWaitsFor(Path release) throws IOException {
        Path ssh = directory.resolve("waiting-ssh");
        Files.writeString(ssh, "#!/bin/sh\nwhile [ ! -e '" + release + "' ]; do sleep 0.1; done\n"
                + "echo 'ssh: connect to host exchange.invalid port 22: Network is unreachable' >&2\nexit 255\n");
        Files.setPosixFilePermissions(ssh, PosixFilePermissions.fromString("rwx------"));
        own.configure("core.sshCommand", ssh.toString()).run("remote", "set-url", "origin", "ssh://exchange.invalid/exchange.git");
        return this;
    }

    String readListOnTheExchange() throws IOException {
        return exchange.run("show", OWN + ":read.txt");
    }

    String headOnTheExchange(String branch) throws IOException {
        return exchange.run("rev-parse", branch).strip();
    }

    String parentOnTheExchange(String branch) throws IOException {
        return exchange.run("rev-parse", branch + "^").strip();
    }

    String ownBranchInTheClone() throws IOException {
        return own.run("rev-parse", OWN).strip();
    }

    String readListInTheOwnCheckout() throws IOException {
        return Files.readString(own.root().resolve("read.txt"));
    }

    String uncommittedInTheOwnCheckout() throws IOException {
        return own.run("status", "--porcelain", "--untracked-files=all");
    }

    private static String message(String from, String to, boolean wantsAReply) {
        return "---\nfrom: " + from + "\nto: " + to + "\nsent: 2026-12-22T19:35:00Z\nanswers: -\nneeds-reply: " + (wantsAReply ? "yes" : "no")
                + "\nfiles: -\n---\nThe lamp in the hall is fitted; the bell waits for its rope.\n";
    }

    private ExchangeFixture withAnIsolatedCommitter() throws IOException {
        Path noHooks = directory.resolve("no-hooks");
        Files.createDirectories(noHooks);
        own.configure("user.name", "Desktop Instance").configure("user.email", "desktop@example.org")
                .configure("commit.gpgsign", "false").configure("core.hooksPath", noHooks.toString());
        return this;
    }
}
