---
date: 2026-12-28T23:46:52-08:00
researcher: Codex (GPT-6)
git_commit: ae7018557930e2842b8961826a871272c709433e
branch: codex/scaffold-extensions
repository: loomspan-extensions
topic: PostgreSQL admission, physical cancellation and connection ownership
tags: [research, codebase, postgresql, lifecycle, pgjdbc]
status: complete
last_updated: 2026-12-28
last_updated_by: Codex (GPT-6)
---

# PostgreSQL connection lifecycle

## Research question and summary

What currently supplies the [operation lifecycle](../tickets/postgresql-pr-2.3-connection-lifecycle.md)
with connection settings, limits, application identity and live cancellation?
The working tree contains the configuration handoff under development. The
recorded commit alone excludes those changes. The pack resolves settings
and binds policy. Only test code opens connections. No production admission,
query, cancellation or shutdown coordinator exists in this snapshot.

## Detailed findings and code references

Pack anchors are under `extensions/postgresql/src/{main,test}/java/ai/loomspan/extensions/postgresql`.

| Surface | Evidence and current consumers |
| --- | --- |
| Installation | `extensions/postgresql/pom.xml:5–50,63–84` declares the unpublished Java 21 pack, Boot 4.2.0-RC2, Framework beta.11 snapshot, pgJDBC and isolated test forks. Decisions is test-only in the optional profile. |
| Spring | The Boot imports resource points to `PostgresqlAutoConfiguration.java:6–8`, which enables the policy. No replacement condition, supported manager SPI or executor bean exists. |
| Settings | `PostgresqlPolicy.java:8–41` binds strict operator keys. Engine and per-application defaults are 20 and 5. Acquisition and query defaults are 5s and 30s. Both durations must be positive and convertible to nanoseconds. The two counts are independently positive. |
| Invocation | Package-private `ConnectionSettings.java:21–74` selects the exact skill connection in the consumer map and returns one URL plus cloned properties. It sets credentials, unspecified string typing, disabled GSS encryption and one SSL mode. Allowing disable does not select it by default. |
| TLS | The public class and Properties constructor in `ConnectionSslFactory.java:21–30,57–67` serve driver reflection. Additional trust comes from this connection's PEM alongside configured trust. No application customization contract is declared. |
| Tests | `Fixtures.java:13–50` mocks invocation maps. `ConnectionSettingsTest.java:19–54` compares selected credentials and CA snapshots. `ControlledJdbcTest.java:16–78` uses a private mock Driver, last URL and settings, plain integer counters and idempotent mock closes. It exercises nested calls, with no competing threads or statement execution. |
| Startup | `PostgresqlStartupTest.java:40–91` records class loading and thread starts around an unused context, and exercises policy overrides including an application limit larger than the engine limit. |

### Framework handoff

Sibling Framework revision `36caa7b` and the installed starter have matching
target and local repository JAR SHA-256
`E3567F17DAE9C02DF70F263526CAD8E29FD0B90D212D265430D9F1DC338D6439`.
Paths below are relative to its `src/{main,test}/java/ai/loomspan`.

- `internal/core/ExecutionCoordinator.java:182–200` passes the captured
  owner and consumer maps, qualified YAML name, IDs, live lifecycle suppliers
  and resources. Diagnostics close on executor exit before result publication.
- `api/extensions/v1/SkillExecutorInvocation.java:30–94` has a private
  constructor and immutable map/list containers. The supported v1 observations
  are `isCancelled()` and `remainingTime()`. Neither initiates JDBC cancellation.
  `internal/core/MissionLifecycle.java:115–154` reads the minimum remaining
  ancestor and shutdown budgets. Empty means no deadline and zero means expiry.
  It reads cancellation independently of the accessing thread's interrupt flag.
- `api/SkillDescriptor.java:22` renders namespace and local name separated by
  a colon. `internal/core/SkillIdentity.java:15–22,39–47` enforces a single
  separator, allowing hyphens within the namespace.
  `integration/ExecutorGenerationExecutionIntegrationTest.java:224` observes
  `caller:leaf` via `skillName()`. Internal classes provide evidence only.
- `integration/ExecutorInvocationLifecycleIntegrationTest.java:115–148,222–256`
  observes caller interruption across threads, timeout and shutdown with
  late physical work still blocked and late diagnostics ignored.

**Aligned** with Framework's bundled `agent-skills/loomspan-docs/references/java-api/java-skills.md`
on captured names, independent configuration and cooperative lifecycle.
The operation limits affect pack users. This internal stage introduces no
Framework syntax, manifest, serialization, trace or Console protocol surface.
No installed PostgreSQL consumer exercises these semantics yet.

### Driver behavior

Local `javap -p -c` inspection of `org.postgresql:postgresql:42.7.14` showed
the following behavior without connecting to a server.

- `Driver.timeout` reads loginTimeout and falls back to DriverManager's global
  login timeout when absent. `Driver.connect` bytecode offsets 217–266 call
  makeConnection synchronously at zero or submit ConnectTask at a positive
  timeout. ConnectTask has an abandonment path that closes a late connection.
  In the latter case a thrown caller timeout does not establish physical
  completion. The current settings leave loginTimeout unspecified.
- `PgStatement.cancel` offsets 0–43 return when idle and send cancellation
  only after transitioning from IN_QUERY to CANCELING. Retrieval of buffered
  data does not itself establish an active server query. QueryExecutorBase's
  sendQueryCancel uses separate cancellation traffic when a key is available.
  `PgConnection.abort(Executor)` offsets 15–45 dispatch an AbortCommand via
  the supplied executor. Dispatch alone need not mean completion.

## Architecture and historical context

The [design](../future/data-extension.md#database-operation-lifecycle) assigns
one operation both slots through physical cleanup, including late arrivals.
Waiting and connecting consume one acquisition budget. Execution, retrieval
and processing share a separate query budget. Live Framework limits apply
throughout, including binding and streaming. Autocommit and possible committed
writes on failure preclude replay. Application accounting uses the full YAML
namespace across settings and publications. Neither a pool nor generation
retirement participates.

The [roadmap](../phases/postgresql-implementation-roadmap.md#pg4--per-invocation-connections-and-contention)
assigns deterministic contention, cancellation and delayed cleanup evidence
to controlled JDBC tests. Result and stream closure belongs to PR 2.4.
PR 2.5 covers installed execution, statement cleanup, diagnostics and actual
publication. Server counts, cancellation traffic, live TLS, contention,
rotation and shutdown remain separate Cloud Test Suite evidence.

## Related research

[Configuration and TLS](2026-12-28-postgresql-pr-2.1-pack-configuration-and-tls.md)
records the dependency baseline before the current working-tree additions.
This investigation inspected sources, tests and bytecode only.

## Open questions

Planning owns how to track physical connection completion under ambient
login timeout settings, coordinate cancellation with blocked work and
cleanup, place the budget transition around preparation and binding, and
reclaim namespace accounting as waiters and owners depart. No additional
product decision surfaced.
