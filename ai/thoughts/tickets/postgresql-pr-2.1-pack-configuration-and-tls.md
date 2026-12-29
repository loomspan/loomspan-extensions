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
  during research using the resolved artifact, supported public contracts
  and existing Framework and Decisions evidence. Keep standard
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

## Accepted Architectural Complexity

- **Accepted** — Research dependencies and compile the pack. PR 2.1–2.4
  test PostgreSQL behavior with controlled inputs. PR 2.5 verifies Framework
  integration through the installed production executor.
- **Architectural boundaries** — No temporary or permanent test executor,
  compatibility probe or replica of Framework's generic contract suite.
- **Accepted limitation** — A compatible signature can conceal a behavioral
  mismatch until PR 2.5. Resolve it before qualification. Keep live checks.

## Acceptance criteria

- [ ] Root and standalone module validation succeed. The pack builds and
  installs as `ai.loomspan.extensions:loomspan-postgresql:0.1.0-SNAPSHOT`
  with Java packages under `ai.loomspan.extensions.postgresql`. Its runtime
  dependencies exclude test fixtures and Decisions. Decisions still builds
  independently. Boot can load both artifacts without an eager database
  connection, unintended application DataSource or placeholder executor.
- [ ] Startup and unused shutdown leave deferred resources uninitialized,
  with no application database attempts or pack workers.
- [ ] Repeatable local checks exercise setup and teardown with controlled JDBC
  connections. They require no Docker, Testcontainers, PostgreSQL server,
  Cloud guest or external credentials. Record the actual Java, Maven,
  Framework, Boot and pgJDBC versions used.
- [ ] Record the resolved dependency and evidence for name-based consumer
  configuration, qualified leaf identity, lifecycle observations, diagnostics,
  resources and transforms. Compile against it. Identify unknowns for PR 2.5.
- [ ] Framework's strict `loomspan` binding coexists with the Boot policy
  prefix. Startup succeeds without a PostgreSQL entry.
- [ ] Supply controlled local and foreign configuration views, including
  empty maps. Two consumers using the same name select their own settings.
  Multiple names, resolved values and the default port work.
  Missing names, missing required fields and missing foreign credentials
  produce explicit failures with zero connection attempts, including when
  matching owner credentials exist.
- [ ] Omitting resource settings yields the defaults in the linked operator
  table in every deployment. Exercise each default and permitted operator
  override, including independent positive engine and application limits.
  Invalid values and unknown keys under the policy prefix fail startup.
  Zero never means unlimited.
- [ ] Compare driver settings for supplied connection, password and CA
  snapshots under one policy bean. Neither executor map nor skill settings
  can change limits or SSL permissions. Restart applies changed startup
  settings. PR 2.5 verifies actual publication and variable resolution.
- [ ] Inspect effective driver settings. Only `verify-full` and `disable`
  are supported. By default only `verify-full` is permitted. Omission
  always selects chain and hostname verification, even when the operator
  allows plaintext. Require both operator permission and explicit connection
  opt-in for plaintext. Exercise each missing permission and reject unsupported
  or prohibited modes before connecting. Verify the settings allow no
  fallback to a weaker mode. PR 2.3 tests failed connection attempts.
- [ ] A valid multiline PEM adds trust only for its named connection. Other
  connections and global trust remain unchanged. Reject invalid certificates,
  filesystem paths, connection strings and arbitrary driver options. Field
  contents cannot inject a different destination or override driver policy.
- [ ] Pack guidance shows standalone and shared configuration without
  placeholders. Explain defaults, restart behavior and certificate handling.
  Hand off the policy bean and driver settings to PG4 and PG5. Identify
  pgJDBC buffer controls for [PR 2.4](postgresql-pr-2.4-results-and-binary-resources.md),
  which owns retrieval limits and internal sizing. Hand off live checks to the suite.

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
- Stay on the PR 2 branch. Local commits need no sync. Under the
  [checkpoint rules](../phases/postgresql-implementation-roadmap.md#local-checkpoints),
  temporary breakage of dependent builds or tests is allowed. Keep checks
  enabled. Record affected checks, exact failures, causes, follow-up owners
  and required reruns. PR 2.5 must close every local deferral before sign-off.
- Prefer clean pre-release breaking changes within scope. Update affected
  callers, fixtures, tests and examples directly. Omit shims, aliases and
  migration paths. Describe current behavior in consumer documentation
  without design history or ticket sequencing.
