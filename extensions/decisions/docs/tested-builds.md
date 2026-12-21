# Installed build verification

The Decisions pack and Framework use independently built local Maven snapshots.
Use the versions in the [pack version table](../README.md#tested-local-combination)
and keep their matching source checkouts beside each other. The Framework
starter requires pinned `ai.loomspan.thirdparty:jslt:0.1.15-jackson3-cf30e6d`.
Follow the [Framework JSLT build guide](../../../../loomspan-framework/docs/building-jslt.md)
before installing the starter. JSLT runs in Framework when a leaf declares
`input_transform`.

## Deterministic local checks

From Framework root, test the supported Java surface, transform and executor
declarations and configuration while installing the starter.

```powershell
./mvnw.cmd "-Dtest=LoomspanPublicSurfaceArchitectureTest,ExecutorInputTransformTest,ExecutorInputTransformIntegrationTest,ExecutorDeclarationTests,ExecutorConfigurationTests" install
```

From Extensions root, install the tested Decisions JAR before verifying the
independent consumer. Use the same Maven repository for both installs.

```powershell
mvn -B validate
mvn -B -f extensions/decisions/pom.xml install
mvn -B -f extensions/decisions/examples/support-triage/pom.xml verify
mvn -B -f extensions/decisions/examples/support-triage/pom.xml -DskipTests compile exec:java
```

The ordinary consumer suite uses normal Boot discovery, local HTTP stubs and
test credentials. Surefire skips `ConsoleConsumerTest` unless the Console
profile enables it. The demo prints the native request to the stub, the full
provider fixture and `Illustrative policy: route to returns; priority review`.

| Check | Evidence |
| --- | --- |
| Native input validation, numeric and null fidelity, local Resources, request limits and leaf retry settings | `TypeSafeRequestTest` |
| Owner endpoint, consumer-key selection/fallback/rejection, default URL, prefix and exact credentials | `TypeSafeSettingsTest` |
| Real HTTP, retry bytes, redirects, cancellation, timeouts and diagnostics | `TypeSafeTransportTest`, `TypeSafeTransportLifecycleTest` and `TypeSafeTransportDiagnosticsTest` |
| Installed JAR discovery, transformed and direct native request equivalence, role enforcement, local rejection and complete JSON results | `TypeSafeConsumerTest` |
| Parent ticket and selected answer propagation, result forwarding and invalid bound values | `CompositionConsumerTest` on the actual recipe manifests |
| Foreign billing leaves/support parent, consumer-only rotation/omission, retained old owner endpoint/key, independent consumers, owner-only fallback and retry bytes | `PublicationConsumerTest` |
| Live deadlines, interruption, progressing body limits, physical work retention and shutdown | `LifecycleConsumerTest` |
| Native attempt quotas and usage, pack usage evidence, local decode failure and executor-only totals | `AccountingConsumerTest` |
| Diagnostic target and INFO/WARN faults with real pack success and failure | `DiagnosticFaultConsumerTest` |

Consumer probes receive the Framework invocation and delegate to the installed
pack. Lifecycle tests use its real deadline and cancellation observations.
Diagnostic tests inject failures in target acquisition or recording. The late
physical return test holds a completed pack result before releasing the
executor invocation so it can observe generation retention.

## Optional Console checks

Use the [Console profile in the recipe](../examples/support-triage/README.md#repeatable-console-inspection)
with an executable built from Loomspan Cloud. The recipe gives the Framework
source revision for the starter and checks Console's product version and tested
Framework version. The profile starts a local Console process, imports the
canonical pack traces and exercises the browser and MCP record and content
routes. The ordinary Framework and consumer builds do not exercise those routes.

The [provider sources and synthetic fixtures](provider-contract.md) describe
wire shapes and model-route context. Use an authorized provider account to
evaluate actual availability, quality, latency and cost.

## Verified local snapshots — 2026-11-20

The tested working trees use Framework source base
`cd1c15237cb31770853dfb78a7399f1a4594dbd0` and Extensions source base
`a6de3966e771a27683d9f6d8f4f91ba0006c3844`, including the independent owner/consumer
configuration implementation. Artifact versions remain those in the pack version
table. Java was JetBrains 21.0.2 on Windows 11; Maven was Framework wrapper 3.9.11
and sibling Maven 3.9.6. Both projects used the same local Maven repository.

| Installed artifact | SHA-256 (matches its target JAR) |
| --- | --- |
| `loomspan-spring-boot-starter-1.0.0-beta.10-SNAPSHOT.jar` | `5CA1209FF7E7A3582EB1585FFAF13EDEFBC6B381EA5E1B19276756A0AF1DCF1A` |
| `loomspan-decisions-0.1.0-SNAPSHOT.jar` | `655D482A19483860EF1F3FB555DBACFD6D9FFECA196235E093EEC3C5D4245580` |

Framework full test/install command:

```powershell
./mvnw.cmd -B '-DreuseForks=false' '-DforkCount=4' '-Dsurefire.rerunFailingTestsCount=1' install
```

It completed successfully with 2,379 tests, zero final failures/errors, two existing
skips and one reported flake: the unchanged 100 ms parent-timeout fixture in
`ConcurrentGroupedExecutionIntegrationTest` passed its immediate warm retry.
Separate JVMs avoided a reused-JVM startup-test classloader failure. The supported
surface architecture test and focused owner/consumer selection, publication,
authorization, lifecycle and diagnostics checks also passed.

From Extensions root, after that Framework install, these commands passed:

```powershell
mvn -B validate
mvn -B -f extensions/decisions/pom.xml '-Dtest=TypeSafeSettingsTest,TypeSafeRequestTest,TypeSafeTransportTest' test
mvn -B -f extensions/decisions/pom.xml install
mvn -B -f extensions/decisions/examples/support-triage/pom.xml verify
```

The focused pack suite ran 69 tests, pack install ran 86 tests, and the independent
consumer suite ran 21 tests with its one optional Console test skipped. There were
no failures/errors in these runs. `PublicationConsumerTest` used the installed
Framework and actual installed TypeSafe executor/transport, with local planner and
provider servers. It verified direct and parent calls, two billing leaves, another
consumer, two-attempt retry bytes, billing-only rotation, retained old endpoint/key,
complete-publication omission, fallback and rejection before HTTP. No source-tree
substitution, hosted inference or external account access was used. The optional
Console profile and demo `exec:java` were not part of this snapshot verification.
