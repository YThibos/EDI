# A dispatch is refused while the validation service runs with proxy settings other than the machine's, and a difference shows at bring-up and in the digest

**Kind:** Design

## Context

The validation tool runs a background service whose definition, a systemd user unit, holds a copy of the proxy variables of the shell that installed it ([verification](../verification/no-mistakes.md#background-service)).
Nothing compared that copy with the machine afterwards.
On 22 December 2026 a machine stopped using its proxy while the definition still named it, every validation run failed at its first step, a read of the remote, after 126 seconds, and git from a worker's own shell reached the remote at once.
Three workers finished their change and could not validate it, two reported blocked, and the cause was found by hand.
A refusal in code is the captain's standing answer to a failure that stays silent, and the repair of a service that is not EDI's own is the captain's.

## Decision

`ValidationServiceDefinition` reads, without a process or a network call, the proxy variables the service runs with: the `Environment=` lines of the `[Service]` section of the unit named `no-mistakes-daemon-*.service` in `~/.config/systemd/user`, where the tool always writes it, whose `ExecStart` runs on the pipeline home EDI reads, then the `*.conf` drop-ins of its `.d` directory in name order, an empty `Environment=` resetting what came before.
`UnitWordReader` reads the words of both lines as systemd does: quotes and escapes removed, and a doubled `%` read as one.
It answers a `ValidationServiceReading`: not installed, installed with its `ProxySettings`, or unreadable with the reason, which includes a machine that does not run systemd.
`MachineProxies` gives the machine's own settings: the machine profile's `proxy` section (`http`, `https`, `noProxy`) where it names one, else the environment the core runs in.
`ProxySettings` keeps `HTTP_PROXY`, `HTTPS_PROXY` and `NO_PROXY` in either case, and compares each spelling the service holds with the machine's value of the same spelling, or of the other spelling where the machine sets only that one.
A service that wrote only `https_proxy` agrees with a machine that wrote only `HTTPS_PROXY`, and a stale `https_proxy` beside a correct `HTTPS_PROXY` is named.
A variable the service holds in neither spelling is compared under each spelling the machine sets.
`ServiceProxyCheck` is the answer: agreeing, differing with each `ProxyDifference` and both values, or unmade with its reason.
`ProxyDifference` masks everything before the last `@` of a value, so the user and the password of a proxy address are never held, printed or logged; two addresses that differ only there are said to differ in their credentials only.
A machine profile that cannot be read is refused with the line and column but without the lines of the file, and a proxy address written in place of the `proxy` section is masked by the same rule (`UnreadableProfileReason`, `ProxyCredentials`), since an excerpt can cut an address before its `@`.
`ValidationServiceProxyGuard.requireAgreementFor` runs first in `DispatchTask.carriedOut`, and again in `LaunchDeferredDispatches` before a deferred dispatch launches, for a ship that `ProjectEntry.deliversThroughNoMistakes`, and refuses under `dispatch.validation-service-proxy` with the service, each differing variable with both values and the repair in one sentence, before a login, a branch, a copy or a window exists.
Such a ship is delivered for draft review, by its own `--delivery` or else by the project's, on a project with `no-mistakes` or `shadow` validation; the worker's brief follows the same definition (`BriefFacts.deliversThroughNoMistakes`).
A deferred dispatch it refuses is withdrawn as any deferred launch that fails is, with the message in its `DeferredLaunchFailed` event.
`ValidationServiceProxyGuard.notice` gives the same sentence to the session-start digest (`SessionStartDigest.validationService`) and, through `GET /api/core/validation-service`, to `edi up`, which prints it after the core is up, with `--core-only` too, so it is seen before the first dispatch.
It depends on the comparison alone, whatever the registered projects validate with, and is empty when the settings agree and when no service is installed.
A service that cannot be read, or a machine without systemd, never refuses a dispatch: the notice says once per core run that the comparison could not be made and why, at the first of the digest and `edi up` that asks.
EDI never writes the service definition and never restarts the service; the message says the repair, correcting or removing the proxy `Environment` lines, then `systemctl --user daemon-reload` and `systemctl --user restart`, and leaves it to the captain.

## Why

A difference that costs 126 seconds per run on every worker is cheaper to refuse at the dispatch than to find by hand after the work is done.
Reading the definition needs no process and no network, so the check cannot itself hang on the broken proxy it looks for.
Comparing per variable, not the whole environment, keeps a refusal to what the failure was: the proxy.
A guard that fails open when it cannot read keeps a broken check from blocking all work, the opposite of what the captain asked.

## Alternatives rejected

- Asking systemd for the running service's environment with `systemctl show` - it starts a process on every dispatch, and the definition already holds what the service starts with.
- Probing the remote through the proxy - a network call, and it would hang for the same 126 seconds.
- Repairing the definition and restarting the service - the service is not EDI's own, and the repair needs the captain's word.
- Refusing when the check could not be made - a machine without systemd would never dispatch a ship.
- A sentence in the anchor or in memory - the captain's rule on silent failures asks for a refusal in code.

## Consequences

- Good: the failure is a refusal at the dispatch, naming the variable, both values and the repair, and a difference is seen at `edi up` and at session start before the first dispatch.
- Good: a credential in a proxy address never leaves the check.
- Bad: only `Environment=` lines of the unit and its drop-ins are read; a proxy set through `EnvironmentFile=` is not seen.
- Bad: `ALL_PROXY` and `all_proxy` are not compared.
- Bad: a deferred dispatch refused at its launch is withdrawn, so it is dispatched again by hand after the repair.
- Bad: a relaunch, the recovery after an outage and the hand-over of a mechanical task to an implementation worker are not checked, so a crashed worker stays resumable while the settings differ.

## When to revisit

When the validation tool stops running as a systemd user service, or reads its proxy settings from somewhere else.

## How we got here

- 22/12/2026: three workers could not validate their change because the service still named a proxy the machine had left, and the captain asked for a guard in code (EDI-448).
