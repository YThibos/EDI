# Speech is a program of its own behind the seventh port, started by the core while speech is on, spoken to over a Unix socket and restarted at most once a minute

**Kind:** Architecture

## Context

The research of EDI-418 settled that EDI speaks in a small Java program of its own, started by the core, with no Python on either machine and nothing said leaving the machine; the captain promoted its plan on 23 December 2026.
EDI-463 built that program's voice: one sentence in, its samples out, in the settled character ([speech-program](speech-program.md)); the speech files come from their own install ([speech-install](speech-install.md)).
The core must now start the program, hand it a text, stop it at once, and know its state, while a crash or a stall of the program never touches the core or the text reply.
A model and a sound server cannot run inside a fast test, and the gate that speaks finished replies ([speaking-finished-replies](speaking-finished-replies.md)) needs a fake to prove each silent case, which is the kind of boundary that earns a port ([ports-and-architecture-rules](ports-and-architecture-rules.md)).
The two machines differ: the desktop speaks from its graphics card at normal priority, the laptop from its processor at the lowest priority, where a reply not ready within ten seconds is dropped.

## Decision

The port and its adapter:

- `Speech` in `application.port` is the seventh port: `speak(SpokenReply, Delivery)`, `stop()`, `state()`, which asks the program, `lastKnownState()`, which does not, `isReading()`, which asks whether a text is being read or waits for the program to load, and `switched()`, which never throw; a failure of speech only changes the state.
- `adapter.speech.LocalSpeechProgram` implements it, owns `Program.SPEECH` and the choice of player, and is the one class that starts, ends and restarts the program; `SpeechConnection` carries its requests.
- `SpeechState` holds a `SpeechCondition`, `OFF`, `STARTING`, `IDLE`, `SPEAKING`, `DROPPED` or `ERROR`, the time the core first saw it, and for a dropped text or an error the words that say why; the time stays while the condition and its words stay.

The switch and the machine:

- Speech is on only while `speech.enabled` is `true` in the home's `config/personal.yaml`, so it is off until something switches it on and an update changes nothing by itself; `PersonalConfiguration.speech` reads it, with the kinds of reply read aloud ([speaking-finished-replies](speaking-finished-replies.md)) and the delivery, at every use.
- The file is the switch's one source of truth: `edi speech on` and `off` post to `/api/speech`, where `ChangeSpeech` has `PersonalConfiguration.changeSpeech` write `speech.enabled` into the section where it stands, keeping the section's other keys and the rest of the file as written, though not the comments inside the section, and `edi speech show` reads the file and the state, so the command and the file never disagree and a hand edit counts as much as the command.
- `LocalSpeechProgram.keepToTheSwitch` follows the switch when the core has started and every five seconds (`edi.speech.round`): it starts the program when speech is on, asks a running program for its state, and ends it when speech is off, and the core ends it when it stops.
- `edi speech on` and `off` call `Speech.switched`, which forgets the failures counted so far and follows the switch at once, so `edi speech on` starts the program again even after speech gave up.

The settings:

- How speech sounds is the captain's taste, kept beside the switch in the same `speech` section, written by the core alone and read at every use; the domain's `Delivery` holds it, and `Delivery.SETTLED`, the voice the research settled ([speech-program](speech-program.md)), stands for every setting the file leaves out, so a home that sets nothing sounds as before.

| Setting | Means | Range | Settled |
|---|---|---|---|
| `voice` | Kokoro's British voice, `SpeechVoice` | `bf_alice`, `bf_emma`, `bf_isabella`, `bf_lily`, `bm_daniel`, `bm_fable`, `bm_george`, `bm_lewis` | `bf_emma` |
| `speed` | Kokoro's speed | 0.5 to 2 | 0.9 |
| `melody` | how far the pitch moves around each sentence's middle | 0 to 3 | 1.7 |
| `pitch` | semitones, negative down, the formants kept | -6 to 6 | -2 |
| `effect` | the effect's strength | 0 to 2 | 1.5 |
| `character` | the effect's mix, `EffectCharacter` | `even`, `circuitry`, `room` | `room` |
| `longestSpoken` | characters of a reply spoken before it is cut ([spoken-text](spoken-text.md)) | 100 to 10000 | 600 |

- The ranges are the program's: Kokoro speaks between half and twice its speed, WORLD shifts the pitch by half an octave either way with the formants kept, the effect's strength is the research's scale from none to twice its strong, the melody runs from flat to three times its spread within its held limits, and the cut stays between a sentence and about ten minutes.
- A value outside its range, or a voice or character not named, is refused with words that name the range, such as "Speech's speed runs from 0.5 to 2, not 3.", before anything is written (`SpeechRange`, `SpeechChange`); a hand edit outside its range makes the file unreadable to speech, as any other invalid value does, while `edi speech off` still writes the switch.
- `edi speech set <setting> <value> ...`, the `/speech` skill and the console's Speech part post the change to `/api/speech`, and `PersonalConfiguration.changeSpeech` writes only the settings it names into the section, so a setting never changed stays out of the file and keeps following the settled voice.
- `edi speech sample [<setting> <value> ...]` and the console's "Hear a sample" post to `/api/speech/sample`, where `SpeakTheSample` speaks one fixed invented sentence in the kept delivery with the given settings on top, without keeping them; it is refused while speech is off.

A change reaching the program:

- Every `speak` request carries its delivery, the voice, speed, melody, pitch, effect strength and character, and the program speaks that text in it; the longest spoken length is applied by the core before the text is sent.
- So a changed setting holds from the next reply, read when the turn ends, and survives a restart of the core because it is in the file; it never restarts the program.
- It costs nothing a reply would not pay: Kokoro's style for a voice not yet used is read once from the voices file, about half a megabyte, and kept for the program's life, and the speed is an input of every run of the model; the pitch, the melody and the effect are worked out afresh for every sentence anyway.
- A text the program holds while it loads keeps the delivery it was sent with.
- The machine profile's `speech` section says how the program runs, read as `MachineProfile.speechMachine` into `SpeechMachine`:

| Setting | Means | When absent |
|---|---|---|
| `device` | `cpu` or `cuda` | `cpu` |
| `threads` | the threads the model runs on | 4 |
| `priority` | the program's nice level, 0 to 19 | 0 on `cuda`, 19 on `cpu` (`SpeechDevice.usualPriority`) |
| `staleAfter` | how long a text may wait for its first audio before it is dropped | `PT10S` |
| `player` | `pulse`, the PulseAudio client, or `windows`, the Windows sound player | `pulse` |

The program's start and end:

- The core starts `edi-speech` from beside its own executable, or from `edi.speech.program` where that names one, in the home, through `ExternalPrograms.startInTheBackground`, which runs it under `nice -n <priority>` and appends its output to `state/logs/speech.log`; its arguments are `--home`, `--device`, `--threads`, `--stale-after` and `--player`.
- The core keeps the program's standard input open and the program ends when it closes, so a core that dies takes its program with it.
- The core ends the program with SIGTERM and kills it after five seconds (`RunningProgram.end`); the program is built with `--install-exit-handlers`, so its shutdown hook stops the player and removes its socket.

The socket:

- The program listens on `state/speech.socket` in the home, removes a socket left behind before it binds, and makes it readable and writable by its owner alone, inside a state directory that is its owner's alone too ([machine-and-person-specifics](machine-and-person-specifics.md)).
- One request per connection: a line of JSON, `{"command":"speak","text":"...","delivery":{"voice":"bf_emma","speed":0.9,"melody":1.7,"pitch":-2.0,"effect":1.5,"character":"room"}}`, `{"command":"stop"}` or `{"command":"state"}`, answered by one line, `{"state":"idle|speaking|dropped|failed","words":"...","spoken":<texts spoken to their end>}`; a speak request without its delivery, and anything else, is answered with `refused`.
- `SpeechConnection` gives each exchange two seconds.
- While the program loads and has not yet answered, the core holds the latest text it was given to speak, and hands it over at the program's first answer unless it has waited longer than the machine's `staleAfter`; a message the captain types, which stops speech, and switching speech off drop it.

Speaking:

- `Speaker` speaks one text at a time, and a new text stops the one playing before it begins; a text with no sentence in it only stops.
- `Sentences` splits the text after each `.`, `!` or `?`, with any closing quote or bracket, and `Recital` speaks them on two virtual threads: one prepares a sentence while the other plays the one before, handing it over through a `SynchronousQueue`, so the program is always exactly one sentence ahead, and 0.28 s of silence lies between sentences.
- The engine speaks one sentence at a time across texts, so a stopped text's sentence in preparation finishes before the next text's first, and is then discarded.
- When a text's first audio is not ready within `staleAfter` of its arrival, the text is dropped and the state says `dropped` with the limit, until the next text.
- `SpeechPlayer.PULSE` starts one `pacat` per text, raw 16-bit mono at 24 kHz with a 50 ms latency, and writes each sentence to its input; stop kills it, and PulseAudio drops what the stream still held when its client goes.
- `SpeechPlayer.WINDOWS`, the configured fallback, runs `powershell.exe` with `System.Media.SoundPlayer` once per sentence, reading a WAV from its input; stop kills it, which ends the Windows process too.
- Each text's end, spoken, stopped, dropped or failed, is one line of the program's log.

Failures:

- An end of the program the core did not ask for, a start that fails, a program not installed, and a program that does not answer within two minutes of its start, each count as a failure, and the state turns to `ERROR` with its words.
- A running program that stops answering, and a switch the core cannot read, turn the state to `ERROR` too, without counting as a failure.
- The core logs an error once, when the state enters it, with its words and the path of the program's log, however many rounds and questions see it again.
- Every change of the state publishes `SpeechChanged`, on which the console stream signals the sitrep page to read again; the sitrep reads `lastKnownState`, the state the round and the last exchange saw, so a stalled program never holds it up, while `edi speech show` asks the program; `ConsoleSitrep.speech` shows the state as off, idle, speaking or error, `STARTING` and `DROPPED` as idle with their words (`SpeechWords`), and the header shows it beside the presence with the time it was entered, and its words on hover.
- While the program speaks, `FollowASpeechToItsEnd` asks for its state every quarter of a second, through the port and so under the adapter's one lock, until the speech has ended; the terminal's visor shows the speaking state for exactly that long ([core-lifecycle](core-lifecycle.md)), and nothing is asked between the rounds while nobody speaks.
- `SpeechChanged` is published once the new state is the one `lastKnownState` gives, so whoever hears of a change reads the state it tells of.
- `SpeechRestarts` holds the rule: a start comes at most once a minute after the last, three failures in a row leave speech off until `edi speech on`, or a hand edit of the switch off and on again, and a text spoken to its end, as the program's `spoken` count shows, starts the count again.
- The round notices an end of the program within its five seconds, and an exchange at once, so every change to the adapter's state happens under its one lock.

Installing:

- `ops/install.sh`, and so `edi update`, installs `edi-speech` beside `edi` and `edi-core` in `EDI_BIN` and its libraries in `EDI_BIN/lib`, each library written under a temporary name and renamed into place, so a running program keeps the libraries it has mapped.
- The speech files stay with `ops/speech/install.sh` ([speech-install](speech-install.md)).

The graphics card's memory:

- ONNX Runtime's arena on the card grows with the longest sentence the program has spoken and never shrinks: about 760 MiB after short sentences and about 1,270 MiB after one of 3.6 s ([speech-program](speech-program.md)).
- The program stays loaded while speech is on, so it holds the high-water mark of the longest sentence since its start, for as long as it runs; the memory comes back only when the program ends, when speech is switched off, the core stops, or the program is restarted.
- A finished reply is cut at its cap, 600 characters by default, before it is spoken ([spoken-text](spoken-text.md)), and Kokoro speaks at most 510 tokens in one batch, so the arena has a ceiling; the desktop's use and the laptop's measurements (EDI-467) will show where it settles.
- Measured on the desktop's card with a stand-in player (EDI-490), the program holds about 765 MiB after a short sentence, about 1,280 MiB after 10,000 characters of prose in 112 sentences, the longest of 146 characters, and about 2,300 MiB after a run of 1,000 characters or more with no sentence end, which is the ceiling: 10,000 such characters hold no more than 1,000.
- Such a run is prepared whole before its first audio, which came after 9.6 s for 1,000 characters and 27 s for 3,000 on the card, so a run much past 1,000 characters is dropped at the desktop's ten seconds, whatever the cap.

## Why

A program of its own keeps ONNX Runtime, its native crashes, its memory on the card and its load out of the core, and lets it run at its own priority, which the research measured as the difference between prompt speech and a starved one on a busy machine.
A warm program answers in milliseconds where a program per text would pay its cold start, 1.4 to 1.8 s idle and up to a minute under load, on every reply.
A socket lets the core speak, stop and ask from any thread at any time, and lets a test or a later command ask the same way.
A port is the boundary where the real thing cannot run inside a fast test, and the gate of EDI-465 proves each silent case with a fake that records what was spoken.
Preparing exactly one sentence ahead lets the first word come as soon as the first sentence is ready while keeping one sentence of work at most to throw away on a stop.
Killing the player is the only stop that is immediate: a player told to stop politely would first play what it already holds.
Restarting at most once a minute, and giving up after three failures in a row, keeps a program that crashes at load from spinning while one crash in an evening still heals itself.
Closing the program's input when the core goes needs no polling and no process id to trust, and works however the core ends.
`nice` sets the priority for every thread of the program before its first one starts, where Linux sets a nice level per thread once a program runs.
The switch and the delivery are the captain's taste, which the core writes from `edi speech` and the console's settings, while the device, threads, priority, limit and player are facts of the machine, written by hand.
Sending the delivery with every text keeps the core the one reader of the captain's taste and the program free of any file but its speech files, and lets a change hold from the next reply without a restart, which would cost the program's cold start, 1.4 to 1.8 s idle and up to a minute under load.

## Alternatives rejected

- Speech inside the core - ONNX Runtime and the card's memory would live in the core for its whole life, and a native crash would take it down ([speech-program](speech-program.md)).
- A program per text - its cold start on every reply.
- A concrete class instead of a port - the gate's tests would need the model and a sound server.
- The program's standard input and output as the only channel - one caller only, and no way to ask the state but through the core's own pipe.
- `paplay` with a file per sentence - a process start and a gap between sentences.
- Preparing the whole text before playing - the first word would wait for the last sentence.
- Restarting at once after every end - a program that crashes at load would restart without pause.
- Acting on the program's end the moment it comes - a second path that changes the adapter's state outside its round and its lock, for a gain of at most five seconds.
- The program telling the core when a text ends - a request held open beside the others, with a thread and a patience of its own, for a gain of at most a quarter of a second.
- A shorter round for everything - it would read the switch and wake the core all day, while only a speech under way needs a closer look.
- The program lowering its own priority - Linux would lower only the thread that asked.
- The switch in `machine.yaml` - the file is written by hand, and the switch is the captain's choice that the core writes.
- The switch kept by the command in the store - the command and the file could disagree, and a hand edit would no longer count.
- Installing the libraries in place - `install` would overwrite a library a running program has mapped.
- The delivery as arguments of the program, restarted on a change - a cold start for every change, and a reply sent meanwhile held or dropped.
- The program reading `personal.yaml` itself - a second reader of the captain's file, and a change seen only at its next read.
- Writing every setting on a change - the file would freeze the settled voice in values the captain never chose.

## Consequences

- Good: a crash, a stall or a missing program leaves the core and the text reply untouched, and the state says what happened.
- Good: stop and a new text cut the audio at once: on a null sink of the desktop's sound server the server stopped feeding the sink within 7 ms of the stop over ten rounds, and the sink then held at most its 12.5 ms, while the stream's own 37.5 ms were dropped with the client; the laptop drops a text that comes too late instead of speaking it a minute later.
- Bad: speech switched on by hand in the file starts up to five seconds later, and a hand edit off and on again within one round is not seen; `edi speech on` and `off` act at once.
- Bad: a text sent while the program still loads waits for the round that sees its first answer, up to five seconds after the program is ready, and is dropped once it has waited longer than `staleAfter`; the state's time is when the core saw a condition, not when the program entered it.
- Bad: the nice level is added to the core's own, which is 0 unless the core was started at another.
- Bad: on the card, the program holds the memory of its longest sentence until it ends.
- Bad: the libraries sit in `EDI_BIN/lib`, a directory beside the executables.
- Bad: the Windows player starts a Windows process for every sentence, which took 1.2 s for half a second of audio, and relies on `powershell.exe` being on the program's path.
- Bad: WSLg's sound server reports no latency for its RDP sink, so what the link to Windows adds after a stop is only heard, not measured.
- Good: the core and the program come from one build and one install, and `edi update` restarts the core, whose program ends with it, so the two never disagree on the format of a speak request.
- Bad: an install that leaves an older core running could see that core start the newer program, which refuses its speak requests for want of a delivery, and the state shows the error until the core restarts.

## When to revisit

When a second engine or player joins, when the card's memory held by a long-running program becomes a problem, or when the laptop's measurements (EDI-467) call for other settings.

## How we got here

- 23/12/2026: the research of EDI-418 chose a separate Java program started by the core, the socket, sentence-by-sentence playback through the PulseAudio client with the Windows player as a fallback, the per-machine priorities and the restart rule, and the captain promoted its plan.
- 28/12/2026: the core starts, supervises and talks to the speech program through the seventh port, `Speech`, and the install puts the program and its libraries beside the other executables (EDI-464).
- 28/12/2026: `edi speech on`, `off` and `show` write and read the switch in `config/personal.yaml` and call the round at once, the port gained `keepToTheSwitch`, an error is logged once when it is entered, and the sitrep shows the state (EDI-465).
- 29/12/2026: the port's `switched` replaced `keepToTheSwitch` and forgets past failures, so `edi speech on` starts speech again after it gave up; a text sent while the program loads is held until its first answer; and the sitrep reads `lastKnownState` without asking the program (EDI-465).
- 29/12/2026: the captain's delivery, voice, speed, melody, pitch, effect strength and character, and the longest spoken length, joined the switch in `personal.yaml`, set through `edi speech set`, `/speech` and the console's Settings panel, and every speak request carries its delivery, so a change holds from the next reply without a restart (EDI-466).
- 29/12/2026: the longest spoken length runs up to 10,000 characters, about ten minutes of speech, and the card's memory after such a text was measured (EDI-490).
- 02/01/2027: the core follows a speech to its end every quarter of a second, so the terminal stops showing EDI speaking when the voice stops (EDI-527).
- 02/01/2027: the port answers whether a reply is being read, so news never cuts it ([speaking-finished-replies](speaking-finished-replies.md), EDI-511).
