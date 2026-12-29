## Code Review Findings

No actionable findings.

## Findings Resolved in This Context

None.

## Open Questions and Assumptions

No open decisions. Reviewed the working tree against `bd50f1e` on
`codex/scaffold-extensions`. The seven unstaged files cover pack documentation,
Spring wiring, binding and tests. The new manager and lifecycle suite are
untracked, alongside this ticket's research and two plans. No staged edits.
Excluded later ticket work.

## Verification Results

- PASS — `git diff --check`
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlStartupTest#unusedEngine" test` (1 test)
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlConnectionsTest" test` (53 tests)
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml clean verify` (144 tests)
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml -Pboth-packs clean verify` (144 tests)

No skips, failures or errors. Used Java 21.0.2 and Maven 3.9.6. The installed
Framework beta.11 snapshot matched the sibling build at `36caa7b` by SHA-256.
Inspected pgJDBC 42.7.14 bytecode using the available JDK 25 javap.
`Driver.timeout` honors explicit zero before consulting DriverManager, and
`Driver.connect` directly calls makeConnection in that case. The direct
executor runs PgConnection's AbortCommand inside the tracked abort task.

## Requirements and Plan Conformance

| Criterion | Independent evidence |
| --- | --- |
| 1 | Spring registers one manager with lazy driver creation and a close callback. Startup JFR, retained-manager rejection and the counting opener in `unused` cover the unused lifecycle. |
| 2 | `capturedSettings` checks distinct handles, selected URL, credentials, CA and login timeout across overlapping and repeated requests. ConnectionSettings reads the captured consumer map. |
| 3 | `sharedLimits` exercises two names, two skills, rotation, sibling namespaces, burst traffic and manager independence. Admission reserves both counts together. Waiters reserve neither. |
| 4 | `acquisitionCutoff` spends four seconds waiting and the fifth connecting. `cutOffBeforeSql` covers expiry, interruption, cancellation and grant checks. Late connections close without SQL. |
| 5 | `queryCutoff` blocks preparation, binding, execution, retrieval and processing across three cutoff causes. The query clock starts once at connection publication. Binding checks each position. |
| 6 | Ten `cancellationRace` iterations exercise completion ordering. `cleanupHoldsCapacity` independently delays cancellation, abort and close under each limiting quota. Only the last physical owner releases both slots. |
| 7 | `failureAndRecovery` rejects verified TLS with plaintext permitted. One opening attempt preserves the SQLSTATE and certificate cause without execution. |
| 8 | Failures from connect through close preserve primary and secondary causes. `cleanupAndShutdown` covers queued, opening, active and subsequent work. Teardown checks zero handles, operations and namespace entries. |

Both implementation phases and all local testing goals are covered. No
partial or missing requirements. The extra coexistence run checks the
existing optional profile. The Full profile remains appropriate for the
concurrency and cancellation scope.

The manager, callback, opener and changed binding signature are internal.
All callers use the new signature directly. No compatibility path, public
surface, replacement bean, diagnostic writer, dependency or protocol change.
The existing policy and supported v1 observations retain their owners.
One operation owns cancellation and cleanup without generation tracking.

## Skill-Authoring Documentation Impact

**Affected within the pack, aligned.** `extensions/postgresql/README.md`
explains namespace grouping, both budgets, setup cost, delayed release,
best-effort cancellation and possible committed writes. It identifies the
absence of a registered executor and labels configuration fragments.
The manager, Boot registration and tests above support those boundaries.

Reviewed the sibling `agent-skills/loomspan-docs/references` Java API and
skill-authoring indexes, source verification guidance and
`java-api/java-skills.md` against `SkillExecutorInvocation`,
`MissionLifecycle` and `ExecutorInvocationLifecycleIntegrationTest`.
Framework retains authority over live cancellation and ancestor deadlines.
Coverage table current. LLM-first usability passes.

## Residual Risks and Optional Developer Checks

Controlled doubles establish local ownership and ordering. A stalled driver
can retain capacity indefinitely. Downstream installed executor tests own
actual publication, statement integration and diagnostics. Cloud Test Suite
owns live session counts, cancellation traffic, contention, TLS, credential
rotation and shutdown before release. No optional local checks remain.

## Disposition

**Approve.** All local acceptance criteria have evidence.
