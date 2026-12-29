# PostgreSQL connection lifecycle testing plan

[Implementation](2026-12-28-postgresql-pr-2.3-connection-lifecycle.md) ·
[Acceptance criteria in order](../tickets/postgresql-pr-2.3-connection-lifecycle.md)

## Scope and failing test first

Exercise the real manager with test-only JDBC doubles. Preserve the policy,
captured settings, verified TLS and unused startup contracts. Risks include
oversubscription, detached driver work, inactive cancellation, double release
and replay. Existing `ControlledJdbcTest.java:16–78` checks nested test-only
opens. Its last-call fields and counters cannot establish concurrent ownership.

First add a Boot assertion for exactly one manager to
`PostgresqlStartupTest.unusedEngine` (use the bean name before the type
exists). Expect missing registration. Then drive the delayed-connect test
below first against the opening path. Premature release allows a second
driver entry before the late handle closes. Record observed failures.

## Fixtures and checks

All paths below are under `extensions/postgresql/src/test/java/ai/loomspan/extensions/postgresql`.
Extend Fixtures and ControlledJdbc with thread-safe per-call records,
snapshots of properties, ordered events, attempts, active and peak counts,
close attempts and completed closes. Use independent mocked connection,
prepared statement and result set instances. Use atomic live invocation
answers, an injected nanosecond clock and latch gates including operations
that deliberately ignore interruption. Coordinate on observed entries and
polls, never sleeps. Bound waits with watchdogs and always unblock and
join helpers in finally. Inspect internal accounting in tests without
exposing production metrics. No registered global driver or server.

1. **PostgresqlStartupTest.unusedEngine** (Boot integration, 1).
   Retain isolated JFR class and thread checks through context close,
   including virtual thread starts attributable to the pack. Verify one
   manager per context, no driver initialization, workers or datasource.
   Construct and close an unused manager with counting opener, zero attempts.
2. **PostgresqlConnectionsTest.capturedSettings** (unit, 2, 7).
   Run repeated and parallel identical calls and a retained call whose first
   use follows a fresh snapshot. Compare distinct identities, exact selected
   host, database, credentials, mode and differing valid CA fixtures against
   conflicting owner/input and sibling entries. Assert loginTimeout=0 reaches
   the driver even with a positive ambient timeout (restore in finally).
   Throw SQLException caused by certificate rejection with both modes allowed
   and verify-full selected. Assert one attempt, intact cause, no SQL.
3. **PostgresqlConnectionsTest.sharedLimits** (unit, 3, 4, 8).
   With engine 3 and application 2, hold two owner-a skills using different
   names and connections. Queue changed credentials and generation for
   owner-a. Verify owner-b enters, owner-c waits. Burst short calls, release
   controlled slow work in stages and assert both peaks through close,
   eventual progress and empty accounting. Repeat namespace churn including
   cancelled waiters. Separate managers have independent limits.
4. **PostgresqlConnectionsTest.acquisitionCutoff** (unit, 4, 6).
   Spend 4 of 5 seconds waiting and the last second in blocked connect.
   Independently expire or cancel via Framework, interrupt the caller or
   expire operator time while waiting and while connecting. Include expiry
   on grant. Assert caller exit before physical unblock, interruption preserved,
   zero late SQL, no late open on expired grant. Return a late connection
   and stall close. Probe both limits separately (engine/application 1/2
   with another namespace and 2/1 with same namespace). No competing open
   until close finishes, then exactly the permitted number enter.
5. **PostgresqlConnectionsTest.queryCutoff** (unit, 5).
   Start with nearly spent acquisition time. Block preparation, binding,
   execute, ResultSet.next and processing checkpoints separately. Cross each
   with live cancellation, newly earlier Framework expiry and operator expiry.
   Spend 24 of 30 seconds executing and 6 retrieving, assert expiry even
   after progress. Verify abort on available connection, cancel on published
   statement, no subsequent work or partial success and no repeated execute.
   Cover absent deadline and successful processing within budget.
6. **PostgresqlConnectionsTest.cleanupAndShutdown** (unit, 6, 8).
   Force stop first, completion first and concurrent release via barriers.
   Hold cancel, abort and close independently, including throwing cancel.
   Verify one outcome, independent physical attempts when stopped, unchanged
   capacity until all finish and exact recovery with competing probes as in
   check 4. Inject connect, prepare, bind, execute, processing and cleanup
   failures. Assert original cause/SQLSTATE, no replay, all acquired owners
   closed and zero outstanding handles. Close manager with waiters, blocked
   connect and active query. Assert wakeup, rejection of subsequent work,
   cancellation and eventual drain. Verify Spring destruction invokes closure
   by checking a retained manager rejects work after context close.

## Run and exit criteria

From root with Java 21, Maven 3.9+, locally installed Framework beta.11
snapshot and cached dependencies. No live credentials or extra profile.

```powershell
mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlStartupTest#unusedEngine" test
mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlConnectionsTest" test
mvn -B -o -f extensions/postgresql/pom.xml clean verify
```

- [x] Record red and green outcomes, repeat controlled races and check suite
  totals and skips. Review package visibility, supported v1 imports and README
  claims against these checks. No new customization or protocol surface.
- [x] Record any checkpoint failure with command, exact error, cause, owner
  and rerun. PG6 closes all deferrals and verifies installed registration,
  statement cleanup, diagnostics and publication. Hand live counts, cancellation
  traffic, contention, TLS, rotation and shutdown to the Cloud Test Suite.

## Execution evidence

Before registration the startup assertion failed on the missing
`postgresqlConnections` bean. The delayed-connect test initially failed
test compilation with `cannot find symbol: class PostgresqlConnections`.
The first working opening path passed both delayed-close cases.
All three commands above then passed. The focused lifecycle run passed
53 cases, including ten barrier races. Clean verification passed 144 tests
with zero skips, failures or errors, including the per-setter cutoff check.
No local deferrals.

- Criteria 1–3 and 7 — `unusedEngine`, `unused`, `capturedSettings`,
  `sharedLimits` and `failureAndRecovery`.
- Criteria 4–5 — `acquisitionCutoff`, `cutOffBeforeSql` and `queryCutoff`.
- Criteria 6 and 8 — `cleanupHoldsCapacity`, `cancellationRace`,
  `failureAndRecovery`, `cleanupAndShutdown` and common accounting checks.

Aligned with Framework beta.11 cooperative lifecycle documentation and
v1 source. Package-private manager and Spring wiring add no public types
or replacement conditions. The pack guide describes the internal limits
and the absence of callable execution.
