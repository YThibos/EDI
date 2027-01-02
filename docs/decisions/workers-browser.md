# A worker is launched with the machine's own headless browser, and a script signs it in to a throwaway console without handing it a launch key

**Kind:** Design

## Context

Workers handed over pages they had not seen, because no browser would start on the machine, so those looks became steps for the captain.
A browser fetched by Playwright or Puppeteer lay in the user's cache, but the system libraries it needs were missing, and once they were there `chrome-devtools-axi` still found no browser, since it looks only for an installed Google Chrome.
Workers on one machine also shared its one default browser session.
A worker that changes the console needs a core of its own to look at, and that core's console opens only with its primary launch key, which the pre-tool guard keeps from a worker by the file's name, whichever home holds it ([pre-tool-guard](pre-tool-guard.md)).
A core started by hand for a look also reaches for the captain's browser, the workers' tmux server and the Claude logins unless each is pointed elsewhere.

## Decision

`WorkersBrowser` finds the browser: `google-chrome`, `google-chrome-stable` or `chromium` on the core's `PATH` (`edi.machine.path`), then the newest whole Chrome that Puppeteer fetched into the user's cache, and then the newest that Playwright fetched there (`FetchedBrowsers`, `edi.workers.browser-caches`).
`LaunchWorker` names it in every worker's environment as `EDI_BROWSER`, and to `chrome-devtools-axi` as its executable, with a session named after the task and a stop after thirty minutes without a command; a machine without a browser launches its workers without these variables.
`edi health` asks `GET /api/workers/browser`, which starts that same browser once, headless, on an empty page (`Program.CHROME`, owned by `adapter.browser`), and prints a line only when there is none or it does not start, with the browser's own first complaint, such as the library it misses; its exit code does not change.
The brief of a ship that is delivered by a request asks the worker to look at a change a person can see in that browser, with invented data only, to keep screenshots of it in the task directory and to name their files in the delivery note ([worker-brief](worker-brief.md)).
No worker posts a picture, since a worker holds no login to the forge ([worker-user](worker-user.md)).

`ops/throwaway-console.mjs <directory>` starts the core built in the checkout, or the one `--core` names, in a home it makes inside that directory, and prints a link that signs in to its console once.
It uses only the launch key of the home it made, which it never prints, and it reads no home from its environment, so it cannot be pointed at the real one.
It hands the core a short list of variables and none of the worker's own, a tmux socket of its own, a home directory of its own, no Claude Code, and no browser to open.
`SIGUSR2` prints a new link, and stopping the script, or a core that fails, stops the core and deletes the home.
The guard stays as it is: a worker's shell, `Read` and `Glob` are refused every launch key file, that of a throwaway home included.

## Why

Finding the browser where the usual tools already put it leaves nothing for a worker to prepare, and nothing for EDI to download or keep.
Puppeteer names a release by its Chrome version and Playwright by a revision of its own, so the two cannot be compared, and a fixed order between them is predictable.
Starting it is the only check that proves its libraries are there, and checking the very browser the workers are given keeps `edi health` honest.
A worker that never needs the key needs no exception in the guard, and an exception for files in a worker's own places would let a copied state directory be read.
One script that closes off the captain's browser, tmux server and logins is safer than each worker remembering to.
The delivery note names the pictures, so whoever reads the request knows what was looked at and which file shows it.

## Alternatives rejected

- An exception in the guard for a launch key inside the worker's copy or task directory - the real key could be copied there with its directory and then read.
- EDI keeping its own copy of a browser or of its libraries - a download to pin and update for something the system's packages give.
- Starting the browser at every launch - a second added to each launch for what `edi health` answers.
- `PUPPETEER_EXECUTABLE_PATH` or `CHROME_BIN` in the worker's environment - a project's own tests would run on another browser than the one they pin.
- A setting in the machine profile that names the browser - nothing needs it while the usual places hold one.
- The bound account's token in the worker's command, as EDI's own calls carry it - the guard keeps every forge token from a worker.
- A login for the worker, so that it posts the pictures itself - a worker keeps no forge access ([worker-user](worker-user.md)).
- EDI posting the pictures in the same change - the publish check cannot read a picture, so the core posting one is an item of its own.

## Consequences

- Good: a worker proves how a page looks before its done, instead of leaving the look to the captain.
- Good: two workers never share a browser session, and a browser left open stops by itself.
- Bad: no picture reaches the request, so a reader opens it from the task directory.
- Bad: nothing checks what a picture shows, so the brief asks for invented data only.
- Bad: a script is beyond what the guard reads, so a worker could still write one that reads a key; the boundary for that is the separate worker user ([worker-user](worker-user.md)).
- Bad: once workers run as another user, the browsers in the person's cache are out of their reach, and one must be installed for every user.

## When to revisit

When workers launch as the worker user, or a worker needs a browser other than Chrome.

## How we got here

- 23/12/2026: research found that 20 reports named a browser that would not start or a page that went unseen, and the captain chose to install the three missing system packages (EDI-458).
- 02/01/2027: with the packages installed, workers were given the browser, the throwaway console and the request for screenshots, and `edi health` says when no browser starts (EDI-458).
- 02/01/2027: a worker holds no forge login, so it keeps its screenshots in the task directory and names them in the delivery note, as the captain chose, with the core posting them left to an item of its own (EDI-318).
