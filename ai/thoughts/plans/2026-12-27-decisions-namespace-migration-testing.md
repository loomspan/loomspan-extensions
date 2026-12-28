# Decisions namespace migration testing plan

## Change summary and impacted areas

Verify the [implementation plan](2026-12-27-decisions-namespace-migration.md)
against the five [ticket criteria](../tickets/decisions-namespace-migration.md)
in order. Only the pack group, Java package and Boot class identity change.
The pack owns the tests under `extensions/decisions/src/test` and the separate
consumer under `extensions/decisions/examples/support-triage`.

## Risk assessment and existing test coverage

An old cached dependency can hide a failed migration. Both groups can coexist
because Maven treats them as different artifacts. The old check accepts the
first matching metadata URL. The pack context runner supplies configuration
explicitly, so it cannot alone prove Boot discovery. Existing application tests
use normal Boot startup, the real pack and loopback providers. Preserve those
paths. The ticket intentionally removes old class names and coordinates.

## Failing test first

This is an intentional installation change. Before moving sources or changing
POMs, change the expected metadata path in the existing integration test
`TypeSafeConsumerTest.ordinaryDependencyDiscoveryIsReferenceOnlyAndPackaged`
under example `src/test/java/ai/loomspan/examples/triage`. Use the original
installed snapshot (install the unchanged pack first if missing).

```powershell
mvn -B -f extensions/decisions/examples/support-triage/pom.xml "-Dtest=TypeSafeConsumerTest#ordinaryDependencyDiscoveryIsReferenceOnlyAndPackaged" test
```

Expect no resource at `META-INF/maven/ai.loomspan.extensions/loomspan-decisions/pom.properties`.
Confirm the assertion fails there. A dependency or compilation failure is insufficient.

## Tests to add or update

1. **Installed dependency and discovery**. In that example integration test,
   enumerate the new resource with the class loader. Require exactly one URL,
   protocol `jar`, and load its properties with a closed stream. Assert group
   `ai.loomspan.extensions`, artifact `loomspan-decisions`, version
   `0.1.0-SNAPSHOT`. Require zero resources at the former
   `META-INF/maven/ai.loomspan/loomspan-decisions/pom.properties` path.
   That negative assertion is the only expected obsolete metadata reference.
   Keep ConsumerHarness startup, empty callable inventory, rejected direct
   invocation and successful declared native invocation returning JSON null.
   Successful resolution proves presence and Framework rejects duplicate
   executor identities (SkillMethodBeanPostProcessor.java:189-204).
2. **Boundary checks**. Update `TypeSafeConsumerTest.consumerImportsOnlySupportedApplicationApi`
   to reject `ai.loomspan.extensions.decisions.` imports in example main and
   test sources. Update the relocated pack `autoconfigure/DecisionsAutoConfigurationTest.productionUsesOnlySupportedFrameworkContractAndNoBeanReplacementSpi`
   to recognize only its own new prefix and preserve its exact Framework allowlist.
   These source checks use files directly without mocks. Keep
   `registrationCreatesOneTransportAndClosesItWithContext` for wiring and
   closed transport rejection with the existing mock invocation. Verify the
   production diff after normalizing the package prefix has unchanged types,
   visibility, signatures, factory methods and runtime bodies.
3. **Protected behavior**. Run relocated `internal/typesafe` unit and HTTP
   tests unchanged apart from imports and packages. Retain synthetic JSON,
   mock invocation and MockWebServer fixtures. Request and settings tests
   protect input fidelity and credential validation. Transport, lifecycle
   and diagnostics tests protect retries, timeouts, cancellation and evidence.
   Run all ordinary example suites using their existing harnesses and test keys.
   - TypeSafeConsumerTest and CompositionConsumerTest exercise actual triage YAML,
     role checks, transformed and native request equality, full unknown fields,
     scalar results, terminal decode failure, repeated bytes and ordered evidence.
   - PublicationConsumerTest verifies local settings, foreign consumer bearer
     key at the owner endpoint, missing or invalid key with zero HTTP sends,
     rotation and retained retry settings.
   - LifecycleConsumerTest, AccountingConsumerTest and DiagnosticFaultConsumerTest
     verify interruption, shutdown, usage and diagnostic failure isolation.

No production test hooks or new fixtures. The installed metadata and discovery
checks establish the author-facing installation claim. The existing manifest
tests establish the unchanged selector and callable behavior.

## How to run

Use Java 21 and Maven 3.9+ from Extensions root. Share the local repository
with `ai.loomspan:loomspan-spring-boot-starter:1.0.0-beta.11-SNAPSHOT` and
`ai.loomspan.thirdparty:jslt:0.1.15-jackson3-cf30e6d`. See
[tested builds](../../../extensions/decisions/docs/tested-builds.md) for
prerequisite installation. Use only loopback stubs and synthetic credentials.
No live endpoints, Console profile or Sidecar suite required.

```powershell
mvn -B validate
mvn -B -f extensions/decisions/pom.xml clean install
mvn -B -f extensions/decisions/examples/support-triage/pom.xml clean verify
mvn -B -f extensions/decisions/examples/support-triage/pom.xml -DskipTests compile exec:java
rg -n 'ai[./\\]loomspan[./\\]decisions|ai\.loomspan:loomspan-decisions|ai\.loomspan/loomspan-decisions|loomspan-decisions' README.md pom.xml extensions
git diff --check -- extensions/decisions
git status --short --untracked-files=all
```

After install, take the installed JAR path from Maven's install output.
Run `jar tf <installed-jar>` and open the same archive read-only with
`System.IO.Compression.ZipFile.OpenRead` in PowerShell. Check that both
`pom.xml` and `pom.properties` under the new Maven path declare the expected
project coordinates. Require all seven production classes under
`ai/loomspan/extensions/decisions/` including the executor and configuration,
no old class tree or old Maven descriptor, and exactly one Boot imports file
whose only registration is
`ai.loomspan.extensions.decisions.autoconfigure.DecisionsAutoConfiguration`.
Dispose the archive. Review search hits including both POM group elements,
unchanged thread name, negative metadata assertion and three installation
guides. Check for old directory paths and unchanged YAML and fixture contents
using status and the scoped diff. Keep verification local to this checkout.

## Exit criteria

- [x] AC1. Root validation, independent clean install, pack suite and installed archive checks pass.
- [x] AC2. Red assertion confirmed before migration. Consumer verify proves the single new JAR, old metadata absence and import boundaries.
- [x] AC3. Normal Boot discovery and declared triage invocation pass with no callable skill on installation and unchanged request and complete result.
- [x] AC4. Both suites pass all ordinary tests including local and foreign configuration, pre-send failures, retries and shutdown. Console-only tests may skip.
- [x] AC5. Active references, paths and docs agree. Demo prints the native request, full fixture and `Illustrative policy: route to returns; priority review`. Report all external follow-ups from the implementation plan.
