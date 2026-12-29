# PR 2.4 — PostgreSQL: Preserve typed results and bound binary transfers

## Outcome

Skills can exchange structured rows and session-scoped binary data without
losing values or bypassing operator limits. One accounting rule covers JSON
and resource bytes before any output transform.

## Requirements

- Apply the complete [result contract](../future/data-extension.md#sql-execution-results)
  to JDBC result sets and update counts. Validate labels from metadata before
  reading rows. Preserve SQL nulls and fail explicitly on conversion errors.
- Extend prepared binding for [binary parameters](../future/data-extension.md#binary-input-parameters)
  and stream [binary results](../future/data-extension.md#binary-results)
  through public Framework resources. Keep lifetime and authorization with
  Framework. Supply controlled public resource interfaces and JDBC streams.
  PR 2.5 exercises real sessions and transforms through the installed executor.
- Enforce [row and combined byte limits](../future/data-extension.md#operator-controlled-resource-limits)
  incrementally. Stop on overflow without returning partial data. Preserve
  independent session limits and release owned resources on every exit.
- Process results and binary streams within [PR 2.3's operation lifecycle](postgresql-pr-2.3-connection-lifecycle.md#accepted-architectural-complexity).
  Observe its execution controls and close locally owned resources. Leave
  timeout coordination, physical cancellation and capacity release with PR 2.3.

## Accepted Architectural Complexity

- **Accepted** — PG5 applies finite [JDBC retrieval limits](../future/data-extension.md#jdbc-retrieval-limits)
  through PR 2.1's driver settings and the prepared statement. PG5 and PG7
  enforce exact result limits as the extension consumes rows and bytes.
- **Accepted** — PG5 owns [single-pass UTF-8 serialization](../future/data-extension.md#result-serialization)
  and returns complete JSON text as a Java `String`. PG7 charges resource
  streams to the same budget. Count actual output without a separate size
  model, full intermediate result tree or application mapper dependency.
  Serializer and buffer implementation choices remain open.
- **Architectural boundaries** — Keep autocommit. No required cursors,
  transaction coordination, SQL rewriting for limits, custom streaming or
  new settings. Buffer sizing is internal and needs live PG8 evidence.
- **Accepted limitation** — pgJDBC may materialize a value before exposing
  its stream or reject a result that would fit the final budget. Neither
  behavior alone warrants reopening the design. No heap ceiling is promised.

## Acceptance criteria

- [ ] Reads and writes with `RETURNING` produce `rows` for zero, one or many
  rows. A single row stays in the array and no `rowCount` is added.
  Writes without a result set produce `affectedRows` including zero.
  Preserve aliases and case. Duplicate labels fail even on empty results
  with the label, one-based positions and alias guidance.
- [ ] For both envelopes, compare the returned string's UTF-8 length with
  the actual JSON charge. Exercise overflow on the closing delimiter,
  including any buffered bytes flushed at completion. No partial result
  escapes. With interleaved JSON and
  binary output, verify overflow when either destination exhausts the shared
  budget and the other still has bytes to write.
- [ ] Check actual serialized values against the linked result mappings.
  Preserve booleans, whitespace, empty strings and text resembling numbers
  or booleans. Keep explicit casts to text as strings. Preserve numeric
  precision, using `BigDecimal` for NUMERIC and DECIMAL without conversion
  through double. Preserve microseconds, TIMETZ offsets and unzoned values.
  Normalize TIMESTAMPTZ to UTC. Return lowercase, hyphenated UUIDs.
- [ ] Preserve JSON and JSONB scalars and structures, multidimensional native
  arrays and null elements. SQL NULL and JSON null both yield JSON null.
  A returned array passed to another skill binds as one JSONB value.
  Require driver text for unmapped non-null values and fail if unavailable.
  Fail explicit conversion errors without falling back to text.
- [ ] Supply the final input shapes for direct, output-only and transformed
  calls. Direct handles work without a binary list.
  Resolve each non-null parameter named in `config.binary_parameters` through
  `invocation.resources().resolve(...)` after any input transform, including
  renamed or duplicated references. Bind handles with `setBinaryStream`.
  Repeated binds stream complete bytes. Unlisted strings stay
  text, including `ref://` strings. Missing inputs and resolution failures
  fail before SQL. Explicit nulls bind SQL NULL.
- [ ] Stream non-null BYTEA through `invocation.resources().create(...)` and
  return its reference string under the column label. Verify identical
  bytes, including a zero-byte resource. SQL NULL produces no resource.
  Cover stream closure, cancellation, partial failures and propagation of
  resource access and session limit failures.
- [ ] Cancel during streaming and expire the query budget during retrieval
  after partial progress. Verify processing stops, streams and result sets
  close, and opening a new stream or reading another row grants no extra time.
- [ ] With driver and session limits satisfied, succeed at the exact row
  and byte limits. Fail one row or byte over, including across multiple
  rows. Count the UTF-8 envelope, labels,
  escaping, multibyte text, references and bytes of each created resource
  once. Count rows before transforms, including writes with `RETURNING`.
  Exclude update counts from the row cap and preserve successful SQL `LIMIT`
  results.
- [ ] Inspect the effective pgJDBC buffer and statement row limits under
  default and overridden policy. Verify finite bounds before execution,
  room to detect an excess row, and unchanged autocommit. Select and document
  an initial internal sizing rule from available driver evidence. Local
  acceptance needs no live run. PG8 validates sizing and informs adjustments
  before V1 qualification.
- [ ] Use generated rows, an oversized value and a controlled BYTEA stream.
  Verify the extension stops requesting rows or stream data once overflow
  is detected. Simulate independent driver rejection before rows reach the
  extension. Verify failure without partial output and cleanup on both paths.

## Context

GitHub PR 2, ticket 4 of 5. Combines [PG5](../phases/postgresql-implementation-roadmap.md#pg5--result-fidelity-and-retrieval-bounds)
and [PG7](../phases/postgresql-implementation-roadmap.md#pg7--session-binary-resources).
Use [PR 2.2 binding](postgresql-pr-2.2-sql-and-parameter-binding.md) and the
PR 2.1 policy and dependency evidence. PR 2.5 proves the cross-skill round trip
through the installed executor. Carry real conversions, retrieval behavior,
BYTEA fidelity and combined limits into the live handoff.

Use deterministic Extensions checks with test-only JDBC doubles. No database,
Docker, Cloud installation or external credentials are needed for local
acceptance. The separate Cloud Test Suite owns [live verification](../future/data-extension.md#release-and-provider-verification)
of the same candidate before V1 release. Keep changes in this repository.

## Execution profile

- **Recommended:** Full 6-Step Pipeline
- **Confidence:** high
- **Rationale:** Result fidelity, bounded retrieval and session resource lifetimes interact across driver and Framework boundaries.
- **Reassessment triggers:** The driver cannot enforce finite retrieval bounds
  or the pack cannot preserve agreed result and resource guarantees. Expected
  buffering and independent driver rejection are accepted limitations.

## Pipeline notes

- Read the linked design sections as settled requirements and the roadmap
  as the verification plan. Choose implementation details within those bounds.
  Revisit a decision only if new evidence exposes a material conflict. Record
  the evidence and affected guarantee, then continue independent work.
- Stay on the PR 2 branch. Local commits need no sync. Under the
  [checkpoint rules](../phases/postgresql-implementation-roadmap.md#local-checkpoints),
  temporary breakage of dependent builds or tests is allowed. Keep checks
  enabled. Record affected checks, exact failures, causes, follow-up owners
  and required reruns. PR 2.5 must close every local deferral before sign-off.
- Prefer clean pre-release breaking changes within scope. Update affected
  callers, tests, fixtures and examples directly. Omit shims, aliases and
  migration paths. Document current behavior without design history or
  ticket sequencing.
