# PR 2.1 — PostgreSQL: Establish the pack, named connections and TLS policy

## Outcome

Developers can install the PostgreSQL pack independently and configure
application-owned connections under a fixed operator policy. A missing
application setting must never redirect a skill to another application's
database or the executor owner's credentials. This ticket establishes the
configuration and driver boundary before SQL execution and pooling.

## Requirements

- Create `extensions/postgresql` with the agreed [extension identity](../future/data-extension.md#extension-identity).
  Keep the root POM aggregation-only. Own dependencies, deterministic fixtures,
  tests and configuration guidance in the pack. Preserve Decisions independence.
- Verify the [Framework prerequisites](../future/data-extension.md#integration-dependencies)
  against the resolved artifact using supported public contracts. Exercise real
  Framework invocation with test-only declarations where needed. Keep standard
  JDBC test doubles and test credentials outside the runtime artifact.
- Implement [named connection selection](../future/data-extension.md#named-connections).
  Framework derives the `postgresql` key from the executor's local name.
  Read the connection name from `skillConfig()` and connection details from
  `consumerExecutorConfig()`. Use captured Framework application settings
  without merging, ambient lookup, owner fallback or runtime input overrides.
  Framework PR 34.1 supplies equivalent maps for a local leaf. Use the
  same lookups in both deployment models. An empty foreign map never
  authorizes owner credentials. No namespace detection API is needed.
- Implement the [operator lifecycle](../future/data-extension.md#operator-configuration-lifecycle)
  and validate [all operator settings and defaults](../future/data-extension.md#operator-controlled-resource-limits).
  Register one immutable pack-owned Spring Boot `@ConfigurationProperties`
  bean under `loomspan-extensions.postgresql`. Bind and validate eagerly at
  startup. Exclude connection details and credentials. Applications and skills
  cannot raise or lower limits or change permitted SSL modes. Keep policy
  independent of Framework configuration maps and publication generations.
- Follow the [resource initialization guidelines](../../extension-feature-design-lens.md#resource-initialization-and-scalability).
  Keep startup limited to lightweight configuration, registration and lifecycle
  wiring. Leave expensive database resources to PR 2.3 on first use.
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
- [ ] With the pack installed and no PostgreSQL skill invoked, startup
  validates policy without creating database pools, launching pack-owned
  workers or scheduling housekeeping. Cover both an unused installation
  and a published but uninvoked test declaration. Closing either context
  does not initialize deferred resources.
- [ ] Repeatable local checks exercise setup and teardown with controlled JDBC
  connections. They require no Docker, Testcontainers, PostgreSQL server,
  Cloud guest or external credentials. Record the actual Java, Maven,
  Framework, Boot, pgJDBC and HikariCP versions used.
- [ ] Evidence from the installed Framework demonstrates equivalent local
  configuration views, isolated foreign views, retained generation identities
  and retirement notifications. Exercise cancellation, remaining time,
  diagnostics, session resources and transforms through supported APIs.
- [ ] Framework's strict `loomspan` binding coexists with the separate Boot
  policy prefix. Use a test-only `@SkillExecutor(name = "postgresql")`
  declaration. Startup and owner republication succeed without a PostgreSQL
  entry. Omitted and empty entries yield immutable empty maps. Present null,
  scalar and list entries fail structural validation. A foreign application
  can supply connections without any matching owner configuration.
- [ ] A single namespace entry works for standalone applications. Two foreign
  applications using the same connection name select their own settings.
  Multiple names, Framework-resolved variables and the default port work.
  Missing names, missing required fields and missing foreign credentials
  produce explicit failures with zero connection attempts, including when
  matching owner credentials exist.
- [ ] Omitting resource settings yields all ten defaults in the linked
  operator table in every deployment. Exercise each default and permitted
  operator override, including zero minimum idle connections. Invalid values
  and unknown keys under the policy prefix fail startup before any invocation.
  Zero never means unlimited. Verify no application database connection
  attempts during initialization, validation, publication or restoration.
- [ ] The same immutable policy survives owner and consumer publications,
  including changes before first use. Policy-like values in either executor
  map or skill settings cannot alter it. A fresh engine picks up changed
  startup settings. Successful connection, password or CA rotation reaches
  fresh work while retained work keeps its captured settings. Cover a shared
  owner/consumer namespace and failed publication.
- [ ] Inspect effective driver settings. Omitted SSL mode selects `verify-full`
  with certificate-chain and hostname checks. Plaintext requires both operator
  permission and explicit `disable` on the connection. Unsupported or prohibited
  modes fail before connection. Verify that only `verify-full` and `disable`
  are supported and only `verify-full` is permitted by default. Allowing
  plaintext never changes the default connection mode. Exercise each missing
  permission separately. A simulated certificate failure never triggers
  a weaker attempt.
- [ ] A valid multiline PEM adds trust only for its named connection. Other
  connections and global trust remain unchanged. Reject invalid certificates,
  filesystem paths, connection strings and arbitrary driver options. Field
  contents cannot inject a different destination or override driver policy.
- [ ] Pack guidance shows the supported configuration for standalone and
  shared deployments without placeholders, defaults, restart behavior and
  certificate handling. The engineering handoff identifies the injected
  policy bean for PG4 and driver buffering assumptions for PG5 and PG7,
  with outstanding live checks named.

## Context

This is the first of five local tickets under GitHub PR 2. It combines
[PG1](../phases/postgresql-implementation-roadmap.md#pg1--independent-pack-and-verification-environment)
and [PG2](../phases/postgresql-implementation-roadmap.md#pg2--configuration-and-transport-security).
The Decisions migration landed in `5da1de7`. Use its packaging as a reference.
Require a Framework build containing
[PR 41](https://github.com/loomspan/loomspan-framework/blob/f15e112010e3bd432df627f01e93a95d28e449cb/ai/thoughts/tickets/loomspan-pr-41-executor-configuration-by-name.md)
and a matching Decisions build and consumer as described in the
[roadmap prerequisites](../phases/postgresql-implementation-roadmap.md#scope-and-starting-point).
Verify the resolved artifacts. Do not emulate missing-map behavior in the pack.
Spring Boot owns the startup policy lifecycle. Keep Framework's public API
unchanged. Do not add initialization callbacks, first-invocation selection,
policy comparisons, refresh listeners or per-generation policy caches.
Only database resources need lazy creation. If required Framework application
contracts are unavailable, record the gap and pause only dependent work.

SQL parsing and binding, pool management, enforcement during execution,
result conversion, binary streaming and production executor registration
belong to later tickets. PG6 proves the installed consumer with declared YAML
skills. Keep deployment-specific network controls and other repositories
outside this PR.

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
