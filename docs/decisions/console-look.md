# The console keeps the approved dark skin, bundles its fonts, and fits the sitrep page on one laptop screen

**Kind:** Design

## Context

Two sitrep prototypes were compared and the captain approved one skin as it was; dark-mode browser extensions are off on localhost, so the page needs only to be dark-proof.
The prototype loaded its fonts from a public font service, while no hosted third-party service is added and the laptop sits behind a corporate proxy.
On the captain's 1920 by 1080 laptop screen, at 100% and 125% scaling, the first layout needed scrolling to show what needs a decision, what is ongoing and what is charted next.

## Decision

The console uses the approved skin: deep-space navy, an ion-blue signal colour, amber for anything waiting on the captain, green for nominal and red for trouble, with Exo 2, Inter and JetBrains Mono; dark only, its colour tokens fixed in `edi-console/src/styles.css`.
Dark-proofing is the `color-scheme` and `darkreader-lock` meta tags, `data-theme="dark"` and `:root { color-scheme: dark }`, and nothing more.
The console is a zoneless Angular application of standalone components driven by signals; the sitrep page is composed of `ConsoleHeader`, `AccessNotice`, `HudStrip`, `CaptainsList` with `DecisionCardView` and `StepEvidence`, `CheckedForYou` with `StepEvidence`, `OngoingList`, `ChartedList`, `ResearchDoneList`, `WaitingOnOthersList`, `StandingStillList`, `WaitsOnLabel`, two `ColumnBorderHandle`s and `SettingsPanel` with `PersonalityDesk` and `SpeechDesk`, with `TaskPanel` routed over it, every class prefixed `sr-`.
On every view the header takes a second row on windows of 1100 CSS pixels wide or narrower, since its tabs, the Bridge link, presence and clock no longer fit beside each other at 961 and below.
The 1100 is an estimate and not a measurement: it leaves room for the header's longest words, such as a speech error with its date.
The header's subtitle beside the EDI wordmark names the view on screen, as wide as its longest name, Sign in; the Sitrep, Fleet, Week and Landed tabs follow it in the mono face, the active one in ion, the Sitrep tab with the waiting count in an amber pill and the Landed tab with the count of what landed in a calm pill, while the presence sits beside the clock, so the tabs keep their place across views and on signing in.
Fleet is `FleetView` under the same header and `AccessNotice`: a `HealthStrip` of two panels, My session and Usage, above a grid of `WorkerTile`, as many beside each other as fit.
My session says with a green dot that the primary session is live and since when its `edi wait` runs, and in red that no `edi wait` runs while tasks are in flight; Usage holds a `UsageMeter` for the five hours and one for the week, each with its percentage and its reset, under the time of the reading, and both turn grey, with the words over ten minutes ago, when the reading is outdated, while a meter whose reset has passed turns grey alone and says reset at instead of resets at.
A tile leads with the work key and the title, which opens the task's Live tab, with the state as a pill beside it, then the model, the effort and the context, amber and marked high above 80%, and the last lines of the pane as `PaneLines`, which the Live tab renders its pane with too, cut at the tile's edge rather than wrapped.
A moment in the Fleet view carries its date when it falls on another day than the read, and its time alone otherwise.
Week is `WeekView`, a `WeekTable` of each task's active of wall-clock time per day and its week total, headed by the week's Monday with Week before and Week after steps that never pass the current week, then an `EffortTable` headed Cost per effort: a row per effort of the ship tasks whose cost was counted in the week, a note naming them ship tasks, a worker launched without an effort flag first as `no flag`, with its tasks, weighted worker tokens in total and per task, weighted pipeline tokens, review rounds, findings and findings per round, the figures right-aligned in tabular digits ([cleanup](cleanup.md)).
The bridge is `BridgeView`, which fills the window with `BridgeScene`, the still, the loop over it and the arrival on top, each cropped to cover the window, or with the plain dark background without media.
The arrival plays once and stays on its last frame until the loop shows, every clip is muted, and a reader who prefers reduced motion gets the still alone and fetches no clip.
At the lower left one quiet line in the mono face says the visor in words, "All is quiet", "Something waits on you" or "Work is under way", behind a short stroke in the visor's colour: ion-blue for the cyan of idle, amber for a question and the nebula purple for working.
The space above that line, in the same darkened band, stays free for the spoken replies ([speech](speech.md)).
The settings panel opens from a Settings latch beside the presence buttons, on the Sitrep view only, and sits above the HUD strip while it is open, pushing the glance down the page; the desks' sliders take the ion-blue fill up to the thumb's centre over a line-coloured track, and below 761 pixels the personality desk's sample moves under the sliders.
The browser tab shows EDI's mainframe hologram as an original drawing: a dotted sphere on a stem that flares to its base, with a flat ring just under the sphere, glowing ion-blue on a deep-navy tile.
`edi-console/public/favicon.svg` is the one drawing, sized to read at 16 pixels, whose dotted texture, latitude bands and stem rows are faint enough to merge into the glow there and show only at larger sizes.
Before every build `edi-console/render-icons.mjs` renders it with resvg into `favicon-32.png` and the 180-pixel `apple-touch-icon.png`, which `index.html` names beside the SVG; research boards stay in Lavish ([research-boards](research-boards.md)), so only the console's pages carry the icon.
The three font families are bundled from the open-source `@fontsource` packages, latin subsets of the weights used, and served by the core.
The page shows, while workers stand still on the usage limit, a notice in the ion-blue tone naming the moment the limit resets, then the HUD strip, then three columns side by side, needs your decision, at work and charted next with research done below it, then "Checked for you", folded and shown only while it holds a step ([captains-list](captains-list.md)), then a band of two blocks shown only while they hold something, waiting on others and standing still; recently landed is the `LandedView` at `/landed`.
Every column is as tall as its content and none scrolls inside itself, so the page scrolls instead.
The standing still block lists a handed-over ship without an open request as delivered, with the note on a request merged into another branch beneath it, and a merged or landed task, its badge green, amber for delivered, or red as not landed with what did not land beneath it; a changing task's badge and its reason are red too ([fleet-snapshot](fleet-snapshot.md)).
Every row carries a label of whom it waits on, before its badge (`WaitsOnLabel`): amber for you, green for a worker, blue for someone outside, grey for nobody, with a red stale mark beside it; its title gives since when, and below 561 CSS pixels the label and the badge wrap under the title so they never squeeze it.
From 1200 CSS pixels wide the columns sit on a grid of five tracks, `--needs-track`, a border, the at work column, a border and `--charted-track`: needs your decision starts at 36% of the row and charted next at 21%, about two thirds of its former share, and at work takes the rest.
Dragging a border (`ColumnBorderHandle`, a separator that the arrow keys also move) resizes the two columns beside it within bounds that leave at work at least a fifth of the row; `ColumnLayout` keeps the shares and whether charted next is folded in the browser's local storage under `edi.console.sitrep-columns`, a double click on a border restores its default, and the page renders with the defaults when the storage cannot be read or written.
Charted next folds into a 52-pixel strip that shows its count, and needs your decision becomes such a strip, saying nothing needs the captain, when nothing waits and nothing is left to tick ([captains-list](captains-list.md)).
From 1200 CSS pixels wide the task panel covers the at work and charted tracks and leaves the decision column beside it, at least as tall as most of the viewport; narrower, the panel takes the whole page.
Narrower, the list takes the left column and the other two stack on the right, and the borders are hidden; below 761 pixels everything is one column, and at phone width the gutters drop to 16 pixels with no horizontal scroll.
The charted list has no dispatch picker, because the console's only writes are answers, ticks, steps put back, re-checks, presence, the personality and speech ([console](console.md)).

## Why

The captain approved the look as is, the meta tags cost nothing, and bundling keeps every request on the loopback port, so the console renders the same offline, behind the proxy and on the desktop.
A tab with the hologram is found among many at a glance, and PNGs rendered from the drawing at build time can never drift from it.
The captain reads the sitrep to see what waits on them and what is underway, so those sections belong in one glance at both scalings.

## Alternatives rejected

- The other prototype's look - not chosen.
- Fonts from the public font service - a third-party request on every load, and fallback fonts behind a proxy that blocks it.
- Hiding sections until asked for, or equal-height panels - hidden work is easy to miss, and a short list would sit in an empty panel.
- One component for the whole page - the list and the columns would not be testable on their own.
- Columns capped to the viewport's height, each scrolling inside itself - the captain had to scroll inside the block he decides from.
- The game's own hologram image - a game asset, which no file of EDI may carry.
- PNG fallbacks exported by hand and committed - they drift from the drawing at its first change.
- A transparent icon without the tile - the ion-blue glow fades on a light browser tab.
- A second, simpler drawing for 16 pixels - two drawings to keep alike, when the faint detail already merges at that size.
- The header's second row only from about 870 to 1000 CSS pixels, where the Bridge link itself causes the sideways scroll - the page would still scroll sideways from 561 to about 870; the captain gave no reason of their own.
- No second row for the Bridge link, the header's rows left as they were - the sitrep page would scroll sideways from 561 to about 965 CSS pixels; the captain gave no reason of their own.

## Consequences

- Good: one visual identity for the console and the research boards, and each part of the page has its own tests.
- Bad: no light theme, about twenty font files in the build, and a long list makes the page scroll.
- Bad: the console's build depends on resvg, a native binary per platform, for two small images.

## When to revisit

When the captain asks for a different look, reads the sitrep on a screen of another shape, or the work board joins the console.

## How we got here

- 15/10/2026: the captain approved the dark skin.
- 17/10/2026: slice S7 ported the prototype into Angular components with bundled fonts, in two columns.
- 21/10/2026: the page was relaid in three columns above what landed so it fits one laptop screen, checked at 1920 by 950, 1536 by 730, 1280 by 720 and 390 CSS pixels ([docs/images/sitrep/](../images/sitrep/)).
- 27/10/2026: the personality desk opens above the glance from a latch in the header (EDI-98).
- 28/10/2026: the captain asked for a browser-tab icon after EDI's mainframe hologram; an original drawing became the SVG favicon with PNGs rendered from it, checked in light and dark browser tabs ([docs/images/sitrep/](../images/sitrep/)) (EDI-116).
- 03/11/2026: the header gained Sitrep, Fleet and Week tabs in the mono face, the active one in ion, the Sitrep tab with the waiting count in an amber pill; Fleet and Week are `EmptyView` until EDI-61 and EDI-62 fill them (EDI-58).
- 04/11/2026: the subtitle beside the EDI wordmark names the view on screen, Sitrep, Fleet, Week or Sign in, as the tab title does (EDI-58).
- 04/11/2026: the subtitle takes the width of its longest name, Sign in, and the tabs hold beside the brand with the presence beside the clock, so the tabs keep their place across views and on signing in (EDI-58).
- 04/11/2026: the task panel opens over the ongoing and charted columns from 1200 pixels wide, keeping the decision column in sight, and takes the page below that (EDI-59).
- 06/11/2026: the Week view fills its tab with the week's table and its steps between weeks (EDI-62).
- 20/11/2026: the Week view gained the cost and review yield per effort of the week's ship tasks below the week's table, and a work key in that table no longer breaks at its dash (EDI-97).
- 24/11/2026: the captain scrolled inside the decision block and could not see what stops a worker, so the deck became one list sized to its content, the columns lost their height cap and gained draggable borders whose widths the browser remembers, charted next narrowed and folds into a strip, and recently landed moved to its own LANDED tab; checked at 1280, 1920, 900 and 390 CSS pixels (EDI-330).
- 02/12/2026: the ongoing column gained a Finishing block for a delivered scout's report ready and a merged task, and a changing task and a merge that did not land turned red; checked at 1920 by 1080, 1536 by 864 and 390 CSS pixels (EDI-65).
- 15/12/2026: the Week view lost its Copy control, since the core alone books worked minutes, on the captain's word of 15 December 2026 (D188, EDI-161).
- 22/12/2026: the ongoing column became At work, research done moved below charted next, waiting on others and standing still took a band below the columns in place of the Finishing block, and every row gained its waits-on label; checked at 1920 by 950, 1536 by 730, 1280 by 720 and 390 CSS pixels (EDI-276).
- 23/12/2026: the Fleet view gained its health strip and worker tiles, checked at 1920, 1536, 1280, 900 and 390 CSS pixels wide (EDI-61).
- 29/12/2026: the Personality latch became the Settings latch, whose one panel holds the personality and speech desks, checked at 1280 and 390 CSS pixels ([docs/images/settings/](../images/settings/)) (EDI-466).
- 29/12/2026: the strip that replaces the list said everything was ticked off, although a decision answered or a request merged now empties the list with nothing ticked, so it says nothing needs the captain (EDI-458).
- 29/12/2026: "Checked for you" took its place between the columns and the band, checked at 1500 and 420 CSS pixels wide (EDI-458).
- 02/01/2027: the bridge view took its place behind a plain link after the tabs, and the header, which scrolled the page sideways between 561 and 870 CSS pixels without the link and up to 961 with it, takes a second row at 1100 and below; checked at 1920, 1536, 1280, 1101, 1100, 900, 800, 700, 600, 560, 390, 350 and 320 CSS pixels wide (EDI-446).
- 02/01/2027: the captain chose to keep the header's second row on every view, rather than only where the new link causes the scroll or not at all (D236 A, EDI-446).
