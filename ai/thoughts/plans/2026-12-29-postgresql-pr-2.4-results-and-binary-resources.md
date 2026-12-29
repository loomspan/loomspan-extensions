# PostgreSQL results and binary resources implementation plan

[Ticket](../tickets/postgresql-pr-2.4-results-and-binary-resources.md) ·
[Research and driver evidence](../research/2026-12-29-postgresql-pr-2.4-results-and-binary-resources.md) ·
[Mappings](../future/data-extension.md#sql-execution-results) ·
[PG5 and PG7](../phases/postgresql-implementation-roadmap.md#pg5--result-fidelity-and-retrieval-bounds)

## Overview

Under `extensions/postgresql/src/main/java/ai/loomspan/extensions/postgresql`,
`PostgresqlConnections.java:146–169` binds inside the worker and calls checked
work. Only tests supply work. Implement one package-private result processor
usable as this callback with the same engine policy and invocation resources.
Execute once and return complete JSON text. Keep preparation and binding
inside the manager. Use its checkpoint throughout, including before and
after blocking calls. The manager alone decides cutoff, abort and release.

## Contract and Compatibility Impact

| Surface | Owner and treatment |
| --- | --- |
| Framework dependency | Preserve v1 final input, captured resources and live controls. Framework owns transforms, authorization, publication and lifetime. |
| Configuration and skill author | Add optional leaf `binary_parameters`. Preserve existing SQL, input and startup policy rules. |
| Result, failure and diagnostics | Pack produces the two envelopes below. Keep original exceptions, causes and SQLSTATE available for executor diagnostics. No replay or partial success. |
| External integration | Apply finite pgJDBC bounds on the existing fresh autocommit connection. A failed retrieval can follow a committed write. |
| Extension consumer and internal | Update internal binding callers, fixtures and pack guide together. No supported Java or Spring surface change, new settings for operators, registration, shared infrastructure or Java-to-Go coordination. |

Pipeline notes aligned. No existing callable PostgreSQL consumer. Installed
execution, diagnostics and actual session flows belong to PG6.

## Phase 1 — Retrieval and serialization

- In `ConnectionSettings.resolve` (lines 30–73) set `maxResultBuffer` to
  decimal bytes, twice maxResultBytes saturating at Long.MAX_VALUE. This
  allows typical hex BYTEA expansion while bounding driver payload independently.
  Prefixes, stored JSON whitespace and pgJDBC's heap-based clamp can still
  cause earlier rejection. Preserve identifiable maxResultBuffer failures
  distinctly. A communication SQLSTATE alone is insufficient evidence.
- In the operation's published statement scope set `setMaxRows` before SQL
  to min(maxRows + 1L, Integer.MAX_VALUE). pgJDBC 42.7.14 lacks a working
  large setter. At the int endpoint even that many empty objects cannot
  fit a Java String, so a truncated success is impossible. Leave SQL,
  autocommit and fetching mode untouched.
- In `PostgresqlResults` call `execute()` once after a checkpoint. On false
  emit only `affectedRows` using `getLargeUpdateCount()`, including zero.
  Reject a negative no-result sentinel. On true own the ResultSet. Collect
  exact labels by index before next(), reporting duplicates with label,
  one-based positions and unique SQL alias guidance. Emit only `rows` as an
  array. Check each successful next against the cap before reading values,
  including RETURNING. Stop at the first excess row.
- Use the pack's Jackson 3 UTF-8 generator with an invocation-local output
  stream backed by a modest growable byte buffer. Enforce one long remaining
  balance by comparing each write length before subtracting and appending.
  Guard buffer representation limits without allocating the configured maximum.
  Flush before fetching more rows and before resource transfer so pending
  bytes cannot escape accounting. Explicitly finish both envelopes, close
  the generator and decode accepted bytes once as UTF-8 only on success.
  Discard failed output. Avoid automatic content completion on error.
  No application mapper, size estimator, result tree or second serialization.

- [x] Driver bounds, envelopes, row overflow and final bytes pass the
  [focused checks](2026-12-29-postgresql-pr-2.4-results-and-binary-resources-testing.md).

## Phase 2 — Values by column index

Use PostgreSQL type names alongside JDBC metadata. Distinguish bytea from
other binary codes, bool from bit strings and zoned types from plain time
and timestamp even when JDBC codes overlap. Use null-aware getters and
wasNull where necessary. Fail explicitly on inconsistent nulls or mapped
conversion failures. Keep SQL NULL as JSON null throughout.

| Family | Emission |
| --- | --- |
| Boolean, character, text and casts to text | Boolean or exact driver string including whitespace. Unmapped types require driver text even when it looks structured. |
| Integers, decimal, floating point | Exact integers, getBigDecimal for NUMERIC and DECIMAL, finite float/double with round-trip precision. Reject nonfinite numbers. |
| Date, time, timetz, timestamp, timestamptz | Typed java.time getters and ISO formatters retaining seconds and microseconds. Keep OffsetTime offset, emit OffsetDateTime as UTC Instant, keep local values unzoned. |
| UUID | Typed UUID canonical string. |
| JSON, JSONB | Parse one complete value and stream tokens to the generator with checkpoints. Preserve numeric lexemes as numbers, reject malformed or trailing input. |
| JDBC array | Recurse on VALUE at index 2 of Array.getResultSet() using element metadata. Ignore INDEX and subscript bounds. Check each element without charging outer rows. Close nested results and their own statements and free each Array even on failure. |

- [x] Mapping, failure and array rebinding checks pass.

## Phase 3 — Binary streams

Extend `PostgresqlStatement.java:17–71` to read a list of nonblank final
names when configured. Match exact SQL occurrences, ignoring unreferenced
input. Check presence first. Bind explicit null normally. For each listed
non-null bind, call resources.resolve(value) even for handles. Bind other
SkillResource values directly. Leave all other values on their typed paths.

Make the per-call binding owner closeable inside the operation. Track each
fresh reader before setBinaryStream and retain through execution, including
drivers that defer reads. Choose the no-length setter to avoid a separate
host contentLength scan (Framework StoredResource.java:61–70). pgJDBC may
copy during binding. Check through single and bulk reads, preserving causes
through IOException as needed. Always attempt every close, suppressing
secondary cleanup failures. Never charge input against output.

For each non-null BYTEA, own getBinaryStream in a resource scope and call
resources.create(null, null, writer). Within the callback copy fixed-size
chunks, checking the same operation and charging the shared balance before
each write. Read at most the remaining allowance plus one probe byte using
overflow-safe arithmetic. Never close or retain Framework's destination.
Write the returned reference as a string, including for empty content.
Preserve session and access failures. Framework retains published resources
even if a later column fails. Add no cleanup service or separate timer.

- [x] Binary, shared budget, cutoff and complete pack checks pass.

## Skill-Authoring Documentation Impact

Affected within `extensions/postgresql/README.md`. Add a final-input example,
mapping table, envelope examples and limits backed by the focused checks.
Explain driver sizing as internal, possible materialization, session limits,
committed effects and the current absence of callable registration.
Framework beta.11 `skill-authoring/executor-skills.md` is aligned with
ExecutionCoordinator:177–200, JavaSkillInvoker:35–39 and ExecutorResourceIntegrationTest.
No generic topic or coverage change. Carry live sizing, conversions,
BYTEA and combined-limit checks to PG8 before qualification.
