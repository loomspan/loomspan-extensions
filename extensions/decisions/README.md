# Loomspan Decisions

Use Decisions to evaluate TypeSafe Choice, Noul and Score questions from YAML
skills. Spring Boot registers the reference-only `default:typesafe` executor.
Your application defines the questions, criteria and policy. The executor
returns the complete native JSON response.

Start with the [support-triage example](examples/support-triage/README.md)
to run a skill locally without a provider account or Console.

The unpublished Maven artifact is `ai.loomspan.extensions:loomspan-decisions:0.1.0-SNAPSHOT`.

## Configure and invoke

Declare `executor: typesafe` in a YAML skill. Supply the native request as
skill input or build it from business inputs with a JSLT input transform.
See the [triage skill](examples/support-triage/src/main/resources/triage.yaml)
for a complete declaration.

For a local skill in the default namespace, configure `api_key` and the
optional `base_url` under `loomspan.executor-config.default.typesafe`.
For a shared executor, the executor owner controls the endpoint and the
namespace of the executing YAML skill supplies the key, even when another
namespace calls that skill. The key is required at invocation.

Set `config.max_attempts` on the skill to allow one to three sends, including
the first request. The default is three. The transport shares HTTP connections
and observes invocation deadlines.

## Reference

- [Native input and executor configuration](docs/executor.md).
- [Transport settings, retries, diagnostics and results](docs/transport.md).
- [Provider contract, sources and test fixtures](docs/provider-contract.md).
- [Build prerequisites, consumer tests and optional Console checks](docs/tested-builds.md).

## Tested local combination

| Component | Version |
| --- | --- |
| Java | 21.0.2, JetBrains runtime |
| Framework | `ai.loomspan:loomspan-spring-boot-starter:1.0.0-beta.11-SNAPSHOT` |
| Extension contract | `ai.loomspan.api.extensions.v1.SkillExecutorInvocation` and `ExecutorDiagnostics` |
| Spring Boot | 4.2.0-RC2 |
| Apache HttpClient | 5.6.5 |
| Jackson databind | 3.1.8 (`tools.jackson`) |
| Tests | JUnit Jupiter 6.1.3, MockWebServer 4.12.0 |
| Maven | 3.9.6; Framework wrapper 3.9.11 |

## Local build

Keep `loomspan-framework` beside this repository. Install the pinned JSLT artifact
as described in the [Framework JSLT build guide](https://github.com/loomspan/loomspan-framework/blob/main/docs/building-jslt.md).
Then test and install Framework from its root.

```powershell
./mvnw.cmd -B install
```

Then from this repository root:

```powershell
mvn -B validate
mvn -B -f extensions/decisions/pom.xml install
mvn -B -f extensions/decisions/examples/support-triage/pom.xml verify
mvn -B -f extensions/decisions/pom.xml dependency:tree
```

Pack `install` runs unit, Spring and real local HTTP tests through Surefire. The
separate example `verify` is also required: it exercises the installed JAR through
normal Boot discovery and supported Framework APIs, including parent composition.
It requires no provider credentials, account access, live inference or Console.
Installing the pack does not expose a callable skill. Applications supply
resolved provider settings; the transport never finds environment credentials or
native model connections.

## Maintenance and support

The Decisions pack maintainers own this artifact, its provider integration,
recipe and documentation. Framework owns generic execution, and
[Loomspan Cloud](https://github.com/loomspan/loomspan-cloud) owns Console.
Report reproducible integration issues with the tested build identities and local
fixture. Fixes arrive through a pack dependency update. These unpublished development
snapshots have no promised release cadence, support SLA or provider service guarantee.
The supported integration is TypeSafe. Local fixtures verify request and response
handling. They cannot establish live provider quality, latency or cost.
