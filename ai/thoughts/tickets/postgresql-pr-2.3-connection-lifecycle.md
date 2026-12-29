# PR 2.3 — PostgreSQL: Coordinate each database operation from admission through cleanup

## Outcome

Concurrent applications share finite engine capacity while each invocation
uses its captured connection settings. Publishing new credentials leaves
previously admitted work able to finish with its original settings.

## Requirements

- Implement the [connection lifecycle](../future/data-extension.md#connection-lifecycle)
  using the driver settings and immutable [startup policy](../future/data-extension.md#operator-configuration-lifecycle)
  from PR 2.1. Each invocation opens a fresh pgJDBC connection from its
  captured application settings for one statement. Keep database sessions
  local to the invocation. Do not add a connection pool, housekeeping scheduler,
  per-generation connection registry or retirement listener.
- Enforce the [operator limits](../future/data-extension.md#operator-controlled-resource-limits)
  per engine and per application. Key application capacity by the executing
  YAML leaf's full namespace from `skillName()`. One allowance covers all
  skills, named connections and publications of that application. Keep
  accounting independent of generation IDs and Cloud naming conventions.
  Defer advanced scheduling, reservations and prioritization.
- Apply [bounded acquisition](../future/data-extension.md#resource-availability-and-contention)
  across both waiting and connecting. Observe deadlines and cancellation.
  Keep capacity charged through physical cleanup, including a connection
  that arrives after the caller times out.
  Use only supported Framework lifecycle APIs.
- Coordinate the separate query budget across execution, retrieval and result
  processing. Act on live Framework cancellation and earlier deadlines,
  including while JDBC is blocked. Coordinate physical cancellation and
  completion under the [database operation lifecycle](../future/data-extension.md#database-operation-lifecycle).

## Accepted Architectural Complexity

- **Accepted** — PR 2.3 owns one lifecycle per database operation, both
  operator budgets, JDBC cancellation and release of both capacity slots.
  PR 2.4 closes its result sets and streams within that lifecycle. PR 2.5
  integrates and verifies it through the installed executor.
- **Architectural boundaries** — Framework owns invocation deadlines and
  cancellation. No mirrored Framework lifecycle, independent phase monitors
  or shared cross-pack lifecycle library. Prefer local resource ownership.
  Threading, timers and driver cancellation mechanisms remain implementation
  choices within these boundaries.

## Acceptance criteria

- [ ] The connection manager remains inactive through startup and unused
  shutdown. Verify zero connection attempts and no database workers.
- [ ] Repeated and simultaneous calls use distinct connections even with
  identical settings. Observe that the driver receives only the selected
  application's named settings. Supply retained and fresh snapshots in
  overlapping calls. Delayed first use preserves the original credentials
  and CA. PR 2.5 verifies capture across actual publications.
- [ ] Saturate one application with slow operations spanning skills and
  connection names. Change supplied settings for the same namespace and
  verify new work still waits. A second namespace with the same owner
  prefix can use spare engine slots. Saturate
  the engine across applications and verify no further connection opens
  until release. Count operations and connections through cleanup.
- [ ] Exercise a burst of short calls during slow queries. Verify time spent
  waiting reduces the remaining connection budget. Cancel or expire calls
  while waiting and connecting, including an earlier Framework deadline.
  Late grants and connections never start SQL.
- [ ] Use controlled statements and result sets to block execution and
  retrieval separately. Time spent executing reduces the query budget left
  for retrieval. Test operator expiry, earlier Framework deadlines and live
  cancellation independently. Observe physical cancellation attempts.
- [ ] Race cancellation with completion and delay physical cleanup. While
  cleanup is blocked, neither slot is reusable. After cleanup, verify both
  limits recover exactly once and subsequent contenders still obey them.
- [ ] Simulate connection failure, including certificate rejection when
  plaintext is permitted by policy but the connection uses `verify-full`.
  Observe one connection attempt, no downgrade and no SQL execution.
- [ ] Verify cleanup on success, connection failure, partial initialization,
  execution failure, cancellation and shutdown. Neither limit leaks capacity
  or releases it before physical cleanup, even after caller timeout. Prove
  subsequent acquisition succeeds without replaying SQL. Leave no idle
  connections and safely reclaim application accounting after work and
  waiters leave.

## Context

GitHub PR 2, ticket 3 of 5. [PG4](../phases/postgresql-implementation-roadmap.md#pg4--per-invocation-connections-and-contention)
depends on [PR 2.1](postgresql-pr-2.1-pack-configuration-and-tls.md).
Use the PG2 policy and driver settings from the PR 2.1 handoff. PR 2.4
covers result and stream cleanup. PR 2.5 verifies statement cleanup and
integrates the full path. Hand off server connection counts, cancellation
traffic, contention, credential rotation and shutdown to live verification.

Use deterministic Extensions checks with test-only JDBC doubles. No database,
Docker, Cloud installation or external credentials are needed for local
acceptance. The separate Cloud Test Suite owns [live verification](../future/data-extension.md#release-and-provider-verification)
of the same candidate before V1 release. Keep changes in this repository.

## Execution profile

- **Recommended:** Full 6-Step Pipeline
- **Confidence:** high
- **Rationale:** Deadlines, cancellation and connection ownership must hold across concurrent applications.
- **Reassessment triggers:** Driver behavior prevents bounded acquisition, reliable cleanup or accurate capacity accounting.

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
