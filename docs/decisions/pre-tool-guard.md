# The pre-tool guard reads each shell command in the domain and refuses before it runs

**Kind:** Design

## Context

The `PreToolUse` hook must refuse pattern kills (I-30), tmux without a named socket and control of EDI's own server (I-31), forced pushes, pushes to a base and merges (I-03), and for workers any write outside their copy and task directory (I-07).
Secrets are read only by EDI's adapters and never printed (I-32), and EDI's home token lets its holder act as the primary.
A Claude login keeps its credentials in the file `.credentials.json` inside its configuration directory, and a machine may hold several logins, each of its own subscription ([claude-logins](claude-logins.md)).
The `commit-msg` and `pre-push` hooks an isolated copy runs through `core.hooksPath` hold the work key (I-10), the bar on trailers (I-09), the secret check (I-38), the SNAPSHOT check (I-11) and the registered forge (I-39), and git skips them on `--no-verify` or another hooks path.
Claude Code's `Read` tool shows a file to the model without a shell.
Claude Code passes a Bash call as one string, which a shell may nest in pipes, substitutions, `bash -c`, `eval`, `xargs`, `find -exec` and wrappers such as `sudo` or `timeout`.
A primary whose core is down must still be able to bring it back.

## Decision

`ShellScript` reads a command string into every command it would run, without running anything: quoting, escapes, substitutions, process substitution, here-documents, comments, keywords, assignments, wrappers, and shells read by their shared option grammar (`ShellInvocation`); it refuses more than twelve levels of nesting and anything it cannot read.
It reads each redirection by what it does: `>`, `>>`, `>|`, `&>`, `<>` and `>&` to a file write that file, while `<`, a here-string and a duplicated descriptor, such as `2>&1`, write none (`Redirection`); a redirection written before the program, such as `2>/dev/null pkill java` or `{fd}>/dev/null pkill java`, belongs to the command it precedes, and no redirection counts among the program's arguments.
It ends a here-document where the shell does (`HereDocumentMark`): at the line that is the delimiter exactly, its leading tabs set aside under `<<-` only, a continued line joined first when the delimiter is unquoted, and inside a substitution also at the delimiter followed by `)`, as bash does.
Inside a substitution it refuses as unreadable a line that starts with the delimiter and holds a `)` further on, or that `)` form when a later line is the delimiter, since bash and zsh end those at different places.
It reads the delimiter as one shell word, quotes and escapes taken off (`HereDocumentDelimiter`), and refuses as unreadable one that holds a `$`, a `}` or a backtick, an unclosed quote, a newline, or a backslash in double quotes, or that a `(` follows straight away, which shells read differently.
It reads the commands substituted inside `${...}`, `$((...))` and `((...))`, also in double quotes and in the body of a here-document under an unquoted delimiter, and the variables an arithmetic expression or `let` assigns (`ArithmeticAssignments`); a `((` that no `))` closes is a subshell in a subshell, and a single quote, or a parenthesis in double quotes, in an arithmetic expression is unreadable.
It refuses as unreadable what the shells skip or read each in its own way: a substitution never closed, an array that holds more than words, a brace glued to a word as the start or end of a zsh group, such as `{pkill java}`, and a `#` straight behind a parenthesis.
It reads an unquoted `${...}` as part of its one word, whatever blanks and separators it holds.
It reads the text a command hands to `eval`, `watch` or the `-c` of a shell in two ways (`EvaluatedText`): with the value of every expansion unknown, and with the operand of a `:-`, `:=`, `:+` or `:?`, and the whole inside of any other expansion that holds a separator, as its value.
It refuses as unreadable an unquoted `${...}` that holds a `{` or a `(` still open at its first `}`, since bash and zsh end those at different places, and any `${` never closed.
Inside a `${...}` in double quotes or a here-document bash pairs single quotes and zsh takes them as text, so it refuses as unreadable a pair that holds a quote, a brace, a `$`, a backtick or an escape of one.
It refuses as unreadable a `$$` straight before a `{`, a `(` or, outside double quotes, a `'`, and a `${` followed by a blank or a `|`, which bash 5.3 runs as a command.
It reads the commands a quoted argument substitutes where a builtin evaluates it (`EvaluatedSubscripts`): a subscripted name given to `unset`, `read`, `getopts`, `getln`, `export`, `declare`, `typeset` or `local`, the value of `-v` or `-t` of a test, of `-v` of `printf` or `print` and of `-t` of `read`, a side of an arithmetic comparison such as `-eq`, an argument of `let` or of a builtin zsh gives a number, such as `exit` or `shift`, a value that the format of `printf` or `print -f` takes as a number (`PrintedNumbers`), and a value declared with an array, number or reference attribute.
`ShellGuard` refuses with one reason naming the invariant: `pkill`, `killall` and kin, kills fed from process lookups or aimed at groups, tmux without `-L` or `-S`, `kill-*`, `send-*` and `respawn-*` on the `edi` socket, `kill-server` on any socket, since a socket that does not resolve as meant is the captain's own, any forced push, a push of every branch or to a base, and merges through `gh`, `glab`, a forge API or push options.
`MergingCommands` judges a forge call by what it does: `gh pr merge`, `glab mr merge` and `glab mr accept`; through `gh api` or `glab api` (`ForgeApiCall`), a call by any method but `GET` or `HEAD`, which a field or `--input` makes a `POST` when no method is named, to a merge endpoint, `pulls/<n>/merge`, `repos/<owner>/<repo>/merges`, `repositories/<id>/merges` or `merge_requests/<n>/merge`, or one that sets `merge_when_pipeline_succeeds` or `auto_merge`; and a GraphQL mutation that names `mergePullRequest`, `enablePullRequestAutoMerge`, `enqueuePullRequest`, `mergeBranch` or `mergeRequestAccept` outside its strings (`GraphQlDocument`), comments included, where a comment runs to `\n` or `\r` and a quote inside it opens no string, and a string ends at its closing quote or, unless it is a block string, at the end of its line.
`ForgeApiCall` reads `gh` and `glab` options as their option parser does, clustered short options such as `-iXPUT` or `-iF key=value` included, with a value glued on, joined by `=` or given as the next word, and the value of `-H`, `-p`, `-q`, `-t`, `--header`, `--preview`, `--jq`, `--template`, `--hostname` or `--cache` taken and never judged.
A read is never refused for a word in its path or its arguments, such as `refs/pull/<n>/merge`, and a field's value, such as a comment's body, is never taken for the endpoint.
Each refusal names the act it judged and its rule, as `The guard refuses <act> under the rule <rule id>: <reason>`, and its rule firing records the act and the reason.
`TmuxSockets` compares a `-S` socket path on its real path, which `GuardToolCall` resolves from the call's working directory (`SocketPaths`), so a link to the `edi` socket is the `edi` socket.
For a worker, `TmuxSockets` also refuses, on any socket, every tmux command that types, pastes or runs commands into a pane: `send-keys`, `send-prefix`, `paste-buffer`, `source-file`, `run-shell`, `if-shell`, `pipe-pane`, `display-popup`, `display-menu`, `respawn-pane`, `respawn-window`, `set-hook`, `bind-key`, `command-prompt` and `confirm-before`, and every name tmux itself would read as one of them: an alias, or any prefix that names one command alone, from tmux's own command table (`TmuxCommandTable`); `new-window`, `split-window` and `new-session` given a shell command, `split-window -I`, a `set-option` or `set-window-option` of `default-command`, `default-shell` or `command-alias`, a `#(` shell format, and control mode (`-C`); a `;` glued to the end of a word ends a tmux command, as tmux reads it, while `\;` stays a literal; because the primary runs on the captain's default server and text typed into its pane counts as the captain's word ([captains-word](captains-word.md)).
`SkippedHooks` refuses `git commit` with `--no-verify` or `-n`, `git push` and `git merge` with `--no-verify`, and `-c` or `--config-env` setting `core.hooksPath` on any git command, naming the checks the skipped hook holds.
`BranchDeletions` refuses deleting the recorded branch of a task still queued or in flight, locally or on the remote; the primary may on the captain's word ([captains-word](captains-word.md)).
`SecretReads` refuses a command any of whose words leads to a secret file, or that prints a forge token, and a `Read` of a file whose path or real path ends in one.
For a worker, a word leads to a secret file when it ends in the file's path as written, or when one of the paths `ShellWordPaths` finds for it does, from the call's working directory and as bash expands it: braces first, including sequences and a slash inside them (`BraceExpansion`); then `~`, `~` with the user's own name, `~+`, `$HOME` and `$EDI_HOME`; then globs, segment by segment, over `*`, `?`, bracket expressions with `!` or `^`, character classes, extended globs and `**` (`ShellGlob`); each path normalised and resolved to its real path; the value after a word's first `=`, such as `dd if=`, the value after each letter of a short option or a bundle of them, such as `curl -T/path` or `curl -sT/path`, and a path after `@`, as `curl -d @file` and `curl -d@file` read it, count as words.
`ShellScript` keeps apart what the shell expands from what it takes as written, so a quoted or escaped glob, brace or tilde is matched as the literal text the program receives.
It reads an extended glob such as `@(e|a)`, and a group attached to a word such as zsh's `core.(tok|x)en`, as part of its word, and also reads what is inside it as commands, since bash without `extglob` runs `!(cmd)` as a negated subshell.
Where the guard cannot evaluate a form exactly, an equivalence class, an extended glob or a zsh group, it reads it as matching more, never less.
A group attached to a word is part of that word even when it holds a blank, as zsh reads it, while an empty `()`, which defines a function, and a group after `=`, which assigns an array, are not; bash refuses an attached group that holds a blank as a syntax error, so reading it this way costs nothing under bash.
A group attached to a word that holds a quote, an escape or an expansion, such as `core.(tok|'')en`, or that is never closed, is refused as unreadable, and so is a group zsh reads as glob qualifiers that can run code: a group that ends the word and holds no `|` or `(`, or one that starts with `#q`, and that holds an `e` or a `+` before a name, such as `*(e:cmd:)` or `*(+fn)`.
A worker's word whose braces or globs reach more than 1024 paths is refused, since the guard cannot tell which files it reaches.
A worker's `Glob` is refused when its pattern, expanded and rooted at its path or the working directory, reaches a secret file on the written or the real paths, with its leading folders normalised and resolved to their real path (`SecretSearches`).
`GuardToolCall` keeps the home token, the primary launch key and its hand-over file, the tracker's keys file and every Claude login's credentials from a worker's shell, `Read` and `Glob`, and the home token, the primary launch key and its hand-over file, the tracker's keys file, every login's credentials and forge tokens from the primary unless the captain's word on the home, or a dialog answer for `touch-a-secret`, was given in that session.
A login's credentials are matched by the file's name, `.credentials.json`, whichever directory holds it, so the rule holds for a configuration directory the machine profile does not name; a worker's `Glob` is matched against the credentials of every login the profile names, `default` included, at the paths the worker runtime gives for them (`WorkerRuntime.credentialsOf`).
It refuses the primary an `AskUserQuestion` call that arrives with its answers or notes already filled in, because a dialog answer counts as the captain's word ([captains-word](captains-word.md)).
`HookFeeds` refuses the primary's shell any `edi hook` command, whatever its event, because only Claude Code feeds EDI's hooks, and a typed message or a dialog answer fed from the primary's shell would let made-up text pass as the captain's words ([captains-word](captains-word.md)).
`WorkerIdentity` refuses a worker's shell command that unsets or reassigns `EDI_TOKEN_FILE`, `EDI_ROLE`, `EDI_WORKER` or `EDI_TASK_ID`, which tell `edi` and the core which worker is calling ([api-access](api-access.md)): through `unset`; through `env -u`, `-i`, `-` or an assignment, in every option form `env` accepts, long names abbreviated, short options clustered and values joined or split by `-S`; through `exec -c`, which clears the environment, and `systemd-run`, which starts a command in a fresh one; through `env` driven by `xargs`, whose options or unset names may come from its input; through `export`, `declare`, `typeset`, `local`, `readonly`, `read`, `mapfile`, `printf -v` or a `for` loop, or through an assignment before a command or on its own; `ShellScript` reads those assignments, and the primary's environment stays its own.
It reads the names braces spread into, and takes an `unset` or a declaration whose braces make more than 1000 names or an empty one, which bash drops and zsh keeps, as a change to every variable.
For every session the guard reads the words the braces of a `find` spread into, so it sees a command `-exec` runs that way, and it refuses a `find` whose braces make more than 1000 words or an empty one as unreadable.
`GuardToolCall` keeps a worker's `Write`, `Edit`, `MultiEdit` and `NotebookEdit` calls inside its copy and task directory on real paths, and records every refusal of a worker as `ToolCallRefused` with its rule, never the command; every refusal, and every allowance on the captain's word, is also a rule firing ([rule-firings](rule-firings.md)).
It also refuses a worker any write under its copy's `.claude` directory, as written or on real paths, through those tools and through a shell (`SettingsWrites`): a redirection that writes a file, `tee`, `touch` or `truncate`, the destination of `cp`, `mv`, `install`, `ln` or `rsync`, and what a copy lands there as, `.claude` itself for a copy of a folder's contents, `mv` of `.claude` itself, `sed -i` and `perl -i`, read from their clustered short options so that an `i` inside an option's value, such as `perl -MList::Util=min`, edits nothing, while an option that takes only an optional value, such as `perl -0pi` or `perl -lpi`, keeps the cluster going (`InPlaceEditor`), `dd of=`, `git checkout` and `git restore` of a path under it, a `tar` extraction into the folder that holds it, and any destination word with a `$` it cannot read, after `$PWD` is read as the working directory; the sources of `cp -t` are not destinations, because a settings file there can switch off the hooks that guard it ([worker-sessions](worker-sessions.md)).
It judges writes only: a read there, through the file tools or a shell, passes, and so does running a program kept there; each path is read from the call's working directory, so a shell whose working directory lies under `.claude` still runs `pwd`, reads and leaves.
`StatusReports` lets a worker's plain `edi status` through every rule: one command, its program written as the bare word `edi`, with no redirection, substitution, assignment, input from a pipe, `$` in its words or word that starts with `@`, which `edi` reads as written and never as a file of arguments, so a worker whose other calls are refused can always report that it is blocked; a status command that does more is judged as any other command.
`LoneWaits` refuses a command that runs `edi wait` and anything else: a pipe, a redirection, `&`, `;`, `&&`, `||`, a second line, a subshell, a substitution, `bash -c`, `disown` or `nohup`; only `edi wait --follow` or `edi wait` alone pass, and the refusal names the Monitor tool as the one way to start the wake stream ([wakes-and-turn-end](wakes-and-turn-end.md)).
`GuardToolCall` passes the tool's name to `ShellGuard`, and `LoneWaits` refuses `edi wait --follow` alone in any tool but `Monitor`, because a stream that never ends prints into an output file nobody reads anywhere else; `edi wait` alone passes in `Bash` too, for where Monitor is unavailable.
Claude Code's `Monitor` tool runs its command in the same shell as `Bash`, so `GuardToolCall` reads a `Monitor` command as a shell command.
The worker's settings send `Bash`, `Monitor`, `Read`, `Glob` and the file-writing tools to the guard, the primary's `Bash`, `Monitor`, `Read`, the file-writing tools and `AskUserQuestion`.
`GuardToolCall` refuses the primary a file write, through those tools or a shell, inside a registered project's clone, its captain's checkout or an isolated copy under `guard.primary-project-change`, unless every place written is the isolated copy of the one task the primary took with `edi task take` on the captain's `do-it-yourself` word, still under way ([do-it-yourself](do-it-yourself.md)); the settings guard and this rule read a shell's writes alike (`WrittenPaths`).
`edi hook pre-tool-use` prints Claude Code's deny decision with the reason, and when the core cannot be asked exits with code 2, which refuses the call, except that the primary may run a plain `edi` command with no shell syntax other than `edi hook` (`PlainEdiCall`), ask the captain in a dialog that carries no answers or notes (`UnansweredDialog`), whose answer no hook can store while the core is down, and write a file with its file-writing tools (`FileWritingTool`), as it could before the guard judged them; `edi wait --follow` is not such a command, so a wake stream outside the Monitor tool stays refused while the core is down too.
A validation's reviewer passes through the same guard as a worker, and `ReadingPrograms` refuses under `guard.reviewer-reads-only` its every file write and every shell command that is not one of an allowlist of reading programs, or that writes a file ([validation-reviewer](validation-reviewer.md)).
A validation's end-to-end session passes through it as a worker does, and `EndToEndCommands` refuses on top, under `guard.end-to-end-publishes-nothing`, every git command but a read, the forge clients, every `edi` command but its report, every connector, every write of its file tools outside its worktree and its validation's directory, and every change to the variables that keep git and the forge logins away ([validation-end-to-end](validation-end-to-end.md)).

### The expansions and numbers it reads (proposed, not built)

This table is a proposal that waits for an answer: the lines above state what the guard does now.
It covers two classes of forms, how a parameter expansion is read and which words a shell evaluates as a number, and its rule for each form is one of two: `read`, with the exact reading, or `refused as unreadable`, under a rule of its own with its own message.
A form of these two classes that the table does not list is refused as unreadable.
Plain text is made of letters, digits and `_ . / : , + @ % = -`, and does not start with `=`.
Forms 1 and 5 read alike in and outside double quotes.
An example of every form was run in bash 5.2 and zsh 5.9, `watch` excepted, and each `read` gets a row in the harness for both shells.

| No | Form | Example | What bash does | What zsh does | The guard's rule |
|----|------|---------|----------------|---------------|------------------|
| 1 | a plain name, a digit, a special parameter, a length, or an element by number, `@` or `*` | `$x`, `${x}`, `${#x}`, `${x[1]}`, `${x[@]}` | puts the value there, split at blanks | puts the value there, unsplit, and counts elements from 1 | read: part of its word, with an unknown value |
| 2 | a default or an alternative of plain text, outside double quotes | `${x:-main}`, `${x-}`, `${x:+--all}` | puts the value or the text there, and runs it where the command starts | the same | read: the whole command, never a part of it, once with an unknown value and once with the text in its place; with two to four such forms in a command, every combination |
| 3 | an error text of plain text | `${x:?missing}` | puts the value there, or ends the script | the same | read: part of its word, with an unknown value |
| 4 | a prefix or suffix pattern, or in an argument a replacement, of plain text, `*` and `?` | `${x%.*}`, `${x##*/}`, `${x//-/_}` | puts the changed value there | the same | read: part of its word, with an unknown value |
| 5 | a part of the value by written numbers | `${x:0:7}`, `${x:2}` | puts that part there | the same | read: part of its word, with an unknown value |
| 6 | forms 2 to 4 in double quotes or a here-document, whose text may also hold blanks, separators, parentheses, `$name`, `${name}` and `$(...)` | `"${x:-not set; (none)}"`, `"${x:-$HOME/a}"`, `"${x:-$(pwd)}"` | takes the blanks, separators and parentheses as text, and runs what `$(...)` holds | the same | read: one word, as in forms 2 to 4, with the commands in `$(...)` judged |
| 7 | a replacement where the command starts, or in the text given to `eval`, `watch` or the `-c` of a shell | `${x/a/cmd}`, `eval "${x/a/cmd}"` | runs `cmd` when `x` is `a` | the same | refused as unreadable, `guard.unread-expansion` |
| 8 | a fifth form 2 in one command | `cmd ${a:-1} ${b:-2} ${c:-3} ${d:-4} ${e:-5}` | puts each value or text there | the same | refused as unreadable, `guard.unread-expansion` |
| 9 | a blank, a separator, a parenthesis, a `#`, a `<`, a `~`, a glob or a leading `=` in a default outside double quotes | `${x:-a b}`, `${x:-a;b}`, `${x:-(a)}`, `${x:-=ls}` | text, split at blanks | text, unsplit, a glob qualifier that can run code, or the path of a program | refused as unreadable, `guard.unread-expansion` |
| 10 | an expansion, a substitution or an arithmetic expression in a default outside double quotes | `${x:-$y}`, `${x:-${y}}`, `${x:-$(cmd)}` | runs `cmd`, splits the value | runs `cmd`, leaves the value whole | refused as unreadable, `guard.unread-expansion` |
| 11 | a quote, a backslash or a backtick inside `${...}`, anywhere | `"${x%'"'}"`, `${x:-"a b"}`, `"${x//\"/}"` | pairs single quotes in a pattern, and in a here-document takes them as text | ends the expansion at another `}` | refused as unreadable, `guard.unread-expansion` |
| 12 | a brace inside `${...}`, except around a plain name in form 6 | `${x:-{}`, `"${x:-${y:-z}}"`, `"${x:-{}}"` | ends at the first `}` | pairs a `{` outside double quotes | refused as unreadable, `guard.unread-expansion` |
| 13 | a default that is assigned | `${x:=main}` | sets `x` | the same | refused as unreadable, `guard.unread-expansion` |
| 14 | a subscript, or a part of the value, by anything but written numbers | `${x[i]}`, `${x[$i]}`, `${x:n}`, `${x: -1}` | evaluates it as arithmetic | evaluates it as arithmetic, or refuses it | refused as unreadable, `guard.unread-expansion` |
| 15 | a form one shell alone has | `${x,,}`, `${!x}`, `${x@P}`, `${(e)x}`, `${=x}`, `$=x` | `@P` runs commands held in the value, and the zsh forms are errors | `(e)` runs commands held in the value, and the bash forms are errors | refused as unreadable, `guard.unread-expansion` |
| 16 | a `$name` followed by `[` and anything but a written number and `]` | `$x[i]` | the value, then text | an element, its subscript evaluated | refused as unreadable, `guard.unread-expansion` |
| 17 | a command in braces | `${ cmd; }`, `${\| cmd; }` | an error in 5.2, and runs `cmd` in 5.3 by its manual, which is not probed here | an error in the version probed | refused as unreadable, `guard.unread-expansion` |
| 18 | a `$$` straight before `{`, `(` or, outside double quotes, `'` | `$${x` | the process id, then text | an expansion | refused as unreadable, `guard.unread-expansion` |
| 19 | a `${` never closed | `${x` | an error | the same | refused as unreadable, `guard.unread-expansion` |
| 20 | forms 1 to 5 in the text given to `eval`, `watch` or the `-c` of a shell, except a replacement | `eval ${x:-main}`, `bash -c "cd ${x}"` | runs the text with the value in it | the same | read: the whole text as commands, in every combination of form 2 |
| 21 | a default or an alternative of form 6 there, when its text is more than plain | `eval "${x:-true; cmd}"` | runs `cmd` | the same | refused as unreadable, `guard.unread-expansion` |
| 22 | an arithmetic expression of numbers, names, blanks, operators, paired parentheses, elements, forms 1 to 5 and `$(...)` | `$((n + 1))`, `((n > 0))`, `$(( $(date +%s) - start ))` | evaluates it, runs what `$(...)` holds, and sets the names it assigns | the same | read: the commands in `$(...)` judged, and each name it assigns taken as an assignment |
| 23 | a quote, a backslash, a backtick, any other brace, or a `#` before a name in an arithmetic expression | `$(( "1" + 1 ))`, `$(( '1' ))`, `((#n))` | takes double quotes off, and single quotes or the `#` are errors | takes double quotes off, single quotes are errors, and the `#` gives a character's number | refused as unreadable, `guard.unread-number` |
| 24 | a `((` whose parentheses do not pair up to a `))` | `((cmd); cmd)` | a subshell in a subshell | the same | refused as unreadable, `guard.unread-number` |
| 25 | the older arithmetic form | `$[1 + 1]` | evaluates it | the same | refused as unreadable, `guard.unread-number` |
| 26 | a word, in any place and for any program, that holds as text a name or one of `@*!?$-` straight before a `[`, and a `$(`, a backtick or a `${` with a blank or a `\|` behind it inside those brackets or behind a `[` never closed | `let 'x[$(cmd)]'`, `y='x[$(cmd)]'`, `printf %d 'x[$(cmd)]'` | runs `cmd` wherever the text is taken for a number or a name: 20 of the 115 places probed | the same, in 40 of the 115 places | refused as unreadable, `guard.unread-number` |
| 27 | an array element written in quotes as its own subscript that holds such a substitution | `x['$(cmd)']=1`, `x=(['$(cmd)']=1)` | runs `cmd` | the same | refused as unreadable, `guard.unread-number` |
| 28 | any other word, whatever program takes it for a number | `let n+=1`, `[ "$n" -eq 1 ]`, `printf %d "$n"`, `test -v x` | evaluates it and runs nothing from its text | the same | read: text, as for any other word |

`guard.unread-expansion` says: the command holds a `${...}` the guard does not read; put the value in double quotes with a plain default, or work it out on a line of its own.
`guard.unread-number` says: the command holds arithmetic or a subscript the guard does not read; write the number plainly, or work it out on a line of its own.
Form 26 judges the text and not the program, so it takes the place of the list of builtins in `EvaluatedSubscripts` and `PrintedNumbers`: the probe found places that list lacks, such as `OPTIND=`, `HISTSIZE=`, a name reference and a value put in a variable first.

Everyday lines this refuses:

- `echo ${BRANCH:-not set}`, `cd ${DIR:-$HOME}` and `ls ${DIR:-~/src}`: the same in double quotes is read, except that a `~` there stays text.
- `echo "${A:-${B:-c}}"`, a fallback behind a fallback, in or outside double quotes.
- `echo "${JSON:-{}}"`, `echo "${x:-'a'}"`, `echo "${line//\"/}"` and `echo "${x%$'\n'}"`, a brace, a quote or an escape inside the expansion.
- `: "${DIR:=/tmp/a}"`, a default that is assigned.
- `echo "${names[i]}"`, `echo "${names[$i]}"`, `echo "${sha:0:$n}"` and `echo "${x: -4}"`, an element or a part by anything but a written number.
- `echo "${name,,}"`, `echo "${name^}"`, `echo "${!name}"` and zsh's `${(f)lines}`.
- `eval "${CMD:-make build}"`, a default of more than one word that is run, and `bash -c "ls ${DIR//a/b}"`, a replacement in a text that is run.
- A command with more than four defaults.
- `echo $(( "$a" + 1 ))` and `echo $[a + 1]`.
- `((cd a; ls) | wc -l)`: a blank between the two parentheses is read.
- `awk '{n[$(NF-1)]++}' f`, `grep 'x[$(]' f`, ``node -e 'a[`k`]'`` and `git commit -m 'Judge x[$(cmd)]'`, a text that no shell evaluates there.

A throwaway script with these rules, run over the repository's 59 shell scripts, workflow steps and shell blocks, refused 3, for `${repository,,}`, `${!root_step_commands[@]}`, `${root_step_descriptions[number]}`, `${root_step_commands[number]//$'\n'/; }` and `${device:=cpu}`; a script run by its name is not read by the guard, so those keep running.
Of the harmless examples in the harness's tables, 20 of 108 become refused.

What the table does not settle, as on the branch's base:

- The guard never follows a value: `${x}cmd` runs `cmd` when `x` is empty, `$((y))` runs a command that `y` holds as in form 26, and only a value written out in one word of the command is seen, not one joined from two or read from a file.
- A text evaluated as a prompt or a word list, such as `PS4='$(cmd)'` or `compgen -W '$(cmd)'`, belongs to neither class.

## Why

The rules are plain Java tested in milliseconds over a hundred command shapes, and a refusal tells the caller what to do instead.
Matching the paths a word leads to, rather than its text, catches a glob, a doubled or dotted segment and a link the way the shell resolves them, while leaving a search of EDI's own source alone.
Reading globs with its own reader rather than Java's `PathMatcher` keeps bash's meaning of `[^x]`, `{m..o}` and a slash inside braces, and leaves no pattern the guard fails to read and so lets through.
Refusing at the match limit, rather than checking the first matches, keeps a wide glob from hiding the secret past the limit.
The primary keeps the match on a word's literal ending and the real-path check on its `Read`, without the path matching and its limit, because a wide glob over its own repository, such as `wc -l src/**/*.java`, must never be refused to it.
Failing closed keeps the invariants when the core is down, while a plain `edi up` lets the primary bring it back.
Failing closed on a `Read` is consistent with the guard refusing the primary's shell while the core is down.
Matching a `Read` on its real path closes a link a worker can make in its own copy to a secret file, as the write containment realises paths.

## Alternatives rejected

- Regular expressions over the raw command - quoting and nesting defeat them in both directions.
- Containing Bash writes by reading redirections and `cd` - a shell can write anywhere in too many ways; the brief states the rule and the file tools are contained.
- Leaving the keys file to a worker's shell for the project's own tracker tooling - the captain chose that a worker gets nothing for that tooling, and what needs the keys runs through the core or not at all ([worker-user](worker-user.md)).
- Running the landed-work test inside the guard - it fetches, too slow for every command, while the task's state already says whether its work landed.

## Consequences

- Good: a worker that reads its copy's `.claude` directory, or whose shell stands inside it, keeps its shell, and a read-only forge call is never refused as a merge.
- Good: a redirection before the program, such as `2>/dev/null pkill java` or `>.claude/settings.json echo`, and a write followed by `2>/dev/null`, are judged with the program they belong to.
- Good: a refusal tells the caller which act it judged and under which rule, so the caller can tell a misread from a rule it broke.
- Good: AT-30, AT-31 and the secret half of AT-06 pass for workers and the primary.
- Good: a worker's shell cannot type into the primary's pane through any tmux socket, so it cannot forge the captain's word with a tmux command the guard reads.
- Good: the primary's shell cannot feed `edi hook user-prompt-submit` or `edi hook post-tool-use`, so it cannot store a typed message or a dialog answer of its own making through a command the guard reads.
- Good: a `Read` of the keys file or the home token is refused to a worker and to the primary without the captain's word, also through a link, so AT-32 holds for the file tools.
- Good: a `Read`, a shell command or a worker's `Glob` that reaches any Claude login's `.credentials.json` is refused with the same reason and records the same event as the home token's, so no worker reads the credentials of the login it runs on or of another subscription's.
- Good: an `edi wait` sent into `/dev/null`, into the background with `&` or chained onto another command, and an `edi wait --follow` started with `Bash`, are refused before they run, so no wake is taken by a wait nobody reads.
- Good: a commit with `--no-verify` or `-n`, a push or merge with `--no-verify`, and a `-c` or `--config-env` override of `core.hooksPath` are refused, so AT-09 and AT-10 hold for a commit that asks to skip the hooks.
- Good: the real shell judges the guard's verdicts in the build, example by example ([guards-in-the-real-shell](guards-in-the-real-shell.md)).
- Bad: a command held in a variable's value that bash evaluates as arithmetic, such as `y='x[$(cmd)]'; echo $((y))` or `declare -i n; n='x[$(cmd)]'`, passes, since the guard does not follow values, and so does one in single quotes that an assignment's subscript or a substring's offset evaluates, such as `n['x[$(cmd)]']=1` or `${y:'x[$(cmd)]'}`, and one in an argument of a builtin `EvaluatedSubscripts` does not list.
- Bad: a default of braces in double quotes handed to `eval`, such as `eval echo "${x:-{}}"`, is refused, since the brace behind the value is taken for the end of a group.
- Bad: a command whose name an expansion gives, or that stands behind an expansion that gives nothing, passes, unless it is the plain default of `${name:-...}` or `${name:=...}` where the command starts.
- Bad: a command the guard cannot read is refused, while a process id, a branch or a hooks path reached through a variable or after a `cd` passes, and so does a secret reached through a variable other than `HOME` or `EDI_HOME`, after a `cd` or through `~-`, through the folder that holds it, such as `grep -r` over the state directory, or through a path a program builds at run time, such as `python3 -c` joining strings; the brief and the anchor state those rules.
- Bad: the guard resolves links as they stand before the command runs, so a link the same command makes and then reads through, such as `ln -s` to the state directory followed by a `cat` through it, passes.
- Bad: a quoted pattern a program expands itself passes as the literal text it is, and a `Glob` whose wildcard, rather than its leading folders, passes through a link to the state directory is matched on the written path only.
- Bad: `~name` for another user is left as written, since it names that user's home and not the captain's.
- Bad: a worker's glob or brace that reaches more than 1024 paths is refused wherever it points, and an unquoted `**` is walked as bash's `globstar` would, so a wide pattern over a large tree is refused until it is narrowed or quoted.
- Bad: the primary's shell is matched on a word's literal ending only, so a glob, a doubled segment or a link that reaches a secret passes for the primary.
- Bad: zsh's `EXTENDED_GLOB` forms, `^`, `~` and `#`, are left out; they are off by default, and a worker that switches them on reaches a secret through them.
- Bad: a worker's connector tools are not sent to the guard, and neither is `Grep` until EDI-113.
- Bad: a worker's shell can still start Claude Code on another login by naming that login's configuration directory, and so spend that login's subscription without reading its credentials; the guard has no rule on that, which is the same reach a worker has to any program.
- Bad: a worker's `Glob` is matched against the credentials of the logins the profile names only, so a search of a configuration directory the profile does not name lists its `.credentials.json` by name, though never its content.
- Bad: a denylist cannot fully contain an agent that runs as the captain's own user, whatever it matches: it keeps a misled worker from the secrets through the tools and commands it reads, and nothing more.
  Two stronger options stand for the captain to weigh: workers running as another operating-system user, so the home token, the keys file, EDI's home and the captain's tmux server are out of their reach; or tokens that grant no primary rights, so a home token a worker reads still cannot act as the primary.
- Bad: while the core is down the guard refuses every `Read` as it refuses a shell, so the primary brings the core back before it reads a file.
- Bad: while the core is down a worker's guard refuses every call, `edi status` included, which could not reach the core then either.
- Bad: a GraphQL document read from a file with `-F query=@file`, or a body sent with `--input`, is not read, so a merging mutation sent that way passes unless its endpoint is a merge endpoint.
- Bad: a GraphQL read whose comment names a merging mutation is refused, since the guard reads a comment as part of the document.
- Bad: a `Grep` of a secret file, or of a folder that holds one, still shows its lines; it is a known gap.
- Bad: a hooks path set through the `GIT_CONFIG_*` variables or `git config`, and `git pull --no-verify`, still skip the hooks; they are known gaps.
- Bad: workers run as the captain's own user, so a script file the guard does not open, or a program that speaks tmux's protocol to the socket itself, can still type into the primary's pane, and a worker may still kill a pane or, from inside such a script, the whole server on the captain's default socket; the guard is a denylist for a misled worker, not a boundary.
- Bad: a tmux command added in a later tmux, or an alias the captain's own configuration defines, is not in `TmuxCommandTable`, so a prefix of it may read as another command or as none; a `-S` path is compared on its real path after `$PWD` and `TMUX_TMPDIR` are read, so a hard link to EDI's socket under another name, or a socket path built in a variable, is not recognised as EDI's server.
- Bad: a worker that starts its own tmux server cannot give a new window a command either, since the guard cannot tell its own server from the captain's.
- Bad: another program that starts a command in a clean environment, such as `sudo`, `setpriv` or a container runtime, or a script file the guard does not open can still change a worker's identity variables; the `edi` command's own refusal in a worker's window is the second line ([api-access](api-access.md)).
- Bad: a write under `.claude` after a `cd`, by a program the guard does not read, such as `python3 -c`, `unzip` or `git switch` to a branch that carries one, or by a script file still passes, and a destination word holding any variable but `$PWD` is refused even where it leads elsewhere; the `disableAllHooks: false` the settings state is what keeps the hooks on even then, and it is a Claude Code precedence rule, verified on 2.1.312, that EDI relies on.

## When to revisit

When the captain chooses one of the stronger options above, or workers run as another user.

## How we got here

- 16/10/2026: slice S3 built the shell reader and the guard for workers.
- 17/10/2026: slice S8 armed it for the primary, kept secrets from a shell and guarded branch deletions.
- 26/10/2026: EDI-74 refused the flags and settings that skip the commit-msg and pre-push hooks.
- 27/10/2026: the pre-push hook's publish check refuses a SNAPSHOT version, so a refusal for a skipped hook names that check too (EDI-78).
- 27/10/2026: the guard refuses a `Read` of a secret file as it refuses a shell's read of it, and keeps the keys file from a worker's `Read` (EDI-80).
- 28/10/2026: the guard keeps a worker's shell from unsetting or reassigning the variables that say which worker is calling (EDI-122).
- 28/10/2026: the guard refuses a worker every tmux command that sends input to a pane, on any socket, and compares a socket path on its real path (EDI-123).
- 28/10/2026: the guard matches a secret on the normalised, glob-expanded real paths a shell word leads to, guards a worker's `Glob`, and states what a denylist cannot contain (EDI-124).
- 28/10/2026: the guard refuses a worker any write under its copy's `.claude` directory, after a verification showed a settings file there could switch its hooks off (EDI-125).
- 29/10/2026: the captain chose A for zsh's blank groups: an attached group is part of its word even with a blank, an empty `()` and a group after `=` are not, and a qualifier group that can run code is refused; the value after every letter of bundled short options is looked up as a path (EDI-124).
- 30/10/2026: the bypasses found after EDI-122, EDI-123 and EDI-125 landed are refused, the hooks call `edi` by its absolute path, and the records name what the guards still miss (EDI-138).
- 02/11/2026: the guard refuses `edi wait` with anything else, and reads a `Monitor` command as a shell command, after a second `edi wait` sent to `/dev/null` took a worker's question (EDI-158).
- 02/11/2026: the captain chose that `edi wait --follow` runs only under the Monitor tool, after a review showed a `Bash` stream in the background would print every wake into a file nobody reads, and `PlainEdiCall` stopped letting it through from `Bash` while the core is down (EDI-158).
- 02/11/2026: the guard refuses the primary a dialog to the captain that arrives already answered, since a dialog answer now counts as the captain's word (EDI-159).
- 03/11/2026: the guard refuses the primary's shell any `edi hook` command, after the review found it could store a dialog answer of its own making (EDI-159).
- 09/11/2026: the guard's rules joined the catalogue of every rule, and each refusal or allowance on the captain's word records a rule firing (EDI-164).
- 12/11/2026: the guard keeps every Claude login's `.credentials.json` from a worker's shell, `Read` and `Glob` and from the primary, as the home token is, after a second login on one machine added a second subscription's credentials (EDI-255).
- 13/11/2026: the guard judges what a command does: a read under `.claude`, from any working directory, and a read-only forge call pass, a redirection is read by its kind and with the command it precedes, each refusal names its act and rule, and a worker's plain `edi status` always passes, after a worker idled for forty minutes with even `pwd` refused (EDI-243).
- 18/11/2026: a validation's harness ran `tmux kill-server` under a `TMUX_TMPDIR` that did not exist and stopped the captain's own tmux server, so the guard refuses `kill-server` on every socket, and the validation pipeline's agent runs under the guard too (EDI-278).
- 02/12/2026: the reviewer of a validation only reads, so the guard lets its shell run only an allowlist of reading programs and refuses its writes, sharing with the settings guard the reading of the files a command writes (`FileWrites`) (EDI-145).
- 02/12/2026: the guard keeps `state/primary-launch.key` and the `state/primary-launch.handover` that `edi up` writes for the session to take the key from out of a worker's shell, `Read` and `Glob` and from the primary, as the home token is, since the core hands the launch key to any holder of the home token (EDI-315).
- 21/12/2026: the primary's file-writing tools reach the guard too, which refuses the primary a change to a project unless the captain's word lets it do that one task itself (EDI-433).
- 29/12/2026: a worker's shell is refused the tracker's keys file too, since workers get nothing for a project's own tracker tooling (EDI-317).
- 30/12/2026: an end-to-end session runs any program a worker may and is refused everything that publishes (D222 A, EDI-380).
- 30/12/2026: the guard splits the string of `env -S` by env's own rules (`EnvSplitString`) and reads what a `$'...'` word spells, refusing as unreadable an escape bash and zsh read differently, such as `\x{67}` or `\c`, and sees a variable changed by `read`, `printf -v`, `mapfile` or a `for` loop; it finds the command after a wrapper's options through one `OptionGrammar`, abbreviated, clustered and joined as the wrapper reads them, and spreads the braces of a `find` and of a variable's name (EDI-380).
- 01/01/2027: the real shell ran commands the workers' guard allowed, so the parser ends a here-document where the shell does and reads what runs inside a parameter or arithmetic expansion, an arithmetic command and an evaluated subscript ([guards-in-the-real-shell](guards-in-the-real-shell.md), EDI-522).
