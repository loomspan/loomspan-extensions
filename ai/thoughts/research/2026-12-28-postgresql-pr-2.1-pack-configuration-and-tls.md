---
date: 2026-12-28T23:34:06-08:00
researcher: Codex (GPT-6)
git_commit: ae7018557930e2842b8961826a871272c709433e
branch: codex/scaffold-extensions
repository: loomspan-extensions
topic: PostgreSQL pack, named connections and TLS prerequisites
tags: [research, codebase, postgresql, framework, pgjdbc]
status: complete
last_updated: 2026-12-28
last_updated_by: Codex (GPT-6)
---

# PostgreSQL configuration and TLS research

## Research question and summary

Which [ticket prerequisites](../tickets/postgresql-pr-2.1-pack-configuration-and-tls.md)
exist locally? The installed starter contains the name-based configuration path
and the required public types. Decisions passes its independent rebuild and
consumer checks. The root currently aggregates only Decisions (`pom.xml:13–16`).
There is no PostgreSQL Java surface, bean, configuration binder, JDBC fixture,
manifest, result format, trace event or consuming application here yet.

## Detailed findings and code references

Maven 3.9.6 ran on JetBrains Java 21.0.2. Decisions imports Boot 4.2.0-RC2
and declares `ai.loomspan:loomspan-spring-boot-starter:1.0.0-beta.11-SNAPSHOT`
(`extensions/decisions/pom.xml:15–39`). The local Maven starter JAR and sibling
Framework target JAR share SHA-256
`E3567F17DAE9C02DF70F263526CAD8E29FD0B90D212D265430D9F1DC338D6439`.
The sibling checkout is at `36caa7b` after PR 41 (`f15e112`). Inspection with
`javap` confirmed the public signatures and local-name/absent-map bytecode.
The source and test anchors below are in that checkout under
`src/{main,test}/java/ai/loomspan`. Framework tests were inspected only.

| Contract | Executable evidence |
| --- | --- |
| Registration and startup | `architecture/LoomspanPublicSurfaceArchitectureTest.java:42–43` admits only the two v1 extensions alongside the top-level API. `SkillExecutor` exposes name and namespace. The invocation constructor is private. `autoconfigure/LoomspanProperties.java:27` binds strict `loomspan`. |
| Selection | `internal/skill/SkillDependencyValidator.java:165–185` resolves visibility and selects the same exact executor local name independently in owner and leaf namespaces. Absence returns an empty map. Present entries must be maps. `integration/ExecutorGenerationExecutionIntegrationTest.java:25–157,224,362` covers omitted settings, shapes, variables, retained foreign settings and qualified leaf identity (`caller:leaf`). |
| Invocation | `internal/core/ExecutionCoordinator.java:194` passes input and skill, owner and consumer settings separately. `api/extensions/v1/SkillExecutorInvocation.java:42–94` copies containers, exposes both generation IDs and observes cancellation and remaining time. `integration/ExecutorInvocationLifecycleIntegrationTest.java:49,115,222` exercises budgets, interruption and shutdown. |
| Diagnostics and resources | `ExecutorDiagnostics` supplies info/warn/error with optional data. `SkillResources` creates from streams or writers and resolves handles. Under `integration/`, `ExecutorDiagnosticsIntegrationTest.java:34–133` covers bounded recording and late writes. `ExecutorResourceIntegrationTest.java:17,79` covers descriptors and session lifetime. |
| Transforms | `integration/ExecutorInputTransformIntegrationTest.java:75,158` covers managed handles and native inputs. `integration/ExecutorOutputTransformIntegrationTest.java:86,167,222` covers published results, terminal transform failure after one execution and skipped transforms on executor failure. |

## Architecture and existing consumer evidence

Decisions owns its Boot beans (`DecisionsAutoConfiguration.java:9–16`) with
no conditional replacement contract. Its reference-only `TypeSafeExecutor.java:14`
uses a transport that captures both maps (`TypeSafeTransport.java:73`).
`TypeSafeSettingsTest.java:38` checks the default endpoint with an empty owner.
The installed example's `PublicationConsumerTest.java:76–94` checks unchanged
request counts for omitted and invalid consumer credentials, then local success.

- `mvn -B -o -f extensions/decisions/pom.xml clean install` passed 89 tests.
- `mvn -B -o -f extensions/decisions/examples/support-triage/pom.xml clean verify`
  passed 20 tests. The optional Console test was skipped.

Boot's BOM selects pgJDBC 42.7.14. In that cached JAR, `Driver.connect`
loads defaults and parses the URL. `ConnectionFactoryImpl.tryConnect` checks
GSS encryption before SSL. Its fallback branches reference ALLOW and PREFER.
`SocketFactoryFactory.getSslSocketFactory` defaults to LibPQFactory and can
instantiate a specified factory with Properties. `MakeSSL.convert` checks
peer names according to SslMode. `PGProperty.MAX_RESULT_BUFFER` feeds
`PGStream.setMaxResultBuffer`. Socket receive/send buffer settings are distinct.
This inspection establishes neither trust isolation nor a memory ceiling.

## Historical context and related research

The [roadmap](../phases/postgresql-implementation-roadmap.md#scope-and-starting-point)
records Decisions adoption in `826348d`. No prior PostgreSQL research was present.
The [design](../future/data-extension.md#named-connections) assigns only
`config.connection` to the skill for selection, with details in consumer
`connections` and engine limits under `loomspan-extensions.postgresql`.
Authoring impact is pack-specific configuration. Framework syntax, protocol,
diagnostics and transforms stay unchanged. Drift classification **aligned**
for the sibling beta.11 snapshot's `agent-skills/loomspan-docs/references/`
`java-api/java-skills.md` and `skill-authoring/executor-skills.md` on exact
selection and execution. PostgreSQL semantics remain design requirements.

## Open questions

Planning owns concrete policy property names, field validation and the local
trust implementation. Actual PostgreSQL discovery, variable resolution,
publication, invocation and resource/transform behavior remain for PR 2.5.
Driver limit behavior, live TLS and rotation require the separate suite.
No missing Framework prerequisite surfaced.
