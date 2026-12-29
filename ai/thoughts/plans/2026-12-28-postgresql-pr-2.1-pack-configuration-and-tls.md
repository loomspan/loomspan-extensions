# PostgreSQL pack, configuration and TLS implementation plan

[Ticket](../tickets/postgresql-pr-2.1-pack-configuration-and-tls.md) ·
[Research and dependency evidence](../research/2026-12-28-postgresql-pr-2.1-pack-configuration-and-tls.md) ·
[Design](../future/data-extension.md#named-connections) ·
[PG1 and PG2](../phases/postgresql-implementation-roadmap.md#phase-1--establish-the-integration-baseline)

Root `pom.xml:13–16` aggregates only Decisions. Its POM lines 15–39 and
`DecisionsAutoConfiguration.java:9–16` demonstrate standalone packaging and
Boot imports. Framework supplies immutable views (`SkillExecutorInvocation.java:42–94`),
but neither existing artifact owns PostgreSQL validation or trust. Add a separate
pack with a single startup policy and a stateless conversion from a captured
invocation to validated driver settings. There is no execution path in this slice.

## Contract and Compatibility Impact

| Surface | Owner, consumer and treatment |
| --- | --- |
| Framework dependency | Preserve the researched starter and exact v1 accessors. Framework selects the executing leaf, resolves variables and owns publication. No internal imports, substitute executor or contract probe. |
| Extension consumer | Add the design coordinates and Boot discovery. No callable skill, supported Java API, override hook or Decisions dependency. |
| Configuration and skill author | Operators own startup settings. Applications own named credentials and destinations. Authors select by exact name. New contracts below. |
| Result and failure | Terminal field-specific configuration errors before I/O, preserving causes. Never dump whole settings or credentials into messages. No result or diagnostic changes. |
| External integration | pgJDBC owns parsing, transport and hostname checks. The pack controls the single destination, trust additions and effective mode. |
| Internal | Boot wiring and driver-reflected factory are construction details even where public. Keep remaining helpers package-local where possible. |

Pipeline notes aligned. First implementation, no existing PostgreSQL callers,
compatibility layer or Java-to-Go coordination. Update pack tests and docs together.

## Phase 1 — Independent module and startup

Add only a module entry at root. Create `extensions/postgresql/pom.xml` for
`ai.loomspan.extensions:loomspan-postgresql:0.1.0-SNAPSHOT`. Match Decisions'
Java 21, compiler/Surefire, Boot 4.2.0-RC2 BOM and Framework
1.0.0-beta.11-SNAPSHOT. Add Boot autoconfigure and BOM-managed
`org.postgresql:postgresql` (42.7.14), Boot test starter test-only. Avoid
JDBC starter and pooling. Keep both-pack checks in a test-only Maven profile
with installed Decisions on the test classpath so a standalone build needs
no sibling artifact. Use standard JDBC doubles in test sources only.

Under `src/main/java/ai/loomspan/extensions/postgresql`, register
`PostgresqlAutoConfiguration` through the Boot `AutoConfiguration.imports`
resource. Enable one immutable constructor-bound `PostgresqlPolicy` via
`@EnableConfigurationProperties`. Use strict `@ConfigurationProperties`
(`ignoreUnknownFields=false`) under `loomspan-extensions.postgresql`.
Validate during binding, default omitted fields only, defensively copy modes.
No client, pool, executor, trust setup, scheduler, refresh or generation state.

| Key | Default | Validation |
| --- | --- | --- |
| `max-concurrent-operations`, `max-concurrent-operations-per-application` | 20, 5 | Independent positive integers |
| `acquisition-timeout`, `query-timeout` | 5s, 30s | Positive Boot durations, reject conversion overflow |
| `max-rows`, `max-result-bytes` | 10000, 10485760 | Positive integral counts, use long for bytes |
| `permitted-ssl-modes` | [verify-full] | Nonempty immutable set drawn from verify-full and disable |

A restrictive allowlist never changes the default mode. If it excludes
verify-full, omitted mode fails. Reject blank, malformed and nonpositive
limits. No ordering constraint between concurrency limits.

- [x] Root and module validate, standalone install and strict context tests pass.
- [x] Both-pack startup and unused shutdown pass with no database activity.

## Phase 2 — Selection and driver settings

Implement an internal resolver taking the public invocation and policy.
Read only `skillConfig().connection` and `consumerExecutorConfig().connections`.
Require a nonblank string key and exact map lookup. Validate the selected
entry alone. Allow exactly the seven [named fields](../future/data-extension.md#named-connections).
Reject unknown driver options, malformed shapes, explicit nulls, missing or
blank required strings and NULs. Preserve credential and database text.
Accept an integral port or decimal digit string in 1–65535 (omission 5432).
Keep SQL and other skill fields outside selection. Never bind policy from
either view. No access to owner, input, environment or variable services.

Build a single-host pgJDBC URL with validated DNS/IPv4 or bracketed IPv6
authority, explicit port and one UTF-8 percent-encoded database segment.
Validate literal syntax without name resolution. Reject URL syntax, lists,
userinfo, port suffixes, escapes and paths in host. Reject connection
strings in place of individual settings. Keep credentials solely in fresh
Properties. Pin `sslmode` to the exact allowed mode (default verify-full),
`gssEncMode=disable` to avoid alternative negotiation and
`stringtype=unspecified` for PG3. No user-supplied query or property merge.
Return immutable settings producing fresh properties for each use.

For verified TLS set a pack-controlled `sslfactory`. pgJDBC 42.7.14
`SocketFactoryFactory.getSslSocketFactory` supports a public Properties
constructor via `ObjectFactory`. Its default LibPQFactory uses file-based
trust. Use a `WrappedFactory` delegate backed by a local JSSE context and
the configured Java default trust manager. For an optional CA accept one
complete multiline X.509 PEM only, validate base64, complete DER, CA
constraints and validity before returning settings, even if plaintext was
requested. Pass verified CA material through a pack-owned connection property
only for TLS. Combine default and isolated in-memory CA trust managers for
server chain checks, accepting either valid chain, preserving algorithm
checks and leaving hostname verification to verify-full. Never mutate JVM
defaults, load application paths, use static registries or cache factories.

- [x] Selection, driver parsing, trust and isolation suites in the testing plan pass.
- [x] All invalid cases fail before connecting. No ambient or cross-consumer fallback.

## Phase 3 — Documentation and evidence

Write `extensions/postgresql/README.md` with unpublished installation,
verified versions, local and shared namespace YAML fragments (including
foreign visibility, no dummy entry), variable references, defaults, field
constraints, restart versus publication, TLS and PEM handling. State the
current configuration-only scope. Link from root README. Keep history and
ticket sequencing out of consumer guidance.

## Skill-Authoring Documentation Impact

Affected within the pack. Route operator and author examples separately to
the policy and selection rules above, backed by focused context, settings
and trust tests. Framework beta.11's `skill-authoring/executor-skills.md`
is **aligned** with the researched exact selection and retained views.
No generic syntax or behavior changes, sibling topic and coverage table unchanged.

- [x] Verify packaged contents, dependency tree, independent Decisions and
  both-pack checks per the [testing plan](2026-12-28-postgresql-pr-2.1-pack-configuration-and-tls-testing.md).
- [x] Record actual versions, outcomes and any checkpoint deferrals in the handoff.
  PG4 consumes policy and settings for opening, timing and cleanup. PG5 owns
  row overflow and `PGProperty.MAX_RESULT_BUFFER` sizing (`PGStream.setMaxResultBuffer`,
  separate from socket buffers). PG6 verifies discovery, actual invocation,
  publication, transforms and resources. PG8 verifies live trust, rotation,
  no downgrade and buffer behavior against the same candidate. No live run here.

## Implementation handoff

PG4 can inject the package-local `PostgresqlPolicy` record, call
`ConnectionSettings.resolve(invocation, policy)` before opening and use
`url()` and a fresh `properties()` for each attempt. Timeouts fit nanoseconds.
PG4 owns deadlines, opening, cleanup and failed-attempt checks. Keep the
pgJDBC-reflected `ConnectionSslFactory(Properties)` internal. PG5 sets
`PGProperty.MAX_RESULT_BUFFER` on those fresh properties and owns sizing
and overflow checks. PG6 and PG8 retain the integration and live checks above.
There are no local checkpoint deferrals. See the linked testing plan for
versions, test evidence and packaging inspection.
