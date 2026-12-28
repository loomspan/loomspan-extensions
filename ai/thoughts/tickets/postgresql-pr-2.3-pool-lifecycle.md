# PR 2.3 — PostgreSQL: Bound connection pools across application publications

## Outcome

Concurrent applications share finite engine capacity while each invocation
uses its captured connection settings. Publishing new credentials leaves
previously admitted work able to finish with its original settings.

## Requirements

- Implement [lazy HikariCP pools](../future/data-extension.md#connection-pooling)
  and one shared housekeeping scheduler per engine. Key pools only by
  `consumerConfigGenerationId()` and named connection. Never compare credentials
  or configuration for reuse. Inject the [immutable Spring Boot policy](../future/data-extension.md#operator-configuration-lifecycle)
  from PR 2.1 into one engine-wide connection manager. Share its
  [operator limits](../future/data-extension.md#operator-controlled-resource-limits)
  across all pools. Defer advanced scheduling, reservations and prioritization.
- Apply the [resource initialization guidelines](../../extension-feature-design-lens.md#resource-initialization-and-scalability).
  Register the lightweight retirement listener before staging the initial
  generation. Defer pools and housekeeping work until execution needs them.
  Prefer Spring and HikariCP lifecycle support for creation and cleanup.
- Enforce independent limits on operations, physical connections and pool
  size across overlapping generations. Apply [bounded acquisition](../future/data-extension.md#resource-availability-and-contention)
  and observe Framework deadlines and cancellation throughout waits.
- Follow [generation retirement](../future/data-extension.md#generation-based-resource-lifecycle)
  and the agreed [session cleanup contract](../future/data-extension.md#database-session-cleanup).
  Keep ownership inside the pack and use only supported Framework lifecycle APIs.

## Acceptance criteria

- [ ] Startup, validation, publication and restoration create no pools, start
  no PostgreSQL workers or housekeeping tasks and make no connection attempts
  for unused connections. Retirement and shutdown of never-used generations
  leave deferred resources uninitialized.
- [ ] Concurrent first calls for one generation and connection name share one
  pool. Other names remain uninitialized until used. Failed initialization
  releases partially acquired resources. A cancelled or expired caller cannot
  start SQL or invalidate a pool still needed by another caller.
- [ ] Different names or applications never share a pool. Successful
  republication, even with identical settings, creates fresh pools on demand.
  Failed publication and publication of a separate owner namespace leave
  serving pools intact. Publishing a shared owner/consumer namespace advances
  the application generation while operator policy remains fixed. No policy
  change resizes a running pool or interrupts admitted work.
- [ ] After rotation or removal, retained work first acquiring a connection
  still uses its original generation. New admissions cannot borrow retired
  credentials. Overlapping generations use the same injected policy and
  aggregate capacity even if retained work reaches the manager first.
- [ ] Real HikariCP with controlled connections demonstrates the per-pool
  maximum, idle retirement, shared scheduler and aggregate counts under
  concurrency. Idle physical connections count against capacity. Creation
  failures, cancellation and concurrent retirement neither leak capacity nor
  release it prematurely. Idle reclamation never interrupts active work.
- [ ] Contention ends at the acquisition timeout or earlier Framework deadline
  or cancellation. No late grant starts cancelled work. Timeouts fail explicitly
  and subsequent work can acquire recovered capacity without SQL replay.
- [ ] `SkillReloader.onGenerationRetired()` releases the retired generation's
  pools after retained physical work finishes. Idle cleanup remains effective
  with a missed callback. Identify which resources remain after the last
  invocation and verify idle retirement releases eligible physical capacity.
  Shutdown releases all
  pools, listeners and scheduler resources. No custom SQL session reset is
  introduced. Rely on HikariCP cleanup without `DISCARD ALL`. Guidance
  describes SQL session state that may survive pool reuse.

## Context

GitHub PR 2, ticket 3 of 5. [PG4](../phases/postgresql-implementation-roadmap.md#pg4--connection-pools-contention-and-retirement)
depends on [PR 2.1](postgresql-pr-2.1-pack-configuration-and-tls.md).
Review the startup binding evidence and any open checkpoint issues. PR 2.5
connects the executor to these pools. Hand off actual server connection
counts, contention, generation isolation and shutdown to live verification.

Use deterministic Extensions checks with test-only JDBC doubles. No database,
Docker, Cloud installation or external credentials are needed for local
acceptance. The separate Cloud Test Suite owns [live verification](../future/data-extension.md#release-and-provider-verification)
of the same candidate before V1 release. Keep changes in this repository.

## Execution profile

- **Recommended:** Full 6-Step Pipeline
- **Confidence:** high
- **Rationale:** Concurrency, tenant isolation and physical resource ownership span generation and engine lifetimes.
- **Reassessment triggers:** Missing retirement guarantees or driver behavior that prevents accurate capacity accounting requires reassessment.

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
