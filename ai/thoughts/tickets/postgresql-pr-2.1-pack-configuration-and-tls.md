# PR 2.1 — PostgreSQL: Establish the pack, named connections and TLS policy

## Outcome

Developers can install the PostgreSQL pack independently and configure
application-owned connections under a fixed operator policy. A missing
application setting must never redirect a skill to another application's
database or the executor owner's credentials. This ticket establishes the
configuration and driver boundary before SQL execution and connection handling.

## Requirements

- Create `extensions/postgresql` with the agreed [extension identity](../future/data-extension.md#extension-identity).
  Keep the root POM aggregation-only. Own dependencies, deterministic fixtures,
  tests and configuration guidance in the pack. Preserve Decisions independence.
- Verify the [Framework prerequisites](../future/data-extension.md#integration-dependencies)
  against the resolved artifact using supported public contracts. Exercise real
  Framework invocation with test-only declarations where needed. Keep standard
  JDBC test doubles and test credentials outside the runtime artifact.
- Implement [named connection selection](../future/data-extension.md#named-connections).
  Read the name from `skillConfig()` and the details only from
  `consumerExecutorConfig()` for both local and shared executors. No owner
  fallback, configuration merging, ambient lookup or runtime input overrides.
- Bind one immutable pack-owned Spring Boot `@ConfigurationProperties` bean
  under `loomspan-extensions.postgresql`. Follow the [operator lifecycle](../future/data-extension.md#operator-configuration-lifecycle)
  and validate the [operator settings and defaults](../future/data-extension.md#operator-controlled-resource-limits)
  at startup. Keep application credentials and connection details out of policy.
- Follow the [resource initialization guidelines](../../extension-feature-design-lens.md#resource-initialization-and-scalability).
  Limit startup to configuration, registration and lifecycle wiring. PR 2.3
  owns opening and closing connections during execution.
- Build pgJDBC connection settings from the permitted individual fields and
  enforce [transport security](../future/data-extension.md#transport-security).
  Reject invalid settings before opening a connection. Preserve the configured
  Java trust store and scope additional trust to the selected connection.

## Acceptance criteria

- [ ] Root and standalone module validation succeed. The pack builds and
  installs as `ai.loomspan.extensions:loomspan-postgresql:0.1.0-SNAPSHOT`
  with Java packages under `ai.loomspan.extensions.postgresql`. Its runtime
  dependencies exclude test fixtures and Decisions. Decisions still builds
  independently. Boot can load both artifacts without an eager database
  connection, unintended application DataSource or placeholder executor.
- [ ] Verify startup, validation, publication, restoration and shutdown with
  no application database attempts or pack workers. Cover an unused pack and
  a published but uninvoked test declaration. Closing either context must
  leave deferred resources uninitialized.
- [ ] Repeatable local checks exercise setup and teardown with controlled JDBC
  connections. They require no Docker, Testcontainers, PostgreSQL server,
  Cloud guest or external credentials. Record the actual Java, Maven,
  Framework, Boot and pgJDBC versions used.
- [ ] Use a test-only `@SkillExecutor(name = "postgresql")` with the
  installed Framework. Verify equivalent local configuration views,
  isolated foreign views and retained settings across publication. Verify
  `skillName()` returns `namespace:local-name` for the executing YAML leaf
  with both local and shared executors. Exercise cancellation, remaining time,
  diagnostics, session resources and transforms through supported APIs.
- [ ] Framework's strict `loomspan` binding coexists with the Boot policy
  prefix. Startup and owner republication succeed without a PostgreSQL
  entry. Lookup by executor name yields immutable empty maps for omitted
  or empty entries. Null, scalar and list entries fail structural validation.
  A foreign application can supply connections without an owner entry.
- [ ] A single namespace entry works for standalone applications. Two foreign
  applications using the same connection name select their own settings.
  Multiple names, Framework-resolved variables and the default port work.
  Missing names, missing required fields and missing foreign credentials
  produce explicit failures with zero connection attempts, including when
  matching owner credentials exist.
- [ ] Omitting resource settings yields the defaults in the linked operator
  table in every deployment. Exercise each default and permitted operator
  override, including independent positive engine and application limits.
  Invalid values and unknown keys under the policy prefix fail startup.
  Zero never means unlimited.
- [ ] Owner and consumer publications, including before first use, preserve
  the same policy bean. Neither executor map nor skill settings can change
  limits or SSL permissions. Restart applies changed startup settings.
  Compare resolved driver settings for retained and fresh invocations after
  connection, password or CA rotation. Cover a shared namespace and failed
  publication.
- [ ] Inspect effective driver settings. Only `verify-full` and `disable`
  are supported. By default only `verify-full` is permitted. Omission
  always selects chain and hostname verification, even when the operator
  allows plaintext. Require both operator permission and explicit connection
  opt-in for plaintext. Exercise each missing permission and reject unsupported
  or prohibited modes before connecting. Simulated certificate failure
  never triggers a weaker attempt.
- [ ] A valid multiline PEM adds trust only for its named connection. Other
  connections and global trust remain unchanged. Reject invalid certificates,
  filesystem paths, connection strings and arbitrary driver options. Field
  contents cannot inject a different destination or override driver policy.
- [ ] Pack guidance shows standalone and shared configuration without
  placeholders. Explain defaults, restart behavior and certificate handling.
  Hand off the policy bean and driver settings to PG4, buffering assumptions
  to PG5 and PG7, and outstanding live checks to the suite.

## Context

This is the first of five local tickets under GitHub PR 2. It combines
[PG1](../phases/postgresql-implementation-roadmap.md#pg1--independent-pack-and-verification-environment)
and [PG2](../phases/postgresql-implementation-roadmap.md#pg2--configuration-and-transport-security).
Verify the resolved artifacts against the [roadmap prerequisites](../phases/postgresql-implementation-roadmap.md#scope-and-starting-point),
including Framework PR 41 and the matching Decisions consumer. Use Decisions
as a packaging reference. Do not emulate missing-map behavior or change
Framework's public API. If a required contract is missing, record the gap
and pause only dependent work.

Spring Boot owns the policy lifecycle. Omit initialization callbacks,
first-use policy selection, comparisons, refresh listeners and per-generation
caches. Later tickets own SQL, connection handling, enforcement during
execution, results, binary streams and production registration. Deployment
network controls and changes in other repositories are outside this PR.

Local acceptance uses [level 1](../future/data-extension.md#release-and-provider-verification).
The Cloud Test Suite separately verifies live TLS, trust isolation, credential
rotation and database behavior against the same installed candidate before
[V1 qualification](../phases/postgresql-implementation-roadmap.md#pg8--release-qualification).
Controlled driver checks cannot establish live connectivity or TLS success.

## Execution profile

- **Recommended:** Full 6-Step Pipeline
- **Confidence:** high
- **Rationale:** Connection destinations, credentials, trust and engine policy cross application and publication boundaries.
- **Reassessment triggers:** A missing public Framework capability or unexpected Boot startup behavior changes the integration scope.

## Pipeline notes

- Read the linked design sections as settled requirements and the roadmap
  as the verification plan. Choose implementation details within those bounds.
  Revisit a decision only if new evidence exposes a material conflict. Record
  the evidence and affected guarantee, then continue independent work.
- Stay on the PR 2 branch. A checkpoint may temporarily break a dependent
  build or test. Carry the exact failure into the owning follow-up without
  disabling checks. PR 2.5 must close every local deferral before sign-off.
- Prefer clean pre-release breaking changes within scope. Update affected
  callers, fixtures, tests and examples directly. Omit shims, aliases and
  migration paths. Describe current behavior in consumer documentation
  without design history or ticket sequencing.
- A local commit needs no sync. Follow the [checkpoint rules](../phases/postgresql-implementation-roadmap.md#local-checkpoints)
  for temporary breakage. Record affected checks, cause, follow-up owner and
  required rerun. Preserve failures and resolve every deferral before release.
