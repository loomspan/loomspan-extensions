# PostgreSQL results and binary resources testing plan

[Implementation](2026-12-29-postgresql-pr-2.4-results-and-binary-resources.md) ·
[Acceptance criteria in order](../tickets/postgresql-pr-2.4-results-and-binary-resources.md)

## Scope and failing test first

Preserve scalar binding, caller settings isolation and lifecycle coverage.
Risks include data coercion, silent truncation, double counting, late stream
access and stranded readers. Current DriverSettingsTest checks connection
properties, PostgresqlStatementTest checks ordered setters and
PostgresqlConnectionsTest supplies synthetic work. None tests real result
processing. Add DriverSettingsTest.retrievalBounds first. Parse default
settings via Driver.parseURL and expect maxResultBuffer of 20971520 bytes.
The property is missing in ConnectionSettings.java:46–72. Record the red run.

## Tests and fixtures

Use `extensions/postgresql/src/test/java/ai/loomspan/extensions/postgresql`.
Reuse Fixtures.Request, the fake clock, gated JDBC calls and manager drain
assertions. Supply finite generated next() answers in place of ControlledJdbc's
always-true stub. Mock JDBC metadata, arrays, public SkillResources and
SkillResource only. Invoke the actual writer on a recording destination
and return distinct fixed references. Count reads, writes, opens, closes,
SQL attempts and row advances. No production probe or session simulator.

1. **DriverSettingsTest.retrievalBounds and PostgresqlConnectionsTest.statementBounds**
   (driver parsing and component, 9–10). Compare default, small override and
   int/long maxima against the plan. Check parsed effective positive bytes
   including pgJDBC's clamp using its parser in tests. Capture final opener
   properties and ordered setMaxRows before execute, default 10001. Verify
   unchanged autocommit and SQL. Throw a maxResultBuffer SQLException on
   execute before rows. Preserve details and SQLSTATE. Distinguish another
   failure with the same state. Verify cleanup without retry.
2. **PostgresqlResultsTest.envelopes** (unit, 1, 8). Supply SELECT and
   RETURNING with zero, one and many rows. Compare complete objects with
   exact keys including mixed case, aliases and no extra count. Repeat an
   alias at positions 1 and 3 on empty and populated results. Expect the
   label, positions, unique alias advice and zero next calls. Check updates
   of zero and above Integer.MAX_VALUE under a one-row policy, and reject -1.
3. **PostgresqlResultsTest.mappedValues** (unit, 3–4). Parse actual output
   with exact decimal handling. Cover true/false, padded and empty strings,
   numeric and boolean lookalikes, casts, large integers, precise decimal
   and numeric values beyond double precision, real/double, ISO date, whole
   seconds and microseconds, TIMETZ offset, unzoned timestamp, UTC day
   rollover and canonical UUID. Include overlapping JDBC type codes. Assert
   SQL null across families, unmapped text verbatim and failure on absent
   non-null text, nonfinite numbers and throwing typed getters.
4. **PostgresqlResultsTest.structuredValues** (unit, 4, 6). JSON and JSONB
   fixtures include all scalar kinds, high precision, null, objects, lists,
   malformed and trailing tokens. Exercise empty, null and nested JDBC arrays
   with arbitrary indices, nulls, typed leaves including BYTEA and inner
   failure. Assert order and nested cleanup. Feed decoded arrays into the
   actual binder and capture one jsonb PGobject per parameter.
5. **PostgresqlResultsTest.exactLimits** (unit, 2, 8, 10). Measure returned
   text with UTF_8 independently. For both envelopes compare against actual
   JSON debit via buffer length or balance, repeat at exact size and one
   byte below for final delimiter overflow. Include short buffered output,
   escaped labels and values, supplementary text, multiple rows and a
   single value larger than generator buffers. Assert no further fetch on
   overflow. Generate rows up to the cap and beyond for SELECT and RETURNING.
   Equality and authored LIMIT succeed. Inspect only next on the excess row.
6. **PostgresqlStatementTest.binaryInputs** (unit, 5). Supply direct and
   output-only handles without a list, listed handles, transformed renamed
   and duplicated references, a selected descriptor and repeated occurrence.
   Assert exact resolve arguments, independent readers and full equal bytes
   under immediate and delayed JDBC consumption, including empty input.
   Verify unlisted reference strings use setString, null uses setNull and
   extra inputs remain untouched. Reject malformed list, missing parameter,
   failed resolution/open or setter before execute. Check earlier readers
   close even after a later failure and a throwing close.
7. **PostgresqlResultsTest.binaryBudget** (unit, 2, 6, 8, 10). Compare
   destination bytes and reference fields across rows, empty content and
   SQL null with zero creation. Sum measured UTF-8 and each payload once.
   Pass at equality and fail one byte over. Let JSON exhaust the balance
   before a nonempty stream, then let bytes exhaust it before reference
   output. Bound reads by remainder plus one. Inject source, access, writer
   and session limit failures after progress with ample operator allowance.
   Assert causes, source closure, no later data and no partial success.
8. **PostgresqlConnectionsTest.streamingCutoff** (component, 5–8, 10).
   Run production binding and result work under manager.run. Gate an input
   read, later result row and second BYTEA transfer after partial progress.
   Trigger cancellation, earlier Framework expiry or 30 seconds cumulative
   query time across execute and retrieval. Use latches with bounded waits
   and release in finally. Assert cutoff wins, no further processing or
   replay, no execute on binding failure, all acquired streams and JDBC
   owners close, and a competing call proceeds only after physical cleanup.
   Repeat cleanup assertions for conversion, driver and budget failures.

## Commands and exit criteria

From root with Java 21, Maven 3.9+, cached dependencies and installed
Framework beta.11 snapshot. No profile, database or credentials.

```powershell
mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=DriverSettingsTest#retrievalBounds" test
mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=DriverSettingsTest,PostgresqlStatementTest,PostgresqlResultsTest,PostgresqlConnectionsTest" test
mvn -B -o -f extensions/postgresql/pom.xml clean verify
```

- [x] Record red, focused and full outcomes including totals and skips.
  Check pack guide against cases 1–8 and inspect package visibility,
  supported API imports and absence of new registration or settings.
- [x] Record exact failures, cause, owner and rerun for any checkpoint
  deferral. PG6 verifies installed transforms, mapper independence, session
  isolation, expiry, limits and round trips. PG8 validates actual conversions,
  sizing, early rejection, concurrent retrieval, BYTEA and committed effects.

## Local evidence

The initial retrievalBounds run failed as expected with one failure and
zero skips. The default maxResultBuffer was absent instead of 20971520.
After implementation the focused suite passed all 113 tests with zero skips.
Clean verification passed all 172 tests with zero skips and built the JAR.
There were no local deferrals.

- Criteria 1 and 8 — `envelopes`, `rowLimitsAndCleanup`, `exactLimits`.
- Criteria 2, 6, 8 and 10 — `exactLimits`, `binaryBudget`,
  `sharedBudgetStopsEitherDestination`, `binaryFailure`.
- Criteria 3 and 4 — `mappedValues`, `structuredValues`.
- Criterion 5 — `binaryInputs`, `directAndOutputOnlyHandle`,
  `malformedBinaryList`, `closeAllAfterFailure`.
- Criterion 7 — `streamingCutoff` and manager drain checks.
- Criteria 9 and 10 — `retrievalBounds`, `statementBounds`.

The pack guide matches these checks. Framework beta.11 executor skills
guidance is aligned with ExecutionCoordinator, JavaSkillInvoker and
ExecutorResourceIntegrationTest. Only supported public resources and
the v1 invocation cross the Framework boundary. The result processor is
package-private and introduces no registration or operator property.
