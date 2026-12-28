# The speech files live in the EDI home's speech directory, installed and checked against pinned checksums

**Kind:** Architecture

## Context

EDI speaks its finished replies in a small Java program of its own, which the core starts: Kokoro through ONNX Runtime's Java binding, with espeak-ng called through the Foreign Function API, and no Python on either machine (EDI-418).
That program needs files no Maven dependency brings: the Kokoro model and its voices, the espeak-ng library with its data and, where speech runs on the graphics card, the NVIDIA libraries ONNX Runtime's CUDA provider loads.
Together they weigh up to 1.9 GB, and nothing said may leave the machine, so they must be installed once, work offline and be checked.
One machine sits behind a corporate proxy that may block any of the hosts the files come from.
espeak-ng is GPL-3.0-or-later, and EDI's code is Apache-2.0.

## Decision

`ops/speech/install.sh` puts the speech files under `$EDI_HOME/speech`, one directory for each part, and `edi speech check` says what is ready and what is missing.

The layout, with the versions `ops/speech/downloads.tsv` pins:

| Path under `$EDI_HOME/speech` | Holds | From | Licence |
|---|---|---|---|
| `kokoro/kokoro-v1.0.onnx` | the Kokoro model, fp32, 325,505,369 bytes | the `kokoro-onnx` release `model-files-v1.1` on GitHub | Apache-2.0 |
| `kokoro/voices-v1.0.bin` | the Kokoro voices, `bf_emma` among them, 28,214,398 bytes | the same release | Apache-2.0 |
| `espeak-ng/libespeak-ng.so.1` | espeak-ng 1.52.0, whose soname this is | the `espeakng-loader` 0.2.4 wheel on PyPI | GPL-3.0-or-later |
| `espeak-ng/espeak-ng-data/` | its data, 364 files | the same wheel | GPL-3.0-or-later |
| `cuda/libcudart.so.13` | the CUDA runtime | the `nvidia-cuda-runtime` 13.5.76 wheel | NVIDIA's licence |
| `cuda/libcublas.so.13`, `cuda/libcublasLt.so.13` | cuBLAS | the `nvidia-cublas` 13.11.0.59 wheel | NVIDIA's licence |
| `cuda/libcurand.so.10` | cuRAND | the `nvidia-curand` 10.4.5.76 wheel | NVIDIA's licence |
| `cuda/libcudnn*.so.9` | cuDNN 9, its ten libraries | the `nvidia-cudnn-cu13` 9.29.0.40 wheel | NVIDIA's licence |
| `<part>/SHA256SUMS` | the SHA-256 of every file of the part, in `sha256sum`'s format | written by the install | - |
| `<part>/SOURCES` | the lines of `downloads.tsv` the part was installed from | written by the install | - |

- `cuda/` is installed only where the machine profile sets `speech.device: cuda`; `cpu`, the default, needs `kokoro/` and `espeak-ng/` alone.
- The speech program loads `espeak-ng/libespeak-ng.so.1` by its path, passes `$EDI_HOME/speech/espeak-ng` to `espeak_Initialize` as the directory that holds `espeak-ng-data`, and sets the voice `gmw/en`, espeak-ng's British English.
- On the graphics card it loads the CUDA runtime, cuBLASLt, cuBLAS, cuRAND and cuDNN from `$EDI_HOME/speech/cuda` by their paths before ONNX Runtime loads its CUDA provider, beside the driver's own `libcuda.so.1`, which WSL provides in `/usr/lib/wsl/lib` ([speech-program](speech-program.md)).
- ONNX Runtime 1.32.0 itself, `libonnxruntime.so` and its CUDA provider, comes with the speech program's build through Maven (`com.microsoft.onnxruntime:onnxruntime_gpu`), not with the install.

Which NVIDIA libraries, measured from the Java binding on 23/12/2026:

- The CUDA provider in the `onnxruntime_gpu` 1.32.0 jar links `libcublas.so.13`, `libcublasLt.so.13`, `libcurand.so.10`, `libcudart.so.13` and the driver's `libcuda.so.1`, and opens `libcudnn.so.9`, `libcufft.so.12` and `libnvrtc.so.13` only when a model needs them (`readelf -d` and its strings).
- Kokoro run on the card through that jar, with every NVIDIA library of the Python environment on the search path, loaded only cuBLAS, cuBLASLt, cuRAND, the CUDA runtime and cuDNN; with only those in the directory it spoke the research's test sentence in 0.06 s warm, the same audio length as the CPU, and wrote no telemetry with `ORT_DISABLE_TELEMETRY=1`.
- So cuFFT, NVRTC, nvJitLink and the Python `onnxruntime-gpu` wheel, which the research's Python environment carried, are left out: 523 MB fewer to fetch.

How the install works:

- `ops/speech/downloads.tsv` names, for each download, its part, its file, its SHA-256, the members taken from it when it is a wheel (`-` for a file installed whole) and its source address; `ops/speech/pinned-downloads.sh` reads it for both scripts.
- The install fetches each download of a part with `curl`, or with `--bundle <directory>` copies it from that bundle and never touches the network, and refuses any whose SHA-256 differs from the pin.
- It takes the members out of a wheel with `unzip`, writes the part's `SHA256SUMS` and `SOURCES`, and only then moves the part into place whole; everything happens in `$EDI_HOME/speech/.staging`, removed when the install ends, so a refused or failed run leaves the installed part as it was and nothing is written outside the EDI home.
- A part whose `SOURCES` equal the pinned lines and whose files all match its `SHA256SUMS` is left untouched, so a second run changes nothing, and a part with a damaged file, or whose pins changed, is installed again.
- It reads `speech.device` from the machine profile with a small `awk` reader that knows the block form and the one-line `{ device: cuda }` form, and refuses any device but `cpu` and `cuda`, as the core does.
- It says that espeak-ng is GPL-3.0-or-later and that EDI ships no copy of it: the install fetches it.
- Nothing installs Python, and the install never runs `sudo`.

`ops/speech/bundle.sh <directory>` gathers every download into `<directory>/<part>/<file>` on an open network, keeps a file already there whose checksum matches, and fetches only the rest; the bundle is copied to the machine without the network, and a machine on `cpu` needs no `cuda` directory from it.

`edi speech check` asks `GET /api/speech/check` (`SpeechCheck`), which takes the device from `MachineProfile.speechDevice`, checks each part the device needs against its `SHA256SUMS` (`SpeechFiles`), and looks for the PulseAudio client `pacat` on the core's `PATH` (`PulseAudioClient`, `edi.machine.path`).
`SpeechReadinessText` names each part ready, not installed, or with its damaged and missing files, names `sudo apt install pulseaudio-utils` when the client is absent, which EDI never runs itself, and names the install when a part is not ready; the answer is a 409, and `edi` exits 1, while anything is lacking.

`ops/install.sh` and `edi update` install the speech program and its libraries beside the other executables ([speech](speech.md)), never the speech files.

## Why

A directory per part lets the check expect exactly the parts the device needs, and lets the install replace one part without touching the others.
Writing every installed file's checksum at install time, from downloads already checked against their pins, makes a damaged file nameable without committing about 380 checksums that change with every version.
`SOURCES` ties an installed part to the pins it came from, so a new pin installs the part again without any version in the paths the speech program reads.
Taking espeak-ng and the NVIDIA libraries out of the wheels the research already used needs `unzip` and nothing else, keeps the versions the research measured, and needs no root, where `apt install espeak-ng` needs root and gives each distribution's own version.
The list of NVIDIA libraries comes from what the Java binding loads, not from the Python environment's dependencies, which pulled in libraries Kokoro never opens.
The core's own check reads the machine profile the core already reads, and later slices start the speech program from the core, so the knowledge of the layout lives where it is used.

## Alternatives rejected

- A committed checksum for every installed file - about 380 lines bound to one version of every part, where the downloads' pins already vouch for what is unpacked.
- Checking sizes only - a damaged file of the same size would pass.
- Running the speech install from `ops/install.sh` and `edi update` - speech is optional, and a machine without it would fetch up to 1.9 GB at every update.
- Keeping the downloads in the home after unpacking - doubles the space for nothing, since the bundle keeps them where they are needed.
- The Python route of the research, `uv` and `pip` with a wheel cache - Python on both machines, which the captain ruled out.
- The NVIDIA libraries the research's `onnxruntime-gpu[cuda,cudnn]` environment carried - 523 MB the Java binding never loads.
- `edi speech check` in the command alone, without the core - the machine profile, the home's layout and the speech program's start all live in the core.

## Consequences

- Good: speech's files install with the network off from a bundle, every file is checked, and a second run changes nothing.
- Good: the check names each damaged or missing file, so a broken install says what broke.
- Bad: the check reads every file it checks, about 1.9 GB on a machine with the graphics card, which takes a few seconds.
- Bad: the check trusts the `SHA256SUMS` the install wrote; a list damaged so that its lines still parse is caught only by the next install, which compares every file with it and installs again what differs.
- Bad: the install's `awk` reader knows only the block and one-line forms of the `speech` section, where the core reads every YAML form.
- Bad: the PulseAudio client stays a root step for the person, `sudo apt install pulseaudio-utils`, which the bundle does not carry.
- Bad: `unzip` must be installed; the install names it when it is not.

## When to revisit

When a second engine such as Piper joins Kokoro, when a pinned version changes, or when EDI starts to distribute the speech program with espeak-ng inside it, which would make that program a combined work under GPL-3.0.

## How we got here

- 23/12/2026: the research of EDI-418 settled speech in a separate Java program without Python, and the captain promoted its plan; the first slice installs and checks the speech files, and measured which NVIDIA libraries the Java binding loads (EDI-461).
- 25/12/2026: the speech program loads the NVIDIA libraries by their paths instead of a library search path, and takes ONNX Runtime from `onnxruntime_gpu` on both devices (EDI-463).
- 28/12/2026: `ops/install.sh` installs the speech program and its libraries, still without the speech files (EDI-464).
