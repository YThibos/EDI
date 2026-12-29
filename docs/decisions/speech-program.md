# The speech program is a fourth module and its own native executable: one engine interface, the settled character around it, and every C library reached through the Foreign Function API

**Kind:** Architecture

## Context

EDI speaks its finished replies in the settled voice the research of EDI-418 chose by ear: Kokoro's `bf_emma` at speed 0.9, its melody widened 1.7 times, its pitch two semitones down with its formants kept, the `room` effect at 1.5 with a 60 Hz high-pass, and its loudness levelled.
The research built that voice in Python: kokoro-onnx 0.6.1 with phonemizer 3.6.0 over espeak-ng, then pyworld 0.3.5 for the pitch and melody, then numpy and scipy for the effect and the levelling.
Neither machine may run Python, nothing said may leave the machine, ONNX Runtime collects telemetry unless told not to, and the voice must sound the same in Java as it did in the research.
The speech files, the model, its voices, espeak-ng and the NVIDIA libraries, are installed under the EDI home ([speech-install](speech-install.md)).
A second engine, such as Piper, may later stand beside Kokoro.

## Decision

The Maven module `edi-speech` builds the speech program, `io.github.ythibos.edi.speech.SpeechProgram`, a native executable of its own that the core starts, supervises and talks to over a Unix socket ([speech](speech.md)).

The engine and the character:

- `SpeechEngine` is the one interface: an engine is loaded once, `speak` turns one sentence in a `Delivery`, the voice, speed, melody, pitch, effect strength and effect character to speak it in, into a `SpokenSentence`, its samples and their rate, and `close` frees it.
- `KokoroEngine` is the Kokoro engine: `EspeakPhonemiser` turns the sentence into phonemes, `PhonemeVocabulary` into token ids from the model's own `kokoro_config` metadata, `PhonemeBatches` into batches of at most 510 tokens, `VoiceStyle` picks the style row of the delivery's voice in `voices-v1.0.bin` for the batch's length, each voice read once and kept, `KokoroModel` runs the model on as many threads as the program is given, with one thread between operators, and `SpokenBatches` trims each batch's silence and lengthens its punctuation pauses with `SilenceTrim` and `PunctuationPauses`.
- `SpeechCharacter` wraps any engine and gives its output the delivery's character: `PitchAndMelody` with WORLD, `EffectChain` with its `HighPass` at 60 Hz and the delivery's `EffectCharacter`, `even`, `circuitry` or `room`, the research's three mixes of flanger, comb, ring modulation and room, then `LoudnessLevelling`.
- The character is applied to each sentence on its own, where the research ran WORLD per sentence but the effect, its peak normalisation and the loudness levelling once over the whole joined reply; so each sentence is levelled on its own, and the effect, its flanger sweep included, starts afresh at each sentence.
- The core alone holds the settled voice's delivery and sends a delivery with every text, so the program refuses a speak request without one; `SettledSpeech` holds the high-pass and levelling every delivery shares, `SettledSpeech.load` builds Kokoro in that character, and `SettledSpeech.inCharacter` puts any other engine in it.
- Each step is a port of the research's own code, phonemizer's espeak backend and kokoro-onnx's tokeniser, chunker, trim and pauses included, so it keeps their rounding, their thresholds and their order; WORLD is not ported but called.

The native libraries:

- ONNX Runtime 1.32.0 comes from `com.microsoft.onnxruntime:onnxruntime_gpu`, whose libraries serve the processor and the card alike; the native build unpacks `libonnxruntime.so`, its JNI library and its shared and CUDA providers into `lib/` beside the executable, and `SpeechLibraries.serveOnnxRuntime` points `onnxruntime.native.path` at that directory, so the native image holds no copy of them.
- `OnnxRuntimeWithoutTelemetry` sets `ORT_DISABLE_TELEMETRY=1` in the process's own environment through libc's `setenv`, before ONNX Runtime first loads, so no caller has to set it.
- On the card, `CudaLibraries` loads the CUDA runtime, cuBLASLt, cuBLAS, cuRAND and cuDNN from the speech files by their paths, in that order, before the CUDA provider loads; cuDNN finds its own sub-libraries beside itself, so no library path is set.
- espeak-ng 1.52 is called through the Foreign Function API by `Espeak`, from the library the speech install put in the EDI home; EDI's build neither links nor ships it.
- WORLD, the vocoder pyworld wraps, is vendored from the pyworld 0.3.5 source distribution under `edi-speech/src/main/native/world` with its BSD licence, compiled by `build-world.sh` into `lib/libworld.so` at `generate-resources`, and called through the Foreign Function API by `World`; `VoiceAnalysis` keeps WORLD's arrays in one arena that closes with it.
- `NativeCall` turns a native call's failure into a `SpeechFailure`.
- `META-INF/native-image/io.github.ythibos/edi-speech/reachability-metadata.json` holds what the native-image agent saw on both devices, ONNX Runtime's JNI classes and the downcalls, without the libraries as resources.
- `SpeechArchitectureRulesTest` keeps the Foreign Function API in the binding packages, ONNX Runtime in `kokoro`, and every engine out of `character`.

The parity proof:

- `edi-speech/src/test/resources/parity` holds one recorded Kokoro output, the research's own result of each later step, and the token ids kokoro-onnx gives for 22 invented replies; the research's Python wrote them from its own environment.
- `SpokenBatchesTest` and `SettledCharacterTest` run in CI: the trim and pauses must give the recorded output exactly, and the settled character must give the research's levelled samples within 1e-7 of each sample on a scale of ±1.
- `KokoroTokensTest`, `KokoroEngineTest` and `SpeechProgramIT` need the speech files, and the card's test needs the card as well; each skips by its named condition, `NeedsSpeechFiles` or `NeedsGraphicsCard`, and runs with `-Dedi.speech.files=<EDI home>/speech`.

## Why

A separate executable keeps ONNX Runtime, its 330 MB of libraries, the card's memory and any native crash out of the core, which needs only to start it and read its samples.
One interface with the character outside it lets Piper or any later engine join by implementing `speak`, while the settled voice stays the same for every engine.
The item asks for one sentence in and its samples out, and EDI-464 plays one sentence while it prepares the next, so levelling a whole reply would delay the first word.
Porting the research's steps rather than writing new ones makes the parity test the proof, and keeping their numeric order is what lets the post-model steps match to 1e-7 where a rewrite would only sound alike.
Calling WORLD and espeak-ng rather than porting them keeps the two pieces whose output defines the voice and its pronunciation exactly as the research heard them; WORLD's analysis called from Java gives the same samples as pyworld's, bit for bit.
The Foreign Function API needs no JNI glue, works in the native image, and keeps every native signature in Java beside its use.
Setting the telemetry switch in-process makes it hold for every way the program starts, a test or a caller that forgets it included.
Loading the five NVIDIA libraries by path keeps the core from managing a library path for its child, and cuDNN opens its own sub-libraries beside itself when the model needs them.

## Alternatives rejected

- The speech program inside the core - ONNX Runtime and the card's memory would live in the core for its whole life, and a native crash in a C library would take the core down.
- The effect and the levelling over the whole joined reply, as the research did - the first word would wait for the last sentence.
- A Java port of WORLD - a few thousand lines of signal processing to keep equal to pyworld, where calling it is bit-exact.
- A Java phonemiser in place of espeak-ng - its pronunciation would no longer be the one the research chose by ear, and the issue rules it out.
- JNI for espeak-ng and WORLD - a C layer to build and keep in step on every machine, where the Foreign Function API needs none.
- WORLD as a prebuilt library downloaded with the speech files - one more pinned binary, where its source is small and BSD, and the build already needs a C compiler for native-image.
- `com.microsoft.onnxruntime:onnxruntime` for the processor beside `onnxruntime_gpu` for the card - two builds of the program for one difference the device setting already makes at run time.
- `ORT_DISABLE_TELEMETRY` set by the caller - a caller that forgets it, or a test, would let ONNX Runtime collect.
- The NVIDIA libraries on `LD_LIBRARY_PATH` - the core would have to set it for its child, and the loader reads it only at start, so the program could not set it for itself.
- Bit-exact equality for the character - the levelling's sums and the effect's filters differ from numpy's in the last bits, about 4e-14, which no ear and no 16-bit sample can hold.

## Consequences

- Good: the voice is proved the same as the research's, step by step, and CI keeps it so for every step after the model.
- Good: a second engine joins without touching its callers or the character.
- Good: the program needs no network: it spoke with no network device at all, opened no socket, and left no telemetry store in its home.
- Bad: on the card, ONNX Runtime's memory arena grows with the longest sentence spoken and never shrinks: about 760 MiB of card memory after a short sentence, as in the research, and about 1,270 MiB after one of 3.6 s.
- Bad: loudness may jump between sentences, and the effect keeps each sentence's length, so the room's last reflections, about 41 ms, are cut at every sentence's end rather than only at the reply's; measured on the settled text they lie 71 to 80 dB below the sentence's peak, since Kokoro's trim leaves each sentence's end that quiet.
- Bad: the native build now compiles a third executable and unpacks ONNX Runtime's libraries, which adds about a minute to `./mvnw -Pnative verify` and `ops/install.sh`, and `lib/` must travel beside the executable, which `ops/install.sh` sees to ([speech](speech.md)).
- Bad: every build needs a C++ compiler for WORLD, which `build-essential` brings.
- Bad: the model itself is checked on CI only by the length of its output, since CI has no speech files; its token ids and its run on both devices are checked on a machine that has them.
- Bad: the parity fixtures are binary files the research's Python wrote; a change to a step that is meant to change the voice must write them again from that environment.

## When to revisit

When a second engine joins, when a settled value changes by ear, when ONNX Runtime or espeak-ng moves to a version that changes the tokens or the samples, or when the laptop's measurements call for another device or thread count.

## How we got here

- 25/12/2026: the speech program was built in its own module, Kokoro on both devices, espeak-ng and WORLD through the Foreign Function API, and the research's steps ported and proved against its own output (EDI-463).
- 28/12/2026: the program stays loaded between texts, serving the core on a socket, and runs the model on the thread count of the machine profile ([speech](speech.md), EDI-464).
- 29/12/2026: the engine speaks each sentence in the delivery its text was sent with, so the captain's speech settings reach the running program without a restart, the core alone holding the settled values and the program refusing a request without a delivery (EDI-466).
