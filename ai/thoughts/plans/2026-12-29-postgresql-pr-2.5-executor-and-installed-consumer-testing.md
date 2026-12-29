# PostgreSQL installed application testing plan

## Scope and failing test first

[Plan](2026-12-29-postgresql-pr-2.5-executor-and-installed-consumer.md) and [ticket](../tickets/postgresql-pr-2.5-executor-and-installed-consumer.md).
Paths below start in `extensions/postgresql`. Existing startup, statement,
connection and result tests protect component behavior. They cannot detect a
missing Boot executor, stale application selection or a lost session handle.

- [x] First extend `src/test/java/ai/loomspan/extensions/postgresql/PostgresqlStartupTest`
  with `registration`. In its empty Boot context find exactly one bean method
  with the public annotation for default/postgresql and verify the sole v1
  invocation parameter and String return. Expect zero matches before wiring.
  Keep driver and worker laziness checks while allowing executor class loading.
- [x] Add pack unit `PostgresqlExecutorTest` beside it. Use Fixtures.Request,
  existing manager opener and a throwing v1 diagnostic recorder. Check original
  exception identity, wrapped and chained SQLSTATE, ordinary communication
  failure without overflow misclassification and one connection attempt.

## Installed integration tests

Place the following suites in `examples/customers/src/test/java/ai/loomspan/examples/customers`.
Use the [planned test driver](2026-12-29-postgresql-pr-2.5-executor-and-installed-consumer.md#phase-2--independent-application-and-installed-checks)
under test sources, mocked JDBC interfaces with PGConnection unwrap and
standard string mode, scripted rows/metadata, tracked streams, event counts
and bounded latches. Use synthetic credentials and valid test CAs. Isolate
scenarios, reset scripts after draining, release waits in finally and close
all contexts and loopback servers. Use real Boot, public Framework APIs and
per-session traces under target. No fake executor or Framework internals.

| Suite and criteria | Inputs and expected evidence |
| --- | --- |
| StartupConsumerTest (1–2) | Assert installed pack JAR origin through annotated bean code source, no DataSource, empty callable catalog and failed direct executor lookup. Boot without placeholders. Validate, prepare, publish, snapshot and restore in another context and close unused. Count zero driver calls throughout. Observe pack thread starts with JFR including virtual workers. Exercise distinct policy prefix and both-pack startup via pack profile. |
| CustomersTest (3–4) | Invoke the main application's create and find resources. Check separate connections, exact prepared SQL, name/state/JSONB, ordered direct state and revenue, one execute each, generated id projection, entire sorted rows with nested attributes and empty array. Fail malformed business input before connection. Compare verbatim compact rows and affectedRows including high precision decimal against fixed UTF-8 expectations with default and demonstrably pretty application mapper. At exact bytes succeed and one byte below fail. Assert raw executorOutput before nested JSLT selection and validated object publication. |
| PublicationTest (5) | Test local and Public owner with foreign leaf, absent owner entry and decoy owner credentials. Missing consumer or required credential publishes but fails before connect. Use SkillInvocationHandoff before first use, rotate password and CA via exact variable maps, remove connection, publish identical, invalid and independent owner updates. For each compare retained and fresh driver URL, user, password, trust and buffer properties or zero connects against last successful capture. Vary fixed policy only across restarted contexts and verify effective limits. |
| PublicationTest (6) | Loopback parent in one namespace calls Public foreign leaf using default executor. Hold leaf JDBC with per-app capacity one and spare engine slots. Republish leaf and attempt another leaf call. Verify acquisition timeout without another connection while parent and owner namespaces each execute their own leaves. Release and verify leaf recovery. |
| BinaryConsumerTest (7) | Script loopback parent tool calls to read BYTEA then consume the actual returned reference in the same session. Compare bound bytes including empty, direct marked input, output-only transform and JSLT renamed and duplicated references listed in binary_parameters. Assert invalid, concurrently foreign and post-session references cannot execute SQL. Independently constrain loomspan.resources.max-session-size and pack bytes. Measure successful raw UTF-8 envelope including generated references plus content and exercise equality and one-over using equal-length references. Reducing transform cannot rescue excess rows or combined bytes. |
| FailureConsumerTest (8–9) | Invalid connection fails before opening, missing bind and rejected SQL before execution. For WHERE id = ? assert prepared ?? and zero binds then syntax SQLException 42601. Check cause and ERROR detail in canonical trace. Simulate ambiguous write and runtime JSLT failure after successful write. Count one execute and zero rollback or replay. Contrast pgJDBC maxResultBuffer communication failure with unrelated same-state error and extension overflow, including RETURNING. Check distinct actionable messages, no partial result, all closes and subsequent capacity. |
| LifecycleConsumerTest (10) | At blocked connect, execute and retrieval (including BYTEA read), separately trigger caller cancellation, earlier Framework mission timeout and applicable earlier operator acquisition or query timeout. Keep other clocks generous. Check failure source, no late SQL or replay, cancellation and abort where owned. Delay physical cleanup after caller exit. Prove no replacement connect under one slot while held. Release and observe late connection, stream, result set, statement and connection closes as applicable and successful follow-up. Use bounded event waits, never elapsed time alone. |

## Commands and exit criteria (11–12)

Run from the repository root with Java 21, Maven 3.9+, installed pinned JSLT
and matching Framework beta.11-SNAPSHOT. No external services or secrets.

```powershell
mvn -B -f extensions/postgresql/pom.xml "-Dtest=PostgresqlStartupTest#registration" test
mvn -B -f extensions/postgresql/pom.xml "-Dtest=PostgresqlStartupTest,PostgresqlExecutorTest" test
mvn -version
mvn -B validate
mvn -B -f extensions/decisions/pom.xml clean install
mvn -B -f extensions/decisions/examples/support-triage/pom.xml clean verify
mvn -B -f extensions/postgresql/pom.xml -Pboth-packs clean verify
mvn -B -f extensions/postgresql/pom.xml clean install
mvn -B -f extensions/postgresql/examples/customers/pom.xml clean verify
mvn -B -f extensions/postgresql/pom.xml dependency:tree "-Dscope=runtime"
mvn -B -f extensions/postgresql/examples/customers/pom.xml dependency:tree "-Dscope=runtime"
jar tf extensions/postgresql/examples/customers/target/customers-0.1.0-SNAPSHOT.jar
```

- [x] Record actual commands, prerequisite and resolved versions, red and green
  results, counts, skips and limitations. Resolve all required failures, skips,
  dependency mismatches and checkpoint deferrals. Repeat affected runs on the
  final installation. Confirm application and pack imports, production JARs,
  public surface, JSLT and pgJDBC versions and runtime classpaths match plan.
  Compare both guides, schema and command examples with these cases.
- [x] From Maven's actual local repository record installed JAR and POM paths.
  Compare with built JAR and source POM using `Get-FileHash -Algorithm SHA256`.
  Record the installed digest and dependency evidence here.
- [x] Hand off that JAR, POM and versions for WSL identity comparison with
  `sha256sum` and runtime tree before [all mandatory live scenarios](../phases/postgresql-implementation-roadmap.md#level-2--standalone-live-postgresql-in-loomspan-cloud-test-suite).
  Carry PG2 TLS isolation, PG3 real SQL, PG4 capacity and rotation, PG6
  customer effects and cancellation, PG7 resources and PG5 conversions,
  duplicates and exact bounds. Verify twice the combined byte limit saturated
  at signed long maximum subject to driver heap cap. Measure effective values,
  near-limit results, many rows, oversized values including BYTEA, driver
  rejection despite fitting JSON, concurrent retrieval and RETURNING. Inspect
  independent write effects, explicit failure, cleanup, recovery and no replay.
  V1 awaits matching setup, every live case and teardown. Requalify corrections.

## Level 1 qualification on Windows, 2026-12-29

Ran the commands above from the repository root with JetBrains Java 21.0.2
and Maven 3.9.6. Used the installed Framework starter 1.0.0-beta.11-SNAPSHOT
(SHA-256 `E3567F17DAE9C02DF70F263526CAD8E29FD0B90D212D265430D9F1DC338D6439`)
and its pinned JSLT 0.1.15-jackson3-cf30e6d. Both runtime trees resolved those
versions, Boot 4.2.0-RC2, Jackson databind 3.1.8 and pgJDBC 42.7.14.
No test driver or loopback fixtures in either production JAR or runtime
tree. Used `C:/hamdev/jdk25/bin/jar.exe` for archive listing only, as the
Java 21 installation lacked the command. The consumer loads the installed
pack directly. Source inspection found no pack imports in the consumer,
Framework internal imports, new public pack types or bean override hooks.

| Check | Passed | Skipped | Failures or errors |
| --- | ---: | ---: | ---: |
| Initial registration, expected red | 0 | 0 | 1, zero matching methods |
| Startup and diagnostics after wiring | 26 | 0 | 0 |
| Root validation | All descriptors | 0 | 0 |
| Decisions clean install | 89 | 0 | 0 |
| Support triage clean verify | 20 | 1 optional Console profile disabled | 0 |
| PostgreSQL with both packs | 174 | 0 | 0 |
| PostgreSQL clean install | 174 | 0 | 0 |
| Customers clean verify | 23 | 0 | 0 |

The suites above cover criteria 1–10 as mapped in the matrix. During test
development, both publication cases correctly rejected an absent CA variable.
The assertion expected its variable name, while Framework reported the
configuration path ending in `ssl_ca_certificate`. Checked that path, the
unchanged generation and actual retained and fresh settings. Registered
a test application mapper explicitly because the default Framework fallback
does not expose a mapper bean. Replaced an unavailable assertion helper with
a check of the mission timeout message. All affected checks ran again.
No required skips or open local deferrals. The optional Decisions Console
profile is independent of PostgreSQL qualification.

### Candidate for standalone live qualification

Maven installed `ai.loomspan.extensions:loomspan-postgresql:0.1.0-SNAPSHOT`
under `C:\Users\mgiacomi\.m2\repository\ai\loomspan\extensions\loomspan-postgresql\0.1.0-SNAPSHOT\`.
Compared the following installed files to the built JAR and source POM
with `Get-FileHash -Algorithm SHA256`. Both clean builds produced the
same JAR using the pack's fixed Maven archive timestamp.

| File | SHA-256 |
| --- | --- |
| `loomspan-postgresql-0.1.0-SNAPSHOT.jar` | `6401DE903DE0F2952238FFBFCA0411DD916CA9638EC30A42687471B137B43C0C` |
| `loomspan-postgresql-0.1.0-SNAPSHOT.pom` | `1606F384786471B258AE9F848EB46521D20F3EE0639670A15219DF96CC30F78F` |

Transfer these two files to the standalone suite. In WSL compare
`sha256sum loomspan-postgresql-0.1.0-SNAPSHOT.{jar,pom}` against this table,
verify the starter digest and run `mvn -B dependency:tree -Dscope=runtime`
on the live consumer before setup. Use the level 2 matrix and retrieval
checks above with the real driver and disposable server. Record the image,
versions, effects and teardown. The local fixtures establish no server,
TLS, actual buffering or provider claims. V1 remains pending successful
matching setup, all mandatory scenarios and teardown. Requalify corrections.
