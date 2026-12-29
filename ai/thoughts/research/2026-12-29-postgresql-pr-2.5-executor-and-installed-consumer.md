---
date: 2026-12-29T00:40:17-08:00
researcher: Codex (GPT-6)
git_commit: 1965d9724dd5f48523768234b8f8259198aeebe5
branch: codex/scaffold-extensions
repository: loomspan-extensions
topic: PostgreSQL executor and installed customer application
tags: [research, codebase, postgresql, executor, installed-consumer]
status: complete
last_updated: 2026-12-29
last_updated_by: Codex (GPT-6)
---

# PostgreSQL executor and installed customer application

## Research question and summary

Where do the [executor and installed consumer requirements](../tickets/postgresql-pr-2.5-executor-and-installed-consumer.md)
meet the current pack, Framework and local qualification infrastructure?
The pack has startup wiring, connection management and prepared binding.
The working tree also contains in-progress result and binary code beyond
the commit above. No PostgreSQL executor bean or customers application
exists at this checkpoint. Decisions has an independent consumer.

## Detailed findings and code references

Pack paths below use `extensions/postgresql/src/{main,test}/java/ai/loomspan/extensions/postgresql`.
Framework paths use `../loomspan-framework/src/{main,test}/java/ai/loomspan`
at `36caa7bce9bf55c000c1e43e95a52afb496949f5`. The sibling target starter
and Windows Maven installation of beta.11-SNAPSHOT both have SHA-256
`E3567F17DAE9C02DF70F263526CAD8E29FD0B90D212D265430D9F1DC338D6439`.
This identifies the starter examined here. The final pack candidate is separate.

### Installation, public declarations and configuration

- `extensions/postgresql/pom.xml:5–56,75–101` declares
  `ai.loomspan.extensions:loomspan-postgresql:0.1.0-SNAPSHOT`, Java 21,
  Boot 4.2.0-RC2 dependency management, Framework, Jackson 3 and pgJDBC.
  Decisions appears only through a test profile. The pack README lines
  11–30 record local prerequisites including pinned JSLT and pgJDBC 42.7.14.
- The Boot AutoConfiguration.imports resource names
  `PostgresqlAutoConfiguration.java:7–14`. It enables immutable policy
  under `loomspan-extensions.postgresql` and registers a manager with close
  destruction. There is no conditional replacement hook. The manager,
  policy, opener, callback interfaces and constructors are package-local.
  `ConnectionSslFactory.java:22–33` is visible for driver construction.
  The README lines 3–9 classifies Java types and beans as internal.
  `PostgresqlStartupTest.java:30–90` covers strict settings, JFR startup
  observations, DataSource absence, optional Decisions and shutdown.
- Framework `api/SkillExecutor.java:9–23` and
  `internal/core/SkillMethodBeanPostProcessor.java:153–205` distinguish
  callable and reference-only registrations. Exactly one v1 invocation
  parameter is required. Duplicate executor identities fail registration.
  `internal/security/SkillRoleEvaluator.java:42` evaluates the captured
  executor policy with the leaf. Framework AGENTS.md limits supported Java
  dependencies to the allowlisted API, including the v1 invocation and
  diagnostics. Internal code here is evidence only.

### Application declarations and retained execution

- The [customer sketches](../future/data-extension.md#example-postgresql-skills)
  project nested input to name, state and attributes, insert with RETURNING
  and expose customerId through an object schema. Find binds state and
  minimumRevenue directly, filters active customers and publishes .rows,
  including an empty array. The insert omits annual_revenue and active.
  No runnable table DDL accompanies the sketches. **Documentation drift**
  in the design examples at lines 498 and 546 concerns the local names
  createCustomer and findCustomers. Framework `internal/core/SkillIdentity.java:26–44`
  requires lowercase components with optional hyphenated segments. The
  identity restriction applies to skill names, independently of JSON keys.
- `internal/skill/SkillDependencyValidator.java:153–185` resolves local
  references within the declaring namespace. Foreign targets require
  public visibility. Registration lookup precedes independent owner and
  leaf map selection by exact local executor name. Absence yields an
  empty map and a selected non-map fails binding. A foreign leaf can
  therefore reference default:postgresql with no owner settings.
  `api/SkillReloader.java:15–60` supports complete replacement, detached
  preparation with exact variable values, publication and snapshots.
  `api/SkillInvocationHandoff.java:9–36` captures pending work.
  `integration/PublicSkillReloadIntegrationTest.java:714–742` restores
  saved documents in fresh contexts.
- `internal/core/ExecutionCoordinator.java:146–200,355–391` records the
  executor identity and generation, prepares inputs, applies input JSLT,
  passes both maps, qualified leaf name, generation IDs, live cutoff
  observations and session resources. The recorder closes on invoker
  exit. Raw executorOutput precedes output JSLT and then schema validation.
  `internal/core/JavaSkillInvoker.java:21–39` passes String through verbatim
  and serializes other ordinary objects via the application mapper.
  `internal/core/DefaultExecutorDiagnostics.java:43–90` records ERROR
  independently of failure propagation and contains recording exceptions.
  The ticket consumes existing diagnostic evidence without changing
  Console REST, SSE or NDJSON contracts.

### Architecture and physical work

- `PostgresqlConnections.java:58–119,134–181` resolves settings before
  admission. It counts the namespace prefix of the qualified leaf against
  the same manager across publications. A virtual worker directly constructs
  the driver via the auto-configuration lambda. DriverManager registration
  does not intercept that call. The acquisition budget includes waiting
  and connecting. The query clock starts at connection acceptance.
  `ConnectionSettings.java:34–77` selects only the consumer's named entry,
  validates credentials, host and TLS, and derives maxResultBuffer as
  twice the output limit saturated at Long.MAX_VALUE.
- `PostgresqlStatement.java:31–132` reads standard_conforming_strings
  before compiling SQL, checks required names before preparation and
  binds in occurrence order. It resolves listed non-null binary arguments,
  binds direct handles through fresh streams and closes readers after
  use. Thus invalid connection settings fail before opening, while SQL
  and some binding errors require a connection but precede execution.
  The manager caps rows at the first excess up to Integer.MAX_VALUE,
  binds, then supplies the connection, bound statement and checkpoint to
  Work.run. Cutoff and worker completion are separate. Lines 184–276
  arbitrate caller outcome, interrupt, cancel and abort, retaining slots
  through worker and physical stop task completion.
- In-progress `PostgresqlResults.java:27–98,153–178,227–251` accepts
  policy, session resources and that checkpoint. It executes once, writes
  rows or affectedRows, rejects duplicate labels and excess rows, charges
  both BYTEA content and UTF-8 envelope bytes including references, and
  returns completed JSON text. `PostgresqlResultsTest.java:58–321` covers
  envelopes, exact limits, types and shared binary budgets. The driver
  payload bound is independent. The [driver research](2026-12-29-postgresql-pr-2.4-results-and-binary-resources.md)
  identifies PGStream.increaseByteCounter's maxResultBuffer message.
  Communication SQLSTATE alone does not distinguish this case.
- `ControlledJdbcTest.java:36–80` supplies pack-local mocked JDBC objects,
  ordered hooks and counts. It relies on explicit fixture wiring.
  Registration, physical events under Framework control, SQLSTATE
  diagnostics, ambiguous writes and no replay remain installed-consumer
  evidence under the [failure contract](../future/data-extension.md#error-handling-and-retries).

### Consumer fixtures and authoring impact

The independent `extensions/decisions/examples/support-triage/pom.xml:4–16`
uses artifact coordinates and test-only loopback fixtures. Under its
`src/test/java/ai/loomspan/examples/triage`, `ConsumerHarness.java:24–83,101–118`
boots the application, publishes through the facade and reads per-session
trace files. `PublicationConsumerTest.java:16–89` exercises foreign leaves,
a planned parent and delayed handoff. `LifecycleConsumerTest.java:34–136`
separates caller interruption, mission budgets and shutdown. These are
Decisions tests. Framework `integration/ExecutorResourceIntegrationTest.java:17–116`
uses a loopback parent to pass produced references to a second leaf within
one session, including selected handles, duplicated transformed descriptors
and expiry after return. Two independent root calls have separate sessions.

**Aligned** for the sibling beta.11 loomspan-docs topics
`references/skill-authoring/executor-skills.md` and
`references/java-api/java-skills.md` against the paths above. Transform-only
output can be an array. A declared output schema requires an object root.
Input JSLT receives prepared reference text, while direct selected resources
reach Java as handles. The added author-facing contract concerns PostgreSQL
configuration, SQL, binary parameters, envelopes, limits, errors and the
application example. Generic Framework syntax and coverage remain unchanged.

## Historical context and related research

The [configuration](2026-12-28-postgresql-pr-2.1-pack-configuration-and-tls.md),
[binding](2026-12-28-postgresql-pr-2.2-sql-and-parameter-binding.md) and
[lifecycle](2026-12-28-postgresql-pr-2.3-connection-lifecycle.md) checkpoints
have no local deferrals according to their testing plans at lines 135, 102
and 110 respectively. The [result testing plan](../plans/2026-12-29-postgresql-pr-2.4-results-and-binary-resources-testing.md)
lines 99–109 assign installed transforms and real session behavior to PG6.
Its final checkpoint was still underway during this inventory.

The [roadmap](../phases/postgresql-implementation-roadmap.md#level-1--extensions)
lines 261–318 separate root validation, clean installation, independent
verification and Decisions coexistence from live qualification. Level 1
records versions, commands, counts, skips, limitations, matching POM and
installed JAR digest. Level 2 compares WSL artifact identity and dependencies
and verifies PG2–PG7, including near-limit and oversized retrieval, driver
rejection despite fitting JSON, concurrent reads, RETURNING effects, cleanup
and recovery. Successful setup, all scenarios and teardown gate V1.
This inventory ran no builds and establishes no qualification outcome.

## Open questions

Planning owns the test-only interception of direct pgJDBC calls on the
worker thread, executable lowercase customer identities and the table
defaults for fields omitted on insert. The final result checkpoint and
installed candidate measurements remain execution evidence.
