# The console is an Angular single-page application the core serves, kept live by a signal stream and opened in the captain's browser by EDI

**Kind:** Architecture

## Context

The old harness rendered its sitrep board in an external board tool, and parsing answers back from it was a failure class of its own.
The captain wants the sitrep page at one glance, opened without hunting for a link in the terminal, signed in, at every new EDI session.
The core runs on WSL on the laptop and may run on a plain Linux desktop; only adapters start programs ([ports-and-architecture-rules](ports-and-architecture-rules.md)).
The reproducible build stamps every jar entry with the same date in 1980.

## Decision

The console is an Angular single-page application in `edi-console`, compiled into static resources that `edi-core` serves on its loopback port, with a sign-in page and the sitrep page ([console-look](console-look.md)).
The header's Sitrep, Fleet, Week and Landed buttons are tabs over four routed views, `/`, `/fleet`, `/week` and `/landed`, which the core serves as the console's page so an address opens its view and the browser's back button returns to the view before; the Sitrep tab carries the count of what waits on the captain and the Landed tab the count of what landed in the last seven days, from every view ([console-look](console-look.md)).
Every row of the sitrep page carries link chips from `TaskLinksQuery`, which builds one `TaskLinks` per task shown and `edi-sitrep.v1` carries under `links`, keyed by task: the work key, linked to the tracker through the `Tracker` port's `browseAddressOf` (the JIRA adapter's `<baseUrl>/browse/<KEY>`, none for EDI-native keys or no tracker), the request with its state and the running step of its run of record, or the stages its validation of record is at work in where EDI validates ([validations](validations.md)), the branch on the registry's forge (GitLab's `/-/tree/<branch>`, GitHub's `/tree/<branch>`), the task's latest board even after its round, its report and its decisions; a link it lacks is no chip.
A row's title opens the task's panel at `/task/<id>`, and each of its tabs has its own address, `/task/<id>/<tab>`, with a heading of the brief or the report as the address's fragment, such as `/task/<id>/report#after-the-merge`; the core serves both as the console's page too, so the address survives a reload: a child route of the Sitrep view, so the sitrep stays read beneath it, showing the task's facts and chips and tabs for its timeline, its decisions, its brief, its report and its answered board rounds; it reads `GET /api/tasks/<id>`, the detail `edi task show --json` prints, the two pages below and `GET /api/tasks/<id>/board`, the endpoint behind `edi board show`, and has no control that changes the fleet; Esc or its close control returns to the sitrep.
The panel's Live tab mirrors the worker's pane read-only: while the tab is open it holds `GET /api/tasks/<id>/live`, a server-sent event stream from `LivePanes` that captures the pane through `MirrorWorker` once a second, sends it as a `pane` event when it changed and a comment when it did not, so a closed tab is noticed within a second and its capture cancelled (`LivePaneStopped`), and sends `ended` and closes when the worker's window is gone; the tab renders the colour codes as styled text, never as HTML, beside the worker's model, effort, tokens, active time and any steer it has not yet read, and the context it uses on the pane's own status line; there is no input, since a worker hears the captain only through `edi steer` ([steering](steering.md)).
The Fleet view reads `GET /api/fleet`, which `FleetViewQuery` answers with each live worker's state, model, effort, context and the last twelve lines of its pane, the primary's health, and the latest usage reading; it only shows, and offers nothing that writes to a worker.
The primary's health is whether its session is live and what `PrimaryWaitQuery` says of its `edi wait` ([wakes-and-turn-end](wakes-and-turn-end.md)), and the context and the usage are what the sessions' status lines last brought ([primary-anchor-and-skills](primary-anchor-and-skills.md)).
The core judges, by the `Clock` port, what the page colours: a context above 80% is high, a reading older than ten minutes is outdated, a limit whose reset has passed has ended, which turns its own meter grey as an outdated reading turns both, and a wait is missing while a task is in flight and none is live.
The page reads the fleet every five seconds while the captain is signed in and the page is visible, and at once when it becomes visible; a read that fails takes the fleet off the page, so nothing old stands there as current, and the page says that the core is not answering, or, while the sitrep still answers, that EDI could not read the fleet, until the next read that succeeds; a worker's window that closes during its capture leaves only that tile without lines.
The header also holds one plain link to the bridge view at `/bridge`, a page without that header which fills the window with EDI on the bridge, for a second screen or an idle moment ([console-look](console-look.md)).
It reads `GET /api/bridge`, which gives the word of the state `ShowTheVisor` last found, never the speaking state or an expression the terminal shows for a while and never a second judgement of the fleet ([core-lifecycle](core-lifecycle.md)), and the address of each medium the machine profile's `bridge` section names and the EDI home holds ([machine-and-person-specifics](machine-and-person-specifics.md)).
`GET /api/bridge/still`, `/loop` and `/arrival` serve those files, whole or in the range the browser asks for, which a browser needs to start a clip again.
The page reads the bridge again after each reading of the sitrep, keeps the media it opened with so that the arrival plays once, and, while its stream is down, asks the core every three seconds until it fails to answer, so a page nobody touches says within seconds that the core is gone.
`GET /api/tasks/<task>/pages/report` and `/pages/brief` render the task's `report.md` and `brief.md` as a read-only HTML page for the captain's console session and the primary alone, with commonmark escaping any HTML in them and a content security policy that loads nothing, and give every heading the anchor `NoteHeadings` derives from commonmark's reading of the note, the text the heading shows numbered in the note's order by `HeadingAnchors`, which `DeliveryNotesQuery` hands the delivery note for its step rule to check a link against; the panel keeps those anchors when it shows the page, since the console's sanitiser drops them ([api-access](api-access.md)).
`GET /api/tasks/<task>/files/<path>` serves a file of the task's directory, read-only, under the same guard: `TaskFiles` refuses a path that leaves the directory, by `..` or by a symbolic link, a Markdown file is rendered as the pages are, and every other file is sent with a sandboxing content security policy; the console serves no file outside a task's directory.
The sitrep page reads `GET /api/sitrep` ([fleet-snapshot](fleet-snapshot.md)), and `GET /api/checked-for-you` only while "Checked for you" is unfolded ([captains-list](captains-list.md)), and posts answers, re-checks, ticks, his answers to an ask for his word and the steps the captain puts back under the captain's console session ([api-access](api-access.md), [captain-decisions](captain-decisions.md), [captains-list](captains-list.md)).
It also posts `POST /api/captains-look` when it opens, when its window regains focus and when its tab comes back into view, while the page is visible, so the core knows when the captain last looked ([captain-report](captain-report.md)).
Its header's Settings latch opens one settings panel above the sitrep, `SettingsPanel`, whose parts stand one under the other: Personality first, the personality desk, which reads and keeps the personality through `/api/personality`, the path `edi personality` takes ([personality](personality.md)), then Speech, the speech desk, which reads and keeps the speech settings through `/api/speech`, the path `edi speech` takes ([speech](speech.md)); each part reads again on focus while no change of its own waits to be kept, either part's Close closes the panel, and a later setting joins as another part of the same panel, never as a panel of its own.
`ConsoleStream` keeps one `SseEmitter` per open page and, on every `EventRecorded`, sends a `fleet` event carrying only the event's sequence, and the same event with one word when the presence, the speech or the visor changes, since those record no event; the page reads the sitrep again on every signal, on every reconnect and on focus, and every stream is completed when the core begins to shut down.
Every view reads the sitrep through one `SitrepReading`, and each reading counts onto the title of the view on screen, such as `(N) SITREP · EDI` or `(N) FLEET · EDI`, while N things wait on the captain, and the plain title while nothing waits; `Attention` raises one browser notification, in EDI's first person, for each decision or review that was not on the page before, and for each box of steps, of a merged delivery or of a ticket, that holds an open step not on the page before, one per box however many steps it holds, so a box is announced again only when a merge brings it new steps and never when it only turns from a delivery box into a ticket box or back, never for a quiet line, never for what it showed when it opened; it asks the browser's permission once, at the captain's first click on the page, remembers that it asked, and shows nothing without the permission.
`application.yaml` sends every console file with `Cache-Control: no-cache` and without `Last-Modified`, so the browser fetches it again on every load.
`OpenConsole` hands a sign-in link to the browser without putting it on any command line: `ConsoleHandOffs` keeps the link in the core's memory under a fresh random code and gives out the console's own address `http://127.0.0.1:<port>/hand-off/<code>`, which `CaptainsBrowser` opens.
That page answers its first request, within the link's two minutes, with a `303 See Other` to the sign-in link and `Cache-Control: no-store`, and every later request with a `404` saying it was opened already or has expired.
Beside Windows `CaptainsBrowser` opens the address through `cmd.exe /c start <address>` from `edi.console.windows-directory` (`/mnt/c`) when that exists, so Windows' default web browser opens it; else through `xdg-open <address>` when `edi.console.desktop-display` names a display; an opener gets 15 seconds, and one still running then counts as opened and is never stopped.
`edi console` and `edi sitrep --board` print only the console's address when the browser opened, and the sign-in link itself when nothing did, since the captain then has no other way to sign in.
`SessionStart.opensTheSitrep` holds for the launch of a new session that holds the primary role, or that a fresh `edi up` opened whatever its standing, and `OpenTheSitrepAtSessionStart` then opens the console unless the profile sets `console.openSitrepAtSessionStart: false` or `edi up --no-board` asked for none; the digest names where the page is, never the link, and a request for the page from the session after its first prompt opens it again ([opening-turn](opening-turn.md)).
`edi up` tells the core how it launched the session by starting `claude` through `env EDI_PRIMARY_LAUNCH=edi-up` (`edi-up-no-board` with the option), which `edi hook session-start` passes on as the `launch` query of its call, so a primary started any other way keeps the rule of the role; the digest always says in one line whether the start opened the page, and names `edi console` as the way to open it when it did not.
Research boards that scouts write stay in Lavish ([research-boards](research-boards.md)).

## Why

One origin and one port, no CORS, and answers going straight into the core's use cases, so an answer can never silently disappear after a reload.
A signal without a payload keeps the snapshot the only source of what the page shows, and a page that re-reads on reconnect cannot keep a stale view.
An http address opens in the browser Windows names for http, the captain's default web browser, whatever program the `.html` file association names.
A process list shows only the hand-off address, which leads on once and only while the opener's own browser has not yet followed it, and the link the transcript carries when nothing opened signs in once, within two minutes, from the captain's own terminal.
Opening the page from the core works however the session started, and the store's record of the session with Claude Code's `source` tells a new primary from the same one resumed or compacted.

## Alternatives rejected

- Keeping the sitrep board in the external tool - keeps the answer-parsing failure class.
- Pushing the whole document on every event, or polling - a page could show an older document, or read the store for nothing.
- Reading the Fleet view on the stream's signal alone, or a pane stream per tile - a pane's lines, a context and a usage reading record no event, so the tiles would stand still, and a stream per worker captures every pane once a second.
- Long caching of hashed bundles, or an `ETag` filter - more configuration for a saving loopback never shows.
- The link on the opener's command line, or through a helper's standard input - every user of the machine can read a process's arguments while the link lives, and a helper still hands the link to the browser on its command line.
- An owner-only hand-off page in the EDI home opened as a `file://` address - Windows opens a `.html` file with the program its file association names, which can be another browser than the default web browser, and that browser then spends the link.
- Leaving the link out of the transcript when nothing opened - the captain would have no way to sign in.
- `explorer.exe`, `xdg-open` first everywhere, or the opener chosen in the profile - fails even on success, opens a second Linux browser on WSLg, or a setting that can disagree with the machine.

## Consequences

- Good: an answer given anywhere shows on an open console within a moment, a console update shows at the next load, and the page appears without copying a link.
- Bad: a user of the machine who reads the hand-off address from the process list and follows it before the captain's browser does gets the sign-in link; the captain's browser then shows that the page was opened already, so the theft does not go unnoticed.
- Bad: a core restarted within the two minutes forgets its hand-offs, and an address opened after the restart leads nowhere.
- Bad: a core started without `WSL_DISTRO_NAME`, as a systemd unit may be, builds the plain Linux `file:` address on WSL too, which a Windows browser cannot open, unless the machine profile's `console.wslDistribution` names the distribution, which covers that start.
- Bad: the build needs Node to compile the console, a busy fleet makes every open page read the sitrep once per event, a visible Fleet view captures every live worker's pane every five seconds, and a session start waits up to 15 seconds for the browser.

## When to revisit

When the console must run without the core, more than a few pages stay open, the console is served beyond loopback, or EDI runs on macOS.

## How we got here

- 15/10/2026: the captain chose a single-page application served by the core; slice S0 shipped its skeleton.
- 17/10/2026: slice S7 built the sitrep page, the stream and opening through the Windows start command.
- 21/10/2026: the sitrep page opens at every new primary session, `xdg-open` serves a Linux desktop, and a browser that kept showing an old layout led to no-cache serving.
- 23/10/2026: a fresh `edi up` leaves one sitrep page open, since the opening turn names the page its session's start opened (EDI-43).
- 27/10/2026: at the captain's request the primary's first typed prompt clears the session-start mark, so a `/sitrep board` always opens the page and a fresh `edi up` may leave two pages open (EDI-101).
- 27/10/2026: the personality desk joined the sitrep page behind a latch in its header (EDI-98).
- 29/10/2026: the sign-in link reaches the browser through a short-lived owner-only hand-off page instead of the opener's command line, and the transcript keeps the link only when nothing opened (EDI-127).
- 03/11/2026: Windows opened the hand-off page's `.html` file in Edge while the captain's default web browser is Vivaldi, so the hand-off moved to a once-only http address of the console and the core no longer needs the distribution's name (EDI-169).
- 03/11/2026: the captain asked for buttons on top that open other views without crowding the sitrep, so the header gained Sitrep, Fleet and Week tabs with their own addresses (EDI-58).
- 03/11/2026: the captain keeps the sitrep page open as a panel and wanted to notice news without watching it, so the tab title counts what waits and a new decision or review raises a browser notification (EDI-63).
- 03/11/2026: the page held almost everything for one-click navigation without rendering it, so every row gained link chips and a task's report a read-only page (EDI-57).
- 04/11/2026: merging EDI-63 into the views, the count and the notifications follow the captain to Fleet and Week, counted onto the title of the view on screen (EDI-58).
- 04/11/2026: the captain's one-glance sitrep gained the task panel he chose in D41, opening over the right-hand columns at `/task/<id>` with the task's record, brief, report and board rounds, read-only (EDI-59).
- 06/11/2026: the Week view reads `GET /api/week`, the current week by default and the week its `from` names otherwise, and its address keeps the week shown (EDI-62).
- 06/11/2026: the task panel gained the Live tab, a read-only mirror of the worker's pane streamed while the tab is open, on the captain's Q3 A of the EDI-52 board (EDI-60).
- 18/11/2026: a session that finds an earlier one still holding the primary role, as after an outage, stands by and opened no page, so a fresh `edi up` opens it whatever the standing, `edi up --no-board` leaves it closed, and every digest says whether its start opened it (EDI-287).
- 24/11/2026: what landed recently moved from the bottom of the sitrep page to a Landed tab at `/landed` with its count, and the page ticks what is dealt with off the captain's list (EDI-330).
- 24/11/2026: a task waits on several decisions and holds at once, so the task panel lists every decision under its Decisions tab and every hold in its Held fact (EDI-87).
- 03/12/2026: the sitrep page tells the core when the captain looks at it, on opening, on focus and on coming back into view, so his last look is recorded (EDI-90).
- 07/12/2026: a request chip names the step or stages its run of record is at work in, so where EDI validates it names the validation's stages (EDI-149).
- 17/12/2026: a merge with 16 steps after it raised 16 notifications, so a merged delivery raises one for all its steps (EDI-396).
- 21/12/2026: a step after a merge had to point the captain to a section of its note or to a file, and no address opened either, so the note's headings carry anchors, the task panel names its tab in its address, and the console serves a file of a task's directory; the core reads the distribution's name again, from the machine profile or else from WSL, only to build an address the captain copies (EDI-398).
- 21/12/2026: the deliveries of one ticket gather into one box, which raises one notification, and its quiet line none; a box is announced by the open steps it holds, so a delivery box that becomes a ticket box, or back, is not announced again (EDI-397).
- 23/12/2026: the Fleet view shows the workers, the primary's health and the usage from `GET /api/fleet`, read every five seconds while visible, because what it shows records no event (EDI-61).
- 29/12/2026: the Personality latch became the Settings latch, whose one panel holds the personality desk and the speech desk as its two parts, checked at 1280 and 390 CSS pixels ([docs/images/settings/](../images/settings/)) (EDI-466).
- 29/12/2026: the steps the primary checked for the captain are shown with no limit of days, so the sitrep page reads them apart from its document, from `GET /api/checked-for-you`, only while their section is unfolded (EDI-458).
- 02/01/2027: EDI is seen in full on a page of its own at `/bridge`, since the captain decided against showing the body on the page he decides from (EDI-446).
- 02/01/2027: the bridge view shows the visor's state and never an expression of the terminal (EDI-562).
- 02/01/2027: the bridge view keeps showing the state beneath while the terminal shows EDI speaking (EDI-527).
