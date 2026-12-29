# PostgreSQL connection lifecycle implementation plan

[Ticket](../tickets/postgresql-pr-2.3-connection-lifecycle.md) ·
[Research](../research/2026-12-28-postgresql-pr-2.3-connection-lifecycle.md) ·
[Operation lifecycle](../future/data-extension.md#database-operation-lifecycle) ·
[PG4](../phases/postgresql-implementation-roadmap.md#pg4--per-invocation-connections-and-contention)

## Overview

Under `extensions/postgresql/src/main/java/ai/loomspan/extensions/postgresql`,
`PostgresqlAutoConfiguration.java:6–8` binds policy. Only tests connect
(`ControlledJdbcTest.java:16–78`). Framework can end a mission but cannot
stop JDBC or count late physical work. Add one internal manager per engine
and one operation per call. Keep the caller available to observe deadlines
even while the driver blocks. A synchronous call on the caller cannot do this.

## Contract and Compatibility Impact

| Surface | Ownership and treatment |
| --- | --- |
| Framework dependency | Preserve v1 `SkillExecutorInvocation.java:59–94`. Use captured views, qualified name and live observations only. |
| Configuration and skill author | Apply operator policy unchanged (`PostgresqlPolicy.java:8–41`). Use `ConnectionSettings.resolve` once per invocation (lines 30–74). No new keys or lookup. |
| External integration | Single fresh direct pgJDBC connection, autocommit, one statement, no retry, downgrade or compensation. A failed call can still commit. |
| Result and failure | Preserve result or original failure including SQLSTATE and causes for the future executor. Distinguish acquisition/query expiry, Framework expiry, cancellation, interruption and shutdown. No diagnostic writer here. |
| Extension consumer and internal | Package-local manager, operation, callbacks and Spring bean. No new public API, override points, dependencies, executor registration or Java-to-Go changes. Update local fixtures directly. Pipeline notes aligned. |

## Phase 1 — Admission and physical ownership

Register a lightweight `PostgresqlConnections` bean with Spring destroy
callback. Inject policy, use System.nanoTime and lazy direct driver construction.
Allow package-local construction with a monotonic LongSupplier and JDBC opener
for controlled tests. Allocate no workers, clients or trust objects at startup.

Use one short lock and condition guarding closed state, active operations and
namespace counts. Key by everything before the colon in skillName. Admit
only when both counts permit, registering one operation and incrementing
together. Derive engine usage from active membership. Waiters hold neither
slot nor map entry. Signal on release and shutdown, remove zero counts.
No fairness guarantee, reservations, pools or generation tracking. Keep
JDBC, callbacks and blocking cleanup outside the lock.

Start acquisition before contention. Use elapsed monotonic differences,
including scheduling and connect, with interruptible timed waits capped by
the smaller live Framework and operator remainder and a short poll interval
(e.g. 10 ms). Empty Framework time imposes no cap, zero stops immediately.
Recheck on wake, grant, worker entry, before connecting and on return.
Handle thread start failure by unregistering the unstarted operation.

Run admitted work on a new Java 21 virtual thread. Pass the captured URL
and fresh properties to one direct Driver.connect, pinning loginTimeout=0
on the copy. Verified pgJDBC 42.7.14 Driver.timeout offsets 0–44 bypass
DriverManager's ambient timeout this way, avoiding its detached ConnectTask.
Keep finite driver connect safeguards. The caller enforces total expiry.
A delayed connect can outlive the caller. Close any late handle without SQL.
Only the operation's final cleanup releases ownership.

- [x] Startup, snapshot, admission and acquisition tests in the [test plan](2026-12-28-postgresql-pr-2.3-connection-lifecycle-testing.md) pass.

## Phase 2 — Statement, cancellation and completion

The committed PostgresqlStatement reads standard_conforming_strings from
the actual connection before compiling SQL. Accordingly the package-local
run method takes the invocation and checked work receiving the connection,
bound statement and operation checkpoint. After a timely connection,
transition once to the query budget
before JDBC preparation so binding cannot create an unbounded gap. Own the
statement and connection in nested resource scopes. Bind inside the manager
with a checkpoint before each setter. The callback checks immediately before
execute, executes once and processes results.
Keep checking through row, stream and serialization work and before accepting
the result. No budget restart. PG3 supplies binding, PG5/PG7 own nested
results and streams, PG6 composes the callback and reports failures.

Use one operation state for worker checkpoints and the caller's timed wait.
Read live cancellation and remainingTime in both paths. Serialize phase
changes, resource publication, stop and completion. Recompute budgets under
consistent phase state. Preserve caller interruption. A stop winner fences
new work and late success, signals the caller promptly and requests physical
cancellation once. A completed operation cannot be cancelled retroactively.
No independent timer per phase or blocking driver call under a state lock.

Interrupt the worker and dispatch best-effort JDBC cancellation off the
caller. For published resources attempt Statement.cancel and Connection.abort
with a direct executor, independently so blocked or idle statement cancellation
cannot prevent abort. Track these short-lived tasks under operation ownership
before dispatch. Race-safe publication must either expose a handle to stop
or ensure its immediate cleanup on arrival. Always unwind local owners,
including partial initialization. Await worker cleanup and cancellation task
exit before unregistering once, even if close fails or the caller left.
Preserve primary failures and attach secondary cleanup failures where possible.
Never infer physical completion from future cancellation or an interrupt.
Unresponsive I/O may retain slots. Server cancellation is best effort.

On destruction atomically close admission, wake waiters and request stop on
a snapshot of admitted operations outside the manager lock. Leave final
release to each operation. No idle scheduler, retirement listener or shared
pack infrastructure. Verify bounded caller return and eventual drain with
controlled late completions.

- [x] Blocked work, races, failures, shutdown and full pack verification pass per test plan.

## Skill-Authoring Documentation Impact

Affected within `extensions/postgresql/README.md`. Explain application
grouping, budget boundaries, setup cost, best-effort cancellation, retained
capacity and possible committed effects using the tested manager behavior.
State the current availability accurately without claiming callable execution.
Framework beta.11 `java-api/java-skills.md` is aligned with the v1 source and
`ExecutorInvocationLifecycleIntegrationTest`. No generic authoring or coverage
table changes. PG6 verifies installed calls and publication. Cloud Test Suite
owns live session counts, cancel traffic, contention, rotation and shutdown.
