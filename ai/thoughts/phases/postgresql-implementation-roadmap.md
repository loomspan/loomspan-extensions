# PostgreSQL implementation roadmap

Deliver an independently installable PostgreSQL executor that lets a YAML skill
run one authored statement against an application-owned named connection.
V1 requires both deterministic Extensions checks and a passing standalone
live PostgreSQL run in Loomspan Cloud Test Suite for the same candidate.
Cloud deployment and Supabase verification have separate acceptance criteria.

## Scope and starting point

The [data extension design](../future/data-extension.md#postgresql-extension)
owns product behavior, configuration, defaults and exclusions. This roadmap
owns delivery order and acceptance evidence. Change the design first if a
finding requires a different contract.

The [Decisions migration](../tickets/decisions-namespace-migration.md) landed
in `5da1de7`. Its [review](../reviews/2026-12-27-decisions-namespace-migration-review-1.md)
records standalone installation and consumer verification. Use
[Decisions](../../../extensions/decisions/README.md) as a packaging and discovery
example. PostgreSQL has its own POM, dependencies, tests, fixtures, example,
documentation and version under `extensions/postgresql`. Keep the root POM
aggregation-only. Installing Decisions alone must never require PostgreSQL.

Framework [PR 41](https://github.com/loomspan/loomspan-framework/blob/f15e112010e3bd432df627f01e93a95d28e449cb/ai/thoughts/tickets/loomspan-pr-41-executor-configuration-by-name.md)
selects optional configuration by executor name. Decisions adopted that
contract in `826348d`, including separate settings for its test probe.
During PR 2.1 research, check the resolved Framework build for PR 41. Rebuild
Decisions against it and verify the installed consumer. Check the default
endpoint when the owner entry is absent and zero requests when consumer
credentials are missing. Keep Decisions work separate from PostgreSQL.

Use Framework's supported public API and reference-only `@SkillExecutor`
contract. Framework owns publication, validation of business schemas, transforms,
session resources and invocation lifecycle. The pack owns database settings,
SQL, JDBC, connection lifecycle and enforcement of operator limits. No Framework internals,
new shared extension layer, database provisioning or Cloud changes are in scope.

## Delivery order

PG identifiers track outcomes independently of ticket and PR numbers.
The five local tickets below group work that shares a verification path.

| ID | Outcome | Depends on |
| --- | --- | --- |
| PG1 | Independent pack and dependency evidence | Name-based Framework build and matching Decisions consumer |
| PG2 | Named connections, operator policy and TLS | PG1 |
| PG3 | Single-statement SQL and prepared parameter binding | PG1 |
| PG4 | One database operation lifecycle from admission through cleanup | PG2 |
| PG5 | Typed results and incremental limits | PG3, PG4 |
| PG7 | Binary resource binding, results and combined limits | PG3, PG5 |
| PG6 | Callable YAML example through the installed executor | PG4, PG5, PG7 |
| PG8 | Consumer qualification, documentation and V1 evidence | PG6, PG7 |
| PG9 | Supabase verification and provider guidance | PG8, separate from V1 |

### Extensions tickets

| Ticket | Outcomes | Acceptance focus |
| --- | --- | --- |
| [PR 2.1](../tickets/postgresql-pr-2.1-pack-configuration-and-tls.md) | PG1 + PG2 | Independent build, dependency research, settings and TLS |
| [PR 2.2](../tickets/postgresql-pr-2.2-sql-and-parameter-binding.md) | PG3 | SQL boundaries and prepared binding |
| [PR 2.3](../tickets/postgresql-pr-2.3-connection-lifecycle.md) | PG4 | Admission, both timeout budgets, physical cancellation and cleanup |
| [PR 2.4](../tickets/postgresql-pr-2.4-results-and-binary-resources.md) | PG5 + PG7 | Typed results and byte accounting across JSON and resource streams |
| [PR 2.5](../tickets/postgresql-pr-2.5-executor-and-installed-consumer.md) | PG6 + PG8 local work | Installed executor, customer example, regression checks and live handoff |

PR 2.1–2.4 use component tests with controlled inputs and test doubles at
existing boundaries, including JDBC and public resource interfaces. Avoid
parallel invocation contracts, Framework simulators and production abstractions
introduced solely for tests. PR 2.5 owns real Framework execution through
the installed production executor. Plan a separate ticket in
`loomspan-cloud-test-suite` for the standalone live runner
and scenarios. Its fixture work can start early. Run it against the integrated
candidate before signing off PG8. Level 3 belongs to Cloud deployment work.

### Local checkpoints

Each ticket can end with a local commit. No push or sync is required between
tickets. A checkpoint may leave an intermediate build or test broken when
the next work depends on a coordinated change. Name the affected checks,
reason, owning follow-up and required rerun in the ticket handoff. Run every
meaningful check available and report actual failures or blocked checks.
Do not add temporary compatibility code or disable assertions to get a green
checkpoint. Resolve all deferrals and rerun the integrated checks before V1.

## Phase 1 — Establish the integration baseline

### PG1 — Independent pack and verification environment

Use the [extension identity](../future/data-extension.md#extension-identity)
and [integration dependencies](../future/data-extension.md#integration-dependencies).
Build and install the module independently. Establish deterministic JDBC
fixtures using standard interfaces and test credentials. Record the actual
Java, Maven, Framework, Boot and pgJDBC versions. Keep fixtures out
of runtime dependencies. Level 1 requires no Docker, Testcontainers, database
installation, Cloud guest or external credentials.

- Inspect the resolved artifact, supported APIs and existing Framework and
  Decisions evidence. Record the basis for each prerequisite and compile the
  pack against that build. Neither compilation nor matching coordinates prove
  runtime behavior. Follow the [verification boundary](../future/data-extension.md#integration-dependencies)
  without a test executor or compatibility probe.
- Prove repeatable setup and teardown with controlled connections. Confirm
  the pack can coexist with Decisions without eager database access or an
  unintended application DataSource. Do not ship a placeholder executor.
- Verify pack-owned Spring Boot properties coexist with Framework's strict
  configuration binding. Identify driver buffering assumptions
  for live verification. Carry observations into PG2, PG4 and
  PG5. If a required guarantee is unavailable, document the specific gap and
  pause only dependent work. Do not silently weaken a limit or use internals.

## Phase 2 — Establish database behavior

### PG2 — Configuration and transport security

Implement [named connections](../future/data-extension.md#named-connections),
[transport security](../future/data-extension.md#transport-security) and
[operator policy](../future/data-extension.md#operator-configuration-lifecycle).

- Bind and validate one immutable `loomspan-extensions.postgresql` policy
  with Spring Boot `@ConfigurationProperties` at startup. Test defaults, valid
  overrides, invalid values and unknown keys without invoking an executor.
  Keep Framework publication independent of engine policy. No Framework API
  change, first-use selection or generation-specific policy cache is needed.
- Supply empty and populated consumer settings. Verify connection selection
  and failure before connecting even with matching owner credentials.
  Framework tests entry shapes. PG6 verifies actual namespace selection.
- Compare driver settings for supplied credential and CA snapshots under
  one immutable policy. Verify startup and unused shutdown without database
  attempts, restart behavior and resistance to consumer and skill overrides.
- Verify driver settings for certificate and hostname validation,
  connection-local CA isolation and both permissions required for plaintext.
  Reject unsupported modes, raw URLs and arbitrary driver options. Demonstrate
  that individual fields cannot change the effective destination or TLS policy
  through URL construction. Inspect settings for prohibited fallback modes.
  PG4 verifies connection attempts after failure.

### PG3 — Authored SQL and parameter binding

Follow [parameter binding](../future/data-extension.md#sql-parameter-binding)
and [transaction boundaries](../future/data-extension.md#sql-execution-and-transactions).
Evaluate existing parsing libraries against the required syntax before
introducing a custom scanner. Leave resource-valued parameters to PG7.

- Assert prepared SQL and JDBC calls for repeated parameters, nulls,
  missing and extra inputs, precision, contextual string types and JSONB
  objects and arrays. Runtime values cannot become SQL fragments.
- Observe prepared SQL and bind order for native question-mark operators
  beside named parameters, including adjacent tokens. Preserve casts, quoted
  and dollar-quoted text and comments. Verify `WHERE id = ?` reaches JDBC as
  `WHERE id = ??` with zero binds. PostgreSQL owns expression validation.
- Verify positional `$1` tokens, multiple statements and explicit top-level
  transaction control fail before submission. Valid single statements pass
  through without a general allowlist.

### PG4 — Per-invocation connections and contention

Implement the [database operation lifecycle](../future/data-extension.md#database-operation-lifecycle)
with [fresh connections](../future/data-extension.md#connection-lifecycle)
and [bounded admission](../future/data-extension.md#resource-availability-and-contention).

- With the PG2 policy and controlled JDBC connections, verify distinct
  connections on repeated calls and cleanup on every exit. Supply retained
  and fresh settings and check which credentials and trust reach the driver.
- Count active operations per engine and executing YAML namespace across
  skills, named connections and settings snapshots. Mix short and slow operations.
  Verify settings changes preserve the allowance and that an application's
  waiters leave spare engine capacity available to other applications.
- Simulate connection failures, including certificate rejection. Verify one
  connection attempt, no TLS downgrade and no SQL execution.
- Test one shared acquisition budget across waiting and connecting, including
  earlier Framework deadlines and cancellation. Cover connection failure,
  late completion and shutdown. Verify no SQL starts after cancellation and
  capacity recovers only after physical cleanup, without SQL replay.
- Use controlled JDBC work to exercise the separate query budget across
  execution and retrieval. Test blocked work, earlier Framework deadlines,
  cancellation racing completion and delayed cleanup. Verify both slots
  remain charged through cleanup and are released exactly once.

### PG5 — Result fidelity and retrieval bounds

Implement the [result mappings](../future/data-extension.md#sql-execution-results)
and [row and byte limits](../future/data-extension.md#operator-controlled-resource-limits)
for nonbinary results. PG7 extends the same accounting to binary resources.
Both run under PG4. Check that cancellation and query expiry stop processing
and close locally owned resources without restarting budgets or releasing slots.

- Exercise empty and populated results, writes with and without `RETURNING`,
  zero affected rows, exact aliases and duplicate labels even on empty results.
  Cover every specified type family, nulls, nested arrays, precision, temporal
  normalization, unmapped textual results and conversion failures.
- Verify [single-pass serialization](../future/data-extension.md#result-serialization)
  for both envelopes. Compare the UTF-8 length of the returned text with
  the charged JSON bytes, including buffered output and closing delimiters.
  Verify exact-limit success and one-over failure for rows and serialized
  UTF-8 bytes, including multibyte text, escaping and structural overhead.
  Distinguish SQL `LIMIT` from an exceeded cap and exclude update counts.
- Apply the [JDBC retrieval limits](../future/data-extension.md#jdbc-retrieval-limits)
  using PG2's driver settings. Check finite bounds, overflow detection and
  autocommit with JDBC doubles. Select and document an initial internal
  buffer sizing rule from available driver evidence. Local acceptance can
  precede live verification. PG8 validates the rule and informs adjustments
  before V1 qualification.
- For generated rows and oversized values, observe when the extension stops
  reading JDBC rows and streams. Verify cleanup after both driver rejection
  and extension overflow. Only live checks establish actual driver behavior.

### PG7 — Session binary resources

Complete [binary binding](../future/data-extension.md#binary-input-parameters)
and [binary results](../future/data-extension.md#binary-results) with controlled
public resource interfaces and JDBC streams. PG6 verifies actual transforms,
session isolation, expiry, session limits and the cross-skill round trip
through the installed consumer.

- Supply direct handles and final input shapes for output-only transforms,
  renamed or duplicated references, repeated bindings, unlisted reference-like
  strings, missing values, nulls and empty content. Resolution failures stop SQL.
- Verify byte fidelity, generated references, stream closure and propagation
  of access failures. Use PG5's budget for serialized JSON (including references)
  and actual bytes streamed into each resource once. Test exact and exceeded
  combined limits across rows, independent session limits, cancellation and
  partial failures.

## Phase 3 — Prove the installed execution path

### PG6 — Executor, failures and independent consumer

Register the reference-only `postgresql` executor through normal Boot discovery.
Build a separate example under `extensions/postgresql/examples/customers`
consuming the installed artifact and exercising the
[customer skills](../future/data-extension.md#example-postgresql-skills).
Run binding, execution and result processing under PG4. Verify the same
lifecycle through the installed executor without adding a second coordinator.

- Prove the consumer resolves the packaged JAR without pack source or internal
  imports. Installation creates no callable skill. Declared YAML skills can
  create and find records with direct inputs, JSLT transforms, schemas and
  complete results. Verify local and shared-executor calls. Exercise a
  foreign parent calling a leaf and check which application's allowance
  the installed executor consumes.
- Verify publication, restoration and unused shutdown without database work.
  Observe resolved variables, retained and fresh credentials and CA settings,
  unchanged policy and namespace capacity across actual publications,
  including rotation, removal, failed, identical and separate owner updates.
- Verify the installed executor returns exact JSON text under application
  mapper customization. Check untransformed precision and structured access
  to the same result through JSLT and output schemas.
- Exercise [failures and retries](../future/data-extension.md#error-handling-and-retries).
  Simulate a database syntax error for PG3's `WHERE id = ?` case through the
  installed executor. Preserve the cause and diagnostics including available SQLSTATE.
  Show no automatic SQL replay after a failure or ambiguous write outcome.
  A downstream failure cannot undo an already committed write.
- Test cancellation and earlier deadlines during acquisition, execution and
  retrieval with controlled JDBC waits. Verify cleanup, capacity
  recovery and safe subsequent use. A caller timeout alone is insufficient
  evidence. Confirm output transforms cannot bypass result limits.

## Phase 4 — Qualify V1

### PG8 — Release qualification

#### Level 1 — Extensions

Run the complete pack and independent consumer suites from clean builds.
Use real Framework execution and test-only JDBC doubles for the installed
consumer. Keep its documented application runnable against real PostgreSQL.
Record prerequisites, exact commands, versions, pass/fail counts, skips,
limitations and the installed JAR digest for the live handoff.

Run the following Maven commands from the repository root.

```powershell
mvn -B validate
mvn -B -f extensions/postgresql/pom.xml clean install
mvn -B -f extensions/postgresql/examples/customers/pom.xml clean verify
```

Check the documented skill flow and expected JDBC operations locally.
Recheck Decisions independently and with both packs installed. Include pack
documentation for configuration ownership, TLS, policy restart, publication,
SQL and type contracts, limits, diagnostics, committed writes, connection
and resource lifetimes. Record the tested combination without implying broader
provider support. Release qualification does not publish an artifact.

#### Level 2 — Standalone live PostgreSQL in Loomspan Cloud Test Suite

Add a standalone suite scenario in the WSL checkout. Reuse its Docker
lifecycle and reporting facilities where practical. Provision a dedicated,
disposable server with isolated data, roles and test certificates. Run a Java
consumer against it without a Cloud installation or K3s guest. Use the actual
packaged extension, Framework and pgJDBC. Exclude JDBC doubles.

Transfer the candidate JAR and POM with matching dependencies to the suite.
Check the JAR digest against level 1 before running. Windows and WSL can have
different Maven repositories. Matching snapshot coordinates alone do not
establish identity. Record the resolved dependencies, server image and version,
scenario outcomes, observed database effects and cleanup in the suite report.

| Coverage | Required live evidence |
| --- | --- |
| PG2 | Verified TLS, per-connection CA isolation, hostname and trust failures, explicit plaintext opt-in and no downgrade |
| PG3 | Actual casts, native JSONB operators with adjacent and repeated named binds, PostgreSQL syntax failure for `WHERE id = ?`, and no effects for SQL rejected before submission |
| PG4 | Fresh sessions, peak and final server connection counts, engine and application limits under mixed slow and short queries, credential rotation, cancellation and shutdown |
| PG5 | Real type conversions, duplicate labels, exact and exceeded result limits, and the retrieval checks below |
| PG6 | Documented customer example, committed writes after downstream failure, SQLSTATE, no replay, server-side cancellation and capacity recovery |
| PG7 | Session resource round trips through BYTEA, empty and null content, combined byte limits and stream cleanup |

For PG5, verify the internal buffer sizing rule against the resolved pgJDBC
version before qualification. Record effective limits and observed outcomes
for ordinary near-limit results, a large row set, oversized individual values
(including BYTEA), and a driver rejection where the final JSON would fit.
Exercise concurrent retrieval and writes with `RETURNING`. Check for explicit
failure without partial success, inspect actual write effects independently,
and verify cleanup, capacity recovery and no replay. Adjust sizing against
this evidence without changing the public result accounting rules.

Require successful setup, all mandatory scenarios and teardown. A missing,
failed, skipped or mismatched run leaves V1 unverified. Requalify the final
candidate after corrections. Local ticket completion can precede this evidence.

## First follow-up and separate deployment dependency

### PG9 — Supabase verification

After PG8, use an authorized live test project and isolated test data. Verify
each intended connection mode separately, including TLS, parameter binding,
read/write behavior and connection cleanup. Record versions, outcomes and limitations.
Publish setup guidance only for verified modes. Missing access leaves provider
verification pending without blocking V1. See the
[provider milestone](../future/data-extension.md#release-and-provider-verification).

### Level 3 — Deployed Cloud

Cloud integration work belongs in `loomspan-cloud`. The Java engine starts
through `execution-engine/src/main/docker/guard-launch.sh`, which forwards
arguments to Spring Boot. The installer renders `platform/deploy/k3s/manifests/engine.yaml`.
At Cloud revision `2bd4f89` the manifest has no extension policy input and
the Go backend's strict `cloud.yaml` schema has no extension section.
Its `startup.postgres` configures the backend's own database.

A local startup probe using Boot 4.2.0-RC2, Framework 1.0.0-beta.11-SNAPSHOT
and a test executor loaded the policy prefix through
`spring.config.additional-location`. Two fresh contexts picked up different
limits and retained them through owner publication. Strict binding rejected
an unknown property. Repeat the policy checks with the packaged extension
and verify startup without an owner entry on the target build. The Cloud
engine at the revision above pins Framework 1.0.0-beta.10 and was not exercised
by this probe.

When enabling the pack, verify the installed Framework supports the required
name-based configuration and resource contracts. Make the shared executor
available to application namespaces without dummy configuration. Provide one
trusted deployment path for optional engine startup overrides. A dedicated
read-only Spring Boot configuration file mounted by the installer is one
option. Keep backend secrets and tenant input out of that path. Verify defaults,
override delivery after engine replacement, rejection of invalid settings,
policy stability across publication and zero pre-invocation database attempts.
This work is independent of local pack acceptance and standalone live tests.

Use the suite's authenticated publication and recovery scenarios as a starting
point. Verify the deployed Framework and extension artifacts, publish through
supported interfaces and invoke the actual executor. Check variable resolution,
application and credential isolation, updates and engine replacement. Prove
connectivity to an authorized public PostgreSQL endpoint and denial of private
destinations, including Cloud's backend database. Follow the evidence rules
in `loomspan-cloud/ai/security/network-isolation.md`. Authentication failure
alone cannot establish network denial. Preserve the deployed network policy.

Require this evidence before enabling arbitrary destinations for untrusted
Cloud applications. Neither standalone V1 qualification nor a hosted provider
check proves Cloud isolation.

## Ticket handoff

Carry the [development policy](../future/data-extension.md#guiding-principles)
into every ticket. During pre-release development, prefer a clean breaking
change when it improves the design. Remove superseded code and update affected
callers, examples, fixtures and tests together. Omit compatibility shims,
aliases, parallel legacy paths and migration support.

Write consumer documentation as a description of the current feature from
first principles. Show the supported configuration and behavior directly.
Keep change history, previous designs, migration instructions and ticket
sequencing out of consumer guides. Record implementation decisions and
verification evidence in planning and review artifacts.

Use [write_ticket.md](../../commands/write_ticket.md) for each ticket. Link
its roadmap section and the owning design sections. Carry forward prerequisites,
observable success and failure cases, exclusions and evidence from earlier
tickets. Keep verification local to the affected pack and its consumer.
Do not infer a PR number from a roadmap ID. Record any required external
coordination explicitly. A missing prerequisite blocks only dependent work.

Resolve implementation choices within the agreed boundaries during research
and planning. These include parser selection, threading and cancellation
mechanisms, buffer sizing, serializer implementation and fixture organization.
Revisit a settled decision only when new evidence shows a material conflict
with a required guarantee or architectural boundary.

For scaffold changes validate the root and changed module descriptors.
Implementation tickets require meaningful deterministic checks for their
own behavior. When a change reaches the installed consumer, verify it through
the JAR. Carry any deferred checks forward under the local checkpoint rules.
Review both levels of V1 evidence before declaring the pack ready.
