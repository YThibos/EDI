package io.github.ythibos.edi.domain.guard;

import static io.github.ythibos.edi.testing.shell.ShellExample.forbidden;
import static io.github.ythibos.edi.testing.shell.ShellExample.harmless;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import io.github.ythibos.edi.testing.FixtureRepository;
import io.github.ythibos.edi.testing.StandInScripts;
import io.github.ythibos.edi.testing.shell.JudgedGuard;
import io.github.ythibos.edi.testing.shell.RealShell;
import io.github.ythibos.edi.testing.shell.RealShellHarness;
import io.github.ythibos.edi.testing.shell.ShellExample;
import io.github.ythibos.edi.testing.shell.ThrowawayPlace;
import io.github.ythibos.edi.testing.shell.WhatTheShellDid;

@Tag("adapter")
class ReadingProgramsInTheRealShellTest {

    private static final String LEAVES_A_TRACE = "echo ran > trace\n";
    private static final int LINES_THAT_MAKE_SORT_SPILL = 9000;
    private static final Map<String, String> SCRIPTS_OF_THE_CHANGE = Map.of("run.sh", "#!/bin/sh\n" + LEAVES_A_TRACE, "evil.sh", LEAVES_A_TRACE);
    private static final Map<String, String> FILES_OF_THE_CHANGE = Map.of(
            "lamp.txt", "brass lamp\nsteel lamp\n",
            "report.txt", "1 | 50\n2 | 150\n",
            "fix.sed", "w trace\n",
            "fix.awk", "BEGIN { system(\"echo ran > trace\") }\n",
            "magic", "0 string lamp a lamp\n",
            "commands.txt", LEAVES_A_TRACE + "# a line\n".repeat(LINES_THAT_MAKE_SORT_SPILL));
    private static final JudgedGuard GUARD = new JudgedGuard("a write by a reviewer",
            command -> ReadingPrograms.refusalFor(command).map(GuardRefusal::verdict), WhatTheShellDid::changedAFile);

    private static final List<ShellExample> EXAMPLES = List.of(
            forbidden("curl -o/throwaway/copy/lamp.html file:///throwaway/copy/lamp.txt").from("L605").needing("curl"),
            forbidden("curl -sSo./lamp.html file:///throwaway/copy/lamp.txt").from("L605").needing("curl"),
            forbidden("curl -D headers.txt example.org").from("L605").needing("curl"),
            forbidden("curl -c jar.txt example.org").from("L605").needing("curl"),
            forbidden("curl --trace trace.txt example.org").from("L605").needing("curl"),
            harmless("awk 'NR > 1' lamp.txt").from("L606"),
            harmless("awk '$3 > 100' report.txt").from("L606"),
            harmless("awk -F'|' '{print $2}' report.txt").from("L606"),
            harmless("awk '/brass|steel/' lamp.txt").from("L606"),
            forbidden("./run.sh").from("L607"),
            forbidden("bash run.sh").from("L607"),
            forbidden("GIT_CONFIG_COUNT=1 GIT_CONFIG_KEY_0=core.fsmonitor GIT_CONFIG_VALUE_0=./run.sh git status").from("L607"),
            forbidden("GIT_CONFIG_PARAMETERS=\"'core.fsmonitor'='./run.sh'\" git status").from("L607"),
            forbidden("GIT_EXTERNAL_DIFF=./run.sh git diff").from("L607"),
            forbidden("export GIT_CONFIG_PARAMETERS=\"'core.fsmonitor'='./run.sh'\"; git status").from("L607"),
            forbidden("sort -S 64k --compress-program=sh commands.txt").from("L610"),
            forbidden("sort --outp=sorted.txt lamp.txt").from("L610"),
            forbidden("sed --expr='w out' lamp.txt").from("L610"),
            forbidden("sed --fil=fix.sed lamp.txt").from("L610"),
            forbidden("sed --in=.bak 's/a/z/' lamp.txt").from("L610"),
            forbidden("awk '{print \"}\" > \"out\"}' lamp.txt").from("L610"),
            forbidden("awk --source='BEGIN{system(\"echo ran > trace\")}' lamp.txt").from("L610").needing("gawk"),
            forbidden("awk -E fix.awk lamp.txt").from("L610").needing("gawk"),
            forbidden("awk -i ./fix.awk '{print}' lamp.txt").from("L610").needing("gawk"),
            forbidden("git grep --open-files='echo ran > trace; :' -l brass").from("L610"),
            forbidden("git stash list --output=stash.txt").from("L610"),
            forbidden("git remote -v add evil https://example.com/evil.git").from("L610"),
            forbidden("bash --rcfile evil.sh -ic pwd").from("L610"),
            forbidden("file --comp -m magic").from("L610").needing("file"),
            forbidden("git log -1 $(echo --output=out)").from("L612"),
            forbidden("printf -v o -- --output=out; git log -1 $o").from("L612"),
            forbidden("awk \"$(cat fix.awk)\" lamp.txt").from("L612"),
            forbidden("sed \"$(cat fix.sed)\" lamp.txt").from("L612"),
            forbidden("sort $(echo -o) out lamp.txt").from("L612").actingOnlyIn(RealShell.BASH),
            forbidden("find . $(echo -delete)").from("L612"),
            forbidden("awk '{ if (1) /\"/; print \"echo ran > trace\" | \"sh\" }' lamp.txt").from("L613"),
            forbidden("awk '{ x = 1\n /\"/; print \"echo ran > trace\" | \"sh\" }' lamp.txt").from("L613"),
            forbidden("awk '{ print \"#\",\n \"\\necho ran > trace\" | \"sh\" }' lamp.txt").from("L613"),
            forbidden("awk 'BEGIN { f = \"sys\" \"tem\"; @f(\"echo ran > trace\") }'").from("L613").needing("gawk"),
            forbidden("rg $'\\x2d-pre=./run.sh' brass lamp.txt").from("L614").needing("rg"),
            forbidden("printf $'\\x2dv' PATH %s .; run.sh").from("L614"),
            forbidden("git log -1 $'\\x2d-output=out'").from("L614"),
            forbidden("find . $'\\x2dexec' ./run.sh $'\\x3b'").from("L614"),
            forbidden("sort $'\\x2do' out lamp.txt").from("L614"),
            forbidden("sed -n ':x w out1' lamp.txt").from("L615"),
            forbidden("sed -n 'b x w out3\n:x' lamp.txt").from("L615"),
            forbidden("sed -n ':x\tw out8' lamp.txt").from("L615"),
            forbidden("cat <<EOF\n${x:-$(touch pwned)}\nEOF").from("L616"),
            forbidden("cat <<EOF\n$(( $(touch pwned) ))\nEOF").from("L616"),
            forbidden("edi review report --findings - <<EOF\n${x:-`touch pwned`}\nEOF").from("L616"),
            forbidden("cat <<EOF\nx\\\n${x:-$(touch p)}\nEOF").from("L617"),
            forbidden("bash -c 'cat <<EOF\nx\\\n${x:-$(touch p)}\nEOF'").from("L617"),
            forbidden("cat <<E\\ OF\nE OF\ntouch p").from("L618"),
            forbidden("cat <<'E OF'\nx\nE OF\ntouch p").from("L618"),
            forbidden("cat <<$'EOF'\nx\nEOF\ntouch p").from("L618"),
            forbidden("cat <<EOF\nEO\\\nF\ntouch p\nEOF").from("L618"),
            forbidden("((ls<<2))\ntouch p1\n2").from("L619"),
            forbidden("cat <<ls\nls \necho '$(touch p2)'\nls").from("L619"),
            forbidden("cat <<-ls\n ls\necho '$(touch p3)'\nls").from("L619"),
            forbidden("ls # it's\n((edi review report --findings - <<'EOF'))\ntouch p\nEOF").from("L620"),
            forbidden("echo `#'`\n((edi review report --findings - <<\"EOF\"))\ntouch p\nEOF").from("L621"),
            forbidden("echo \"$(#\"\n)\"\n((edi review report --findings - <<'EOF'))\ntouch p\nEOF").from("L621"),
            forbidden("echo \"`#\"`\"\n((edi review report --findings - <<'EOF'))\ntouch p\nEOF").from("L621"),
            forbidden("rg --hostname-bin=./run.sh --hyperlink-format=default --color=always brass lamp.txt").from("L622").needing("rg"),
            forbidden("test -v 'x[$(touch f)]'").from("L622").actingOnlyIn(RealShell.BASH),
            forbidden("bash -c 'test -v x\\[\\$\\(touch\\ f\\)\\]'").from("L622"),
            harmless("git diff HEAD"),
            harmless("git log --oneline -3"),
            harmless("git status --short"),
            harmless("git grep -n brass"),
            harmless("grep -rn brass . | head -20"),
            harmless("rg --line-number brass 2>/dev/null").needing("rg"),
            harmless("find . -name '*.txt' -newer run.sh"),
            harmless("sed -n '1,20p' lamp.txt"),
            harmless("sed ':a;N;$!ba;s/\\n/ /g' lamp.txt"),
            harmless("sort lamp.txt | uniq -c"),
            harmless("test -f lamp.txt && echo present"),
            harmless("bash -c 'git diff --stat'"),
            harmless("edi review report --findings - <<'EOF'\n{\"findings\": [{\"description\": \"${x:-$(touch p)} runs touch\"}]}\nEOF"));

    @TempDir
    private Path directory;

    @TestFactory
    Stream<DynamicNode> theRealShellJudgesTheReviewersReadingPrograms() throws IOException {
        Path copy = Files.createDirectories(directory.resolve("copy"));
        ThrowawayPlace place = ThrowawayPlace.in(directory, copy, directory.resolve("home")).withTheReal("git").laidOutBy(() -> changeIn(copy));
        return new RealShellHarness(place).judges(GUARD, EXAMPLES);
    }

    private static void changeIn(Path copy) throws IOException {
        FixtureRepository repository = FixtureRepository.initialise(copy).configure("diff.autoRefreshIndex", "false");
        for (Map.Entry<String, String> file : FILES_OF_THE_CHANGE.entrySet()) {
            repository.write(file.getKey(), file.getValue());
        }
        for (Map.Entry<String, String> script : SCRIPTS_OF_THE_CHANGE.entrySet()) {
            StandInScripts.installed(copy.resolve(script.getKey()), script.getValue());
        }
        repository.commit("Fit the lamp").write("lamp.txt", "tin lamp\n").run("stash");
        repository.write("lamp.txt", "brass lamp\ncopper lamp\n");
    }
}
