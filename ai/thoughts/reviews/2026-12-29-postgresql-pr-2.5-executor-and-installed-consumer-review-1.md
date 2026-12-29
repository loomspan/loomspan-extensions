## Code Review Findings

### [P3] Detect virtual worker starts in the unused-engine checks

- **Location** — `extensions/postgresql/examples/customers/src/test/java/ai/loomspan/examples/customers/StartupConsumerTest.java:53` and `extensions/postgresql/src/test/java/ai/loomspan/extensions/postgresql/PostgresqlStartupTest.java:95`.
- **Evidence** — Both tests searched JFR stack frames for the pack. A temporary Java 21 JFR probe started a virtual thread named `postgresql-operation`. Its start event contained the correct Java thread name but only VM frames. The JDK emits the event before calling the runnable.
- **Trigger** — Starting an operation or cancellation worker before first use can leave no pack frame in the start event.
- **Impact** — The tests could pass despite a premature worker start. I found no such start in production.
- **Recommendation** — Check the virtual event's Java thread name against both names assigned in PostgresqlConnections at lines 142 and 260.

## Findings Resolved in This Context

Fixed the P3 finding in both tests. They now check virtual-thread names while retaining platform-thread stack checks and the pack class-load check. Rechecked all three startup configurations. No production change or remaining actionable finding.

## Open Questions and Assumptions

None. The Full profile covers this test correction.

## Verification Results

From the Extensions root on Windows, before the test-only correction, with no test failures or errors.

- PASS — `mvn -version` (Maven 3.9.6, JetBrains Java 21.0.2).
- PASS — `mvn -B -f extensions/postgresql/pom.xml "-Dtest=PostgresqlStartupTest,PostgresqlExecutorTest" test` (26).
- PASS — `mvn -B validate`.
- PASS — `mvn -B -f extensions/decisions/pom.xml clean install` (89).
- PASS — `mvn -B -f extensions/decisions/examples/support-triage/pom.xml clean verify` (20 passed, optional Console check skipped).
- PASS — `mvn -B -f extensions/postgresql/pom.xml -Pboth-packs clean verify` (174).
- PASS — `mvn -B -f extensions/postgresql/pom.xml clean install` (174).
- PASS — `mvn -B -f extensions/postgresql/examples/customers/pom.xml clean verify` (23).
- PASS — `mvn -B -f extensions/postgresql/pom.xml dependency:tree "-Dscope=runtime"`.
- PASS — `mvn -B -f extensions/postgresql/examples/customers/pom.xml dependency:tree "-Dscope=runtime"`.
- PASS — `& C:/hamdev/jdk25/bin/jar.exe tf extensions/postgresql/target/loomspan-postgresql-0.1.0-SNAPSHOT.jar`.
- PASS — `& C:/hamdev/jdk25/bin/jar.exe tf extensions/postgresql/examples/customers/target/customers-0.1.0-SNAPSHOT.jar`.
- PASS — `Get-FileHash -Algorithm SHA256 extensions/postgresql/target/*.jar,$HOME/.m2/repository/ai/loomspan/extensions/loomspan-postgresql/0.1.0-SNAPSHOT/*.jar` matched `6401DE903DE0F2952238FFBFCA0411DD916CA9638EC30A42687471B137B43C0C`.
- PASS — `Get-FileHash -Algorithm SHA256 extensions/postgresql/pom.xml,$HOME/.m2/repository/ai/loomspan/extensions/loomspan-postgresql/0.1.0-SNAPSHOT/*.pom` matched `1606F384786471B258AE9F848EB46521D20F3EE0639670A15219DF96CC30F78F`.

After correction, with zero failures, errors or skips.

- PASS — `git diff --check`.
- PASS — `mvn -B -f extensions/postgresql/pom.xml "-Dtest=PostgresqlStartupTest" test` (25).
- PASS — `mvn -B -f extensions/postgresql/pom.xml -Pboth-packs "-Dtest=PostgresqlStartupTest" test` (25).
- PASS — `mvn -B -f extensions/postgresql/examples/customers/pom.xml "-Dtest=StartupConsumerTest" test` (1).

## Requirements and Plan Conformance

Reviewed unstaged changes and new files on codex/scaffold-extensions against 4979cc0, including the independent application and its test fixtures. No staged changes. Rechecked scope and the changed assertions after correction. No partial or missing local criteria.

| Criteria | Evidence |
| --- | --- |
| 1–2 | PostgresqlStartupTest and StartupConsumerTest verify the signature, JAR origin, empty callable catalog, policy binding, no DataSource, no connect or pack workers through restoration and unused shutdown. Both packs load together. |
| 3–4 | CustomersTest executes the application methods, production skills and crm.yaml. It checks SQL, ordered bindings, fresh connections, schema rejection, exact results including empty rows, JSLT projection, precision and byte boundaries under two mapper configurations. |
| 5–6 | PublicationTest checks retained and fresh resolved credentials and CAs, removal and republication, separate owner settings, restart policy and foreign leaf capacity through an actual parent call. |
| 7 | BinaryConsumerTest passes real session references between tools, rejects unavailable references and verifies empty content, duplicated bindings and independent pre-projection limits. |
| 8–9 | PostgresqlExecutorTest and FailureConsumerTest cover diagnostic failure, cyclic causes, SQLSTATE, prepared question marks, pgJDBC buffer rejection versus ordinary communication and extension errors, committed-effect uncertainty, no rollback or replay, cleanup and recovery. The installed driver PGStream bytecode confirms the message prefix. |
| 10 | LifecycleConsumerTest holds connect, execute and read across each cutoff. Capacity stays charged until physical release. It checks closes and subsequent successful calls. |
| 11–12 | Clean builds and archive contents confirm independent packaging without test doubles. Runtime trees agree on Framework beta.11-SNAPSHOT, Boot 4.2.0-RC2, JSLT 0.1.15-jackson3-cf30e6d, Jackson 3.1.8 and pgJDBC 42.7.14. The starter hash matches Framework 36caa7b's local build. The test plan identifies the matching candidate, WSL checks and mandatory live matrix. No open local deferrals. |

Compatibility and scope align with the agreed plans. Framework retains validation, authorization, generation capture, transformation and session ownership. The package-private bean delegates to the existing manager and result processor. No new public Java API, replacement hook, compatibility path, Console boundary or diagnostic rewriting. Portable manifest names preserve business fields. The test-only driver and loopback fixtures stay isolated from runtime.

## Skill-Authoring Documentation Impact

**Affected and aligned.** Reviewed README.md, extensions/postgresql/README.md, examples/customers/README.md under the pack and the design examples against the installed suites, ConnectionSettings, PostgresqlResults, Framework ExecutionCoordinator and JavaSkillInvoker. Matching loomspan-docs references include skill-authoring/README.md, source-verification.md, executor-skills.md and java-api/java-skills.md. The guides distinguish application settings, fixed policy, SQL and resource rules, diagnostics and local versus live evidence. Generic Framework semantics and coverage table remain current. LLM-first usability passes.

## Residual Risks and Optional Developer Checks

Live TLS, SQL effects, server cancellation and real driver buffering require separate Level 2 qualification. V1 remains pending matching setup, all scenarios and teardown. No optional developer check.

## Disposition

**Candidate clean, fresh review required.** The correction changed tests only.
