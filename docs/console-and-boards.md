# The console and research boards

## The EDI console

The core serves the EDI console on its own port, in the approved dark skin ([console](decisions/console.md), [console-look](decisions/console-look.md)).
`edi console`, run in the primary session, opens it in the browser through a link that signs in once, within two minutes, and the session lasts twelve hours ([api-access](decisions/api-access.md)).

```sh
edi console                                         # in the primary session: open the console in the browser, signed in
edi sitrep --board                                  # print the sitrep, then open its page in the console
```

The sitrep page shows the work as it flows: what needs the captain's decision, what is at work and what is charted next side by side, in one glance on a laptop screen, and follows every change as it happens ([fleet-snapshot](decisions/fleet-snapshot.md), [console](decisions/console.md)).
At work holds a card only while a worker or a validation pipeline runs on it; the third column holds Charted next and, below it, Research done, a scout's ready report with its next step, "promote its plan, or retire it".
Below the columns, Waiting on others lists every task that waits on a person or team outside, and Standing still the in-flight work nothing runs, such as a delivered request or a paused worker; what landed this week has its own tab, where a retired scout shows once as "research delivered".
Every card carries one label of whom it waits on: you, a worker, the named outside party, or nobody, and a card that has waited on nobody for longer than a day is marked stale.
The captain report and the session-start digest use the same groups and the same words.
Each task at work leads with its EDI or JIRA work key, shown once even when the title already starts with it, and a task without a key shows its title alone ([fleet-snapshot](decisions/fleet-snapshot.md)).

![The sitrep page in a 1536 by 730 viewport, a laptop screen at 125% scaling](images/sitrep/sitrep-1536x730.webp)

Every time the page shows is in the machine's own time zone, which the core names in the sitrep document, so the page and the command agree whatever zone the browser is in ([time-zones](decisions/time-zones.md)).
The Fleet view shows how EDI and its workers fare, read again every five seconds, and changes nothing ([console](decisions/console.md)):

- whether the primary session is live and its `edi wait` runs, in red when none runs while a task is in flight;
- the five-hour and weekly use with their resets and the time of the reading, in grey when that is more than ten minutes ago, and a limit whose reset has passed in grey by itself;
- a tile per worker with its state, model, effort, context, in amber above 80%, and the last lines of its pane; the title opens the task's Live tab.

The Bridge link after the tabs opens the bridge view at `/bridge`, a page for a second screen or an idle moment that fills the window with EDI on the bridge and holds no controls ([console](decisions/console.md)).
One quiet line says how the fleet stands, in the colour of the terminal's visor: cyan when all is quiet, amber when something waits on the captain and purple while work is under way, and it follows every change by itself.
The pictures and clips are the captain's own: `bridge.still`, `bridge.loop` and `bridge.arrival` in the machine profile name them inside the EDI home, and without them the line stands on a plain dark background ([configuration](configuration.md)).
The arrival plays once when the page opens, without sound, and a reader whose system asks for reduced motion sees the still alone.

The header clock reads as a stardate, such as "SD 2026.295 · 11:14 CEST", and on a screen 350 CSS pixels wide or narrower it keeps only the time.

Each decision card takes an option, the captain's own words, or both, and records them verbatim as the captain's answer; Reconcile asks the primary to re-check the decision against reality instead of answering it ([captain-decisions](decisions/captain-decisions.md)).
The Personality button in the header opens the personality desk above the sitrep: the Balanced, Plain and Demo presets, a slider from 1 to 5 for each of the nine scales, and a sample of good or bad news worded at the chosen levels ([personality](decisions/personality.md)).
Keep stores the levels exactly as `edi personality` or `/personality` would, so the page and the command always show the same personality; Undo goes back to what is kept.
The console opens through a once-only http address of the console that leads on to the sign-in link, handed to `cmd.exe /c start` from `/mnt/c` on WSL, so Windows' default web browser opens it, and to `xdg-open` on a Linux desktop, so the link never shows in the process list; elsewhere, or when that fails, the command prints the sign-in link instead ([console](decisions/console.md)).

Every new primary session opens the sitrep page in the browser by itself, signed in, as `edi console` does ([console](decisions/console.md)).
It opens once, at the launch of the session that holds the primary role or that a fresh `edi up` opened, and not for a standby session started any other way, a worker, or the same primary resumed, cleared or compacted.
A fresh `edi up` opens it even when an earlier session, such as one an outage left behind, still holds the primary role; who holds the role does not change.
When the browser cannot open it, the session starts anyway, and its digest names the console's address and `edi console` as the way to open it.
Every session's digest says in one line whether its start opened the page, and names `edi console` as the way to open it when it did not.
`console.openSitrepAtSessionStart: false` in the machine profile switches it off, and `edi up --no-board` leaves the page closed for that start, whatever the profile says.
`edi up --core-only` starts no session and opens nothing.

## Research boards

A scout writes its Lavish board in its task's directory, opens it with `lavish-axi`, and has EDI listen to it ([research-boards](decisions/research-boards.md)):

```sh
edi board arm "$EDI_HOME/data/tasks/<task-id>/board.html" --task <task-id> --link <url> --questions 3 --card card.json
```

The link is the one `lavish-axi` printed when the scout opened the board, and the count is how many questions the round puts before the captain ([research-boards](decisions/research-boards.md)).
A decision the board asks is a card on `--card`, in the format `edi decision raise` takes, with `question` naming the board question that answers it: the form's `data-lavish-question`, whose answer data is `{question, answer}`.
EDI raises the card on the scout's task and binds it to the board when it is armed, so the captain's choice there is his word for it, promote included ([research-boards](decisions/research-boards.md)).
`--bind D58,D59` binds decisions the primary raised already, which the board names by number.
A board whose text names an open decision by its D number must bind it, so a proposal about that decision, such as closing it as overtaken, is answered where EDI holds it; the arm is refused otherwise, naming the decisions to bind, and so is `edi board post`, which cannot bind them ([research-boards](decisions/research-boards.md)).
The count leaves out the card and the decisions the board binds, which wait as one line each under the board while it listens.
The board and every decision it binds wait on the captain as one item: they count once in the decision zone's header, and the sitrep page shows them on the board's row alone, never again as a decision card of their own.
The board waits in the decision zone of the report and on the sitrep page until a round of the captain's answers arrives; arming it again posts a new round.
A board's interactive parts are checked inside the Lavish review page at its link, where the board is sandboxed and cannot read its own frames, and not only on the file, where it can.
When the scout cannot arm it again, the primary posts the round instead; on a board whose session the captain ended, this arms it again with its open decisions once the scout's worker is gone:

```sh
edi board post "$EDI_HOME/data/tasks/<task-id>/board.html" --link <url> --questions 2
edi board show <task-id> [--round 2]                                  # what the captain answered, without delivering it
```

The core runs one `lavish-axi poll` per armed board and starts it again within 30 seconds if it stops ([research-boards](decisions/research-boards.md)).
Each round of feedback becomes one message in the scout's inbox, and a prompt that names a bound decision, in its context data as `decision` or by its card's `question` (with `option` or `answer`), or in words that begin with the decision's number such as `D58 A, ...`, answers that decision as the captain's word ([research-boards](decisions/research-boards.md)).
The answer chooses one of the card's options, or names in `overtakenBy` the decision that overtook it, which closes it as overtaken; a reply that does neither leaves the decision open and is refused, so the primary settles it in the chat.
In the same step the core replies on the board with how many answers arrived and which decisions they name, so the board stops showing Working... even when the scout has ended; when it cannot, the primary is woken with the board's name and file, and an answer the core cannot record wakes the primary with the board, the round and the captain's words ([research-boards](decisions/research-boards.md)).
A board stops listening when the captain ends its session or its task is cleaned up.

## The terminal background

[EDI-darkness.jpg](images/EDI-darkness.jpg) is EDI's face faded into the dark, 2752 by 1536 pixels, made as a terminal background.
It travels with the repository, so every machine that has the checkout has the picture.

A WezTerm background points at it from `wezterm.lua`, here with the checkout at `~/EDI`:

```lua
config.background = {
  {
    source = { File = wezterm.home_dir .. '/EDI/docs/images/EDI-darkness.jpg' },
    width = '100%',
    height = '100%',
  },
}
```
