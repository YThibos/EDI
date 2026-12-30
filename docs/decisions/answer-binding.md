# The native core binds every type a controller's answer reaches through its sealed types, and records an answer it cannot write

**Kind:** Design

## Context

The native image holds the reflection metadata Jackson needs for a record only when the build registers it, while the JVM needs none, so a gap shows only in the native core.
Spring's AOT step registers binding hints for the types a controller method declares and follows their properties, but it stops at an interface, even a sealed one, since it does not follow the subclasses an interface permits.
`TaskDetail` declares its run of record as the interface `RunOfRecord`, so from 07/12/2026 the native core answered `edi task show --json` with HTTP 500 for every task whose run of record was a `PipelineRun`, a `Validation` or `NoValidationYet`, while the plain form worked and no test saw it until 28/12/2026.
`edi exchange --json` failed the same way on 30/12/2026 for an exchange with no unread message: `ExchangeView` is sealed, but only `ConfirmationBinding` followed a sealed type's subclasses, and only for `Confirmation`, so its `Unread` was never bound.
Jackson 3 asks for a record's components directly, so the native image's `UnsupportedFeatureError` escaped Spring's JSON converter as an `Error`, and the failure left only a stack trace in the core's log.

## Decision

`AnswerBinding`, a `BeanRegistrationAotProcessor` named in `META-INF/spring/aot.factories`, registers binding hints for every `@RestController` bean the AOT step meets: `AnsweredTypes` walks the generic return type of each of its request mappings through type arguments, arrays, record components and the permitted subclasses of every sealed type, over EDI's own types, and `BindingReflectionHintsRegistrar` binds what it reached.
No list of answered types is kept by hand, and `ConfirmationBinding`, which walked `Confirmation` alone the same way, is gone.
`RunOfRecord` is a sealed interface that permits `Validation` and `NoValidationYet`, so all three live in `domain.validation`, since the core runs in the unnamed module, where a sealed type and the types it permits share a package.
`domain.delivery` stays free of `domain.validation`: `Delivery.asTheForgeShowsIt` takes what holds the review, which `RequestStages` asks the latest run of record for, rather than the run itself.
`ArchitectureRulesTest` fails when a type a controller's answer reaches is a part the walk cannot follow, an interface that is not sealed or a class that is neither a record nor an enum, naming the answer and the part (`AnswerWithAPartTheBindingCannotFollow`, [ports-and-architecture-rules](ports-and-architecture-rules.md)).
`AnswerBindingTest` runs `AnswerBinding` over every controller of the core and asserts with `RuntimeHintsPredicates` that the record components of every record an answer reaches are bound, each kind of run of record and of `ExchangeView` among them.
`JsonAnswers`, the JSON converter `JsonConfiguration` puts in place of Spring Boot's through a `ServerHttpMessageConvertersCustomizer`, catches a runtime exception or an error while it writes an answer, records it through `UnwrittenAnswers` as a firing of `request.answer-written` for the caller, or for the core when no call is bound to the thread, as for a live pane's event, and throws it on ([rule-firings](rule-firings.md)).
An `IOException`, such as a client that went away, is not an answer the core could not write, so it is thrown on unrecorded.
The sitrep, `edi sitrep`, heads its report with an `Answers:` line while that rule fired in the last day, with how many answers failed and when the last did.
`NativeSmokeIT` shows a task with no validation yet and one with a validation, each through `edi task show --json`, and an exchange with no unread message through `edi exchange --json` ([native-smoke-test](native-smoke-test.md)).

## Why

A walk that follows sealed types reaches every implementation the compiler knows, so a new kind of an answer's part is bound the moment it is permitted, and an interface that is not sealed fails the build before it ships.
The walk follows a record's components but not a plain class's properties, so whatever a class that is neither a record nor an enum holds would go unbound, and such a class fails the build too.
Recording at the converter is the one place every JSON answer passes, and it sees the failure whatever its type, the native image's `Error` included.

## Alternatives rejected

- `@RegisterReflectionForBinding` lists on the controllers - a list kept by hand, which is how `RunOfRecord`'s implementations were missed.
- Reachability metadata from GraalVM's tracing agent - it records only the paths a run happens to take, which is the gap the smoke test had.
- An `@ExceptionHandler` for the failure - it would need the native image's own error class, or would catch every error a controller meets, not only an answer that cannot be written.
- A health sample for the failure - `CoreMeasures` samples timers, and a rule firing already keeps the caller, the reason and the count that `edi rules` reads.

## Consequences

- Good: every answer of the native core can be written, and the build fails on the next interface that would hide an implementation from it.
- Good: an answer the core cannot write reaches the captain in the sitrep the same day.
- Bad: a part of an answer that varies by implementation must be a sealed type in the package of its implementations, and every other part a record or an enum.
- Bad: `NativeSmokeIT` writes its validation straight into the store, so it changes with its table.

## When to revisit

When a controller answers through something other than its declared return type, such as a stream of events, or the core runs in a named module.

## How we got here

- 30/12/2026: `edi task show --json` failed on the native core for tasks with a run of record, so every type an answer reaches is bound through its sealed types, an interface that is not sealed fails the build, and an answer the core cannot write is recorded and shown in the sitrep (EDI-477).
- 30/12/2026: `edi exchange --json` failed on the native core for the sealed `ExchangeView`'s `Unread`, which the walk through sealed types now binds, so the binding test covers every record an answer reaches and the smoke test shows the exchange; the build also fails on an answer part that is a class neither a record nor an enum, whose properties the walk does not follow (EDI-477).
- 30/12/2026: the pipeline run went with no-mistakes, so `RunOfRecord` permits a validation and no validation yet, and the smoke test shows those two (EDI-350).
