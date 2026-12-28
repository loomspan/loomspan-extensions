# PR 2.5 — PostgreSQL: Integrate the executor and verify the installed consumer

## Outcome

An independent application installs the PostgreSQL JAR and declares customer
skills using ordinary YAML. The example proves execution through the complete
pack and produces an identifiable candidate for live qualification.

## Requirements

- Register the reference-only PostgreSQL executor once through normal Boot
  discovery. Use a Spring bean method annotated `@SkillExecutor(name = "postgresql")`
  with exactly one v1 `SkillExecutorInvocation`. Integrate PR 2.1–2.4
  configuration, SQL, pooling, result and resource paths. Framework owns
  authorization, schema validation, transforms and session lifetime.
- Implement [failure semantics](../future/data-extension.md#error-handling-and-retries)
  and enforce query timeout, earlier deadlines and cancellation across physical
  work. Never automatically retry SQL. A write can commit before failure becomes
  observable and downstream processing cannot undo a commit. Use the existing
  Framework failure and diagnostic APIs without adding Framework exceptions,
  recovery paths or database-specific Framework behavior.
- Deliver the independent `extensions/postgresql/examples/customers` application
  using the [customer skills](../future/data-extension.md#example-postgresql-skills).
  Keep it runnable against PostgreSQL. Exercise the installed JAR locally
  with real Framework execution and controlled JDBC only in tests.
- Complete [level 1 qualification](../phases/postgresql-implementation-roadmap.md#level-1--extensions),
  consumer documentation and the handoff for live testing.

## Acceptance criteria

- [ ] Clean root validation, pack installation and separate consumer verification
  follow the roadmap sequence. The example resolves the installed JAR without
  pack source or internal imports. Boot discovers the executor exactly once.
  Installation alone exposes no callable skill. Decisions works alone and
  alongside PostgreSQL without an unintended DataSource. Both installed packs
  start without placeholder executor entries. Verify the separate Spring Boot
  policy prefix. Startup, validation, publication and restoration attempt
  zero application database connections.
- [ ] Declared create and find skills exercise the integrated pool, binding
  and result paths. Verify expected JDBC operations, direct and JSLT inputs,
  output transforms and schemas, empty results and complete business results.
  Local and shared namespaces select the captured application's `postgresql`
  entry by executor name, even when the shared owner omits it. A missing
  consumer entry permits publication but fails on invocation before JDBC,
  as do missing credentials. Neither case can fall back to the owner. Exercise
  successful credential rotation and retained work through the installed
  executor. A separate owner publication leaves running policy and pools intact.
  Only engine restart applies changed operator properties.
- [ ] Two skills round-trip binary content in one session through the installed
  pack. Verify expiry and combined JSON and resource accounting. An output
  transform that reduces the result cannot bypass a row or byte limit.
- [ ] Invalid input or configuration fails before its prohibited effect.
  Database failures preserve causes and useful diagnostics through
  `invocation.diagnostics().error(...)`, including available SQLSTATE.
  Propagate failure even if diagnostics fail. A simulated ambiguous write or
  downstream transform failure causes no replay or compensating rollback.
- [ ] Controlled waits during acquisition, execution and retrieval show that
  cancellation and the earlier applicable timeout stop work and release
  physical resources. Distinguish acquisition and query timeouts. Exercise
  a shorter Framework deadline and a shorter operator limit independently.
  Verify capacity recovery and successful subsequent use.
  A caller timeout alone cannot establish cleanup.
- [ ] Close all earlier local deferrals and rerun affected checks on the final
  candidate. Record prerequisites, commands, resolved versions, counts, skips,
  limitations, installed JAR digest and matching POM location. Identify the
  [mandatory live scenarios](../phases/postgresql-implementation-roadmap.md#level-2--standalone-live-postgresql-in-loomspan-cloud-test-suite)
  for the same artifact. Include the resolved dependency versions and digest
  comparison needed to identify it across Windows and WSL. Mark release
  verification pending until all required live scenarios and teardown pass.
  Corrections to the candidate require fresh qualification.
- [ ] Pack and example guides cover setup, schema prerequisites, execution,
  startup policy under `loomspan-extensions.postgresql`, application connections
  under Framework's `loomspan.executor-config`, TLS, restart and publication,
  SQL and type rules,
  limits, diagnostics, committed writes, pooled session state and resource
  expiry. Document the tested combination and distinguish local evidence
  from live behavior. Make no unverified provider claims.

## Context

GitHub PR 2, ticket 5 of 5. Covers [PG6](../phases/postgresql-implementation-roadmap.md#pg6--executor-failures-and-independent-consumer)
and the Extensions portion of [PG8](../phases/postgresql-implementation-roadmap.md#pg8--release-qualification).
Integrate [PR 2.3 pools](postgresql-pr-2.3-pool-lifecycle.md) and
[PR 2.4 results and resources](postgresql-pr-2.4-results-and-binary-resources.md)
with the preceding configuration and binding work. Review all checkpoint
handoffs. A skipped, failed or mismatched live run blocks V1 release.
Artifact publication, Cloud deployment, suite implementation and Supabase
verification remain separate.

Use deterministic Extensions checks with test-only JDBC doubles. No database,
Docker, Cloud installation or external credentials are needed for local
acceptance. The separate Cloud Test Suite owns [live verification](../future/data-extension.md#release-and-provider-verification)
of the same candidate before V1 release. Keep changes in this repository.

## Execution profile

- **Recommended:** Full 6-Step Pipeline
- **Confidence:** high
- **Rationale:** Executor registration, external effects, cancellation and independent installation require end-to-end evidence.
- **Reassessment triggers:** Any unresolved earlier contract, physical cleanup failure or incompatible Framework artifact changes the integration scope.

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
