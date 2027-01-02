# The headless browser: how Chrome and chrome-devtools-axi answer

Verified on WSL2 Ubuntu 24.04, 02/01/2027, with Chrome for Testing 149.0.7827.55 fetched by Playwright, Chrome for Testing 150.0.7871.24 fetched by Puppeteer, and chrome-devtools-axi 0.1.46, with `libnspr4`, `libnss3` and `libasound2t64` installed and no Google Chrome installed.

| Call | Result |
|---|---|
| `chrome --headless --dump-dom about:blank` | Prints `<html><head></head><body></body></html>` and exits 0, in one to two seconds, on both versions. |
| The same with `--user-data-dir <directory>` | Did not end within the time given, so `edi health` passes no such directory. |
| `chrome --headless --screenshot=<file> <sign-in link>` on 150.0.7871.24 | Writes the picture in about four seconds, before the console has read its data, so the page is empty; with `--virtual-time-budget=5000` it does not end, since the console keeps a stream open. |
| `chrome-devtools-axi open <url>` without an executable named | Fails with `BRIDGE_NOT_READY`, since it looks only for an installed Google Chrome. |
| `CHROME_DEVTOOLS_AXI_EXECUTABLE_PATH=<chrome>` | The page opens in that browser, and `screenshot <file>` then shows the console with its data. |
| `CHROME_DEVTOOLS_AXI_SESSION=<name>` | `open`, `screenshot` and `stop` use the browser of that session only. |
| `CHROME_DEVTOOLS_AXI_IDLE_TIMEOUT_MS=8000` | The browser was gone 14 seconds after the last command; EDI sets thirty minutes. |

The browser is found and started by `adapter.browser.WorkersBrowser` ([workers-browser](../decisions/workers-browser.md)).
