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
  Framework. Exercise real session resources with controlled JDBC streams.
- Enforce [row and combined byte limits](../future/data-extension.md#operator-controlled-resource-limits)
  incrementally. Stop on overflow without returning partial data. Preserve
  independent session limits and release owned resources on every exit.

## Acceptance criteria

- [ ] Reads and writes with `RETURNING` produce `rows` for zero, one or many
  rows. A single row stays in the array and no `rowCount` is added.
  Writes without a result set produce `affectedRows` including zero.
  Preserve aliases and case. Duplicate labels fail even on empty results
  with the label, one-based positions and alias guidance.
- [ ] Values match the design for booleans, whitespace and empty text, exact
  decimals, temporal precision and offsets, UUIDs, JSON and JSONB scalars and
  structures, and multidimensional native arrays with null elements.
  Bind a returned array passed to another skill as one JSONB value.
  Unmapped non-null values require driver text and fail if unavailable.
  Failed explicit conversion never silently falls back to text. SQL NULL
  and JSON null both produce JSON null.
- [ ] Assert the actual serialized types. Text resembling numbers or booleans
  stays text. Both JSON types preserve native values. Use `BigDecimal` for
  NUMERIC and DECIMAL without a double conversion. Preserve microseconds,
  the TIMETZ offset and unzoned values. Normalize TIMESTAMPTZ to UTC.
  UUIDs are lowercase and hyphenated. Explicit casts to text remain strings.
- [ ] Direct handles and output-only transforms work without a binary list.
  Resolve each non-null parameter named in `config.binary_parameters` through
  `invocation.resources().resolve(...)` after any input transform, including
  renamed or duplicated references. Bind handles with `setBinaryStream`.
  Repeated binds stream complete bytes. Unlisted strings stay
  text, including `ref://` strings. Missing, invalid, expired or foreign-session
  resource inputs fail before SQL. Explicit nulls bind SQL NULL.
- [ ] Stream non-null BYTEA through `invocation.resources().create(...)` and
  return its reference string under the column label. Verify identical bytes, including
  a zero-byte resource. SQL NULL produces no resource. Verify stream closure,
  access expiry, cancellation, partial failures and independent session limits.
- [ ] Exact limits succeed and one row or byte over fails, including across
  multiple rows. Count the serialized UTF-8 envelope, labels, escaping,
  multibyte text, references and bytes of every created resource once.
  Count returned rows including writes with `RETURNING` before transforms.
  Exclude update counts from the row
  cap and preserve successful SQL `LIMIT` results.
- [ ] A generated large result and an oversized individual value demonstrate
  early termination without materializing the full result. Verify JDBC and
  stream cleanup after failure. Record pgJDBC buffering and transaction
  assumptions that require confirmation on a real server.

## Context

GitHub PR 2, ticket 4 of 5. Combines [PG5](../phases/postgresql-implementation-roadmap.md#pg5--result-fidelity-and-retrieval-bounds)
and [PG7](../phases/postgresql-implementation-roadmap.md#pg7--session-binary-resources).
Use [PR 2.2 binding](postgresql-pr-2.2-sql-and-parameter-binding.md) and the
PR 2.1 policy and resource evidence. PR 2.5 proves the cross-skill round trip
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
- **Reassessment triggers:** Driver buffering or resource lifetime constraints prevent enforcing the agreed limits or preserving data.

## Pipeline notes

- Read the linked design sections as settled requirements and the roadmap
  as the verification plan. Choose implementation details within those bounds.
  Revisit a decision only if new evidence exposes a material conflict. Record
  the evidence and affected guarantee, then continue independent work.
- Stay on the PR 2 branch. A checkpoint may temporarily break a dependent
  build or test. Carry the exact failure into the owning follow-up without
  disabling checks. PR 2.5 must close every local deferral before sign-off.
- Prefer clean pre-release breaking changes within scope. Update affected
  callers, tests, fixtures and examples directly. Omit shims, aliases and
  migration paths. Document current behavior without design history or
  ticket sequencing.
- Local commits need no sync. Follow the [checkpoint rules](../phases/postgresql-implementation-roadmap.md#local-checkpoints).
  Record deferred checks, causes, follow-up owners and required reruns.
  Keep failures visible and close all deferrals before release.
