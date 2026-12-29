---
date: 2026-12-29T00:26:48-08:00
researcher: Codex (GPT-6)
git_commit: bd50f1e80caff7a44df0be842bba8befb95c8328
branch: codex/scaffold-extensions
repository: loomspan-extensions
topic: PostgreSQL results, retrieval limits and session binary resources
tags: [research, codebase, postgresql, pgjdbc, resources]
status: complete
last_updated: 2026-12-29
last_updated_by: Codex (GPT-6)
---

# PostgreSQL results and binary resources

## Research question and summary

Where do the [ticket's result, retrieval and binary contracts](../tickets/postgresql-pr-2.4-results-and-binary-resources.md)
meet current JDBC and Framework behavior? The working tree includes ongoing
connection lifecycle changes beyond the recorded commit. The manager prepares
and binds a statement, then calls supplied work with a live checkpoint.
Only tests supply that work. No pack result serializer, binary resource
adapter, SQL execution method or registered executor exists at this snapshot.

## Detailed findings and code references

Paths below use `extensions/postgresql` and its main or test
`java/ai/loomspan/extensions/postgresql` package. Framework paths use
`../loomspan-framework/src/{main,test}/java/ai/loomspan` at
`36caa7bce9bf55c000c1e43e95a52afb496949f5`.

### Contract ownership and current consumers

| Surface | Evidence |
| --- | --- |
| Pack declarations and construction | `pom.xml:7-54` owns the unpublished artifact, Boot 4.2.0-RC2, Framework beta.11 snapshot, Jackson 3 databind and pgJDBC. `PostgresqlAutoConfiguration.java:6-14` binds policy and registers one internal manager with a destroy callback. No conditional override, supported SPI, result bean or public mapper customization appears. `README.md:3-9` identifies construction as internal. |
| Configuration and manifests | `PostgresqlPolicy.java:9-46` accepts positive int rows and long bytes, defaulting to 10,000 and 10,485,760. `ConnectionSettings.java:30-73` clones direct driver properties and reads the selected consumer connection. Neither retrieval limit currently reaches JDBC. The README gives leaf fragments. No installed PostgreSQL example yet. |
| Binding and inputs | `PostgresqlStatement.java:17-71` reads the connection's string mode and final input. It checks presence before prepare and checkpoints each occurrence, including repeats. Null binds SQL NULL, strings stay strings, scalars use typed setters, maps and lists use a private lazy JsonMapper and one jsonb PGobject. Other leaves fail. No binary list or handle branch exists. |
| Result, failure and diagnostics | `PostgresqlConnections.java:26-33,146-169,198-236` returns the work value or propagates the original failure, subject to a winning cutoff. No output envelope, transform, executor diagnostic event, trace schema or Console REST/SSE/NDJSON boundary is defined by this pack. No Java-to-Go consumer appears in this path. |

### Operation and test architecture

`PostgresqlConnections.java:51-67,114-169,173-268` captures settings before
admission. Its virtual worker opens the connection and switches once to
query time before preparation. The operation owns both JDBC handles around
binding and work. The same checked callback observes live cancellation,
remaining Framework time and elapsed operator time. A caller can leave
before cancellation, abort and cleanup finish. Only physical owners release
slots. The worker returns after the statement and connection close.

`Fixtures.java:17-64` supplies mocked v1 calls with mutable cancellation and
deadline controls. `ControlledJdbcTest.java:52-68` records preparation,
setters, execution, result access and close. `PostgresqlConnectionsTest.java:90-103,312-426`
supplies work and drives staged cutoff and failure. `PostgresqlStatementTest.java:47-61,92-177,190-216`
observes setter ordering, JSONB, missing and unsupported values and ownership.
`DriverSettingsTest.java:19-92` parses real driver settings.
These are controlled calls without an active session or server.

### Local driver evidence

Read-only `javap -p -c` inspection of the cached
`org.postgresql:postgresql:42.7.14` JAR established the following details.

- `PgStatement.setMaxRows` stores an int. `setLargeMaxRows` calls
  Driver.notImplemented. Policy accepts Integer.MAX_VALUE. A further row
  cannot fit that setter at this endpoint. Even empty JSON objects separated
  by commas would exceed Java String length before that many rows.
- `PGStream.setMaxResultBuffer` delegates to
  `PGPropertyMaxResultBufferParser.parseProperty`. Plain digits parse as
  long bytes and the parser caps large allowances at 90% of known maximum
  memory. `PGStream.receiveTupleV3` offsets 0–34 subtract length, column count
  and four bytes per field from the message before charging payload.
  `increaseByteCounter` rejects excess via a maxResultBuffer diagnostic and
  PSQLState.COMMUNICATION_ERROR. That state alone does not identify overflow.
  Payload excludes JSON label and delimiter overhead. Hex BYTEA can consume
  two digits per byte plus prefix, and stored JSON whitespace also counts.
- `PgPreparedStatement.setBinaryStream(int,InputStream,long)` rejects lengths
  above Integer.MAX_VALUE. The no-length setter delegates to setBytea.
  `StreamWrapper(InputStream)` starts copying with a 51,200 byte threshold.
  A setter can perform I/O. The current statement scope lasts through work.
- `PgResultSet.getObject(int,Class)` includes OffsetTime via getOffsetTime.
  `PgArray.getResultSetImpl` constructs INDEX and VALUE columns using the
  element OID for leaves and array OID for nested values, with an internal
  JDBC statement. This is separate from the outer SQL row count.
  Bytecode inspection establishes available paths only.

### Framework boundary and documentation

`internal/core/ExecutionCoordinator.java:177-200` prepares resources based on
input transform presence, applies the transform, invokes the registered
method, closes diagnostics and then publishes the raw result.
`internal/vfs/RefResolver.java:25-32` also resolves whole references recursively
for generic untransformed inputs. `DefaultRefResolver.java:23-46` verifies
marked inputs, retaining references and descriptors for transforms.
Output-only transforms preserve direct preparation. An unlisted string in
the **final** map is distinct from a value already delivered as a handle.
`internal/core/JavaSkillInvoker.java:35-39` preserves String results exactly.

The supported surfaces are `api/extensions/v1/SkillExecutorInvocation.java:46-94`,
`api/SkillResources.java:4-22`, `api/ResourceWriter.java:3-6` and
`api/SkillResource.java:5-15`. Captured resources retain original mission
authority across threads. Resolution accepts a current handle, reference or
closed descriptor. Creation accepts a caller-owned source or an IOException
writer whose destination is callback-scoped. Publication requires verification
and authorization. Already published content belongs to the session even
after readers close or later work fails. `internal/vfs/InvocationSkillResources.java:16-29`
delegates input transfer and publication. `integration/ExecutorResourceIntegrationTest.java:17-75,79-114`
exercises selected descriptors, duplication, handles and expiry.

**Aligned** with the sibling beta.11 loomspan-docs references
`java-api/java-skills.md:70-84,356-388,438-450` and
`skill-authoring/executor-skills.md:66-82,382-399`. Author-facing changes
concern pack-specific final parameter selection, row values, references,
limits and failure semantics. No generic Framework authoring change appears.

## Historical context and related research

The [settings plan](../plans/2026-12-28-postgresql-pr-2.1-pack-configuration-and-tls.md)
identifies the driver property. The [binding plan](../plans/2026-12-28-postgresql-pr-2.2-sql-and-parameter-binding.md)
and [operation plan](../plans/2026-12-28-postgresql-pr-2.3-connection-lifecycle.md)
separate final values from lifecycle ownership. See also [lifecycle research](2026-12-28-postgresql-pr-2.3-connection-lifecycle.md).
The [design](../future/data-extension.md#sql-execution-results) specifies
single-pass complete UTF-8 rows or affectedRows, exact label validation,
type fidelity and one budget including each new resource. The [roadmap](../phases/postgresql-implementation-roadmap.md#pg5--result-fidelity-and-retrieval-bounds)
assigns local doubles here, installed transforms and sessions to PG6 and
live conversions, retrieval and buffer qualification to PG8.

## Open questions for planning

Which internal sizing arithmetic and finite row bound cover policy extrema?
How will the serializer account for buffered and closing bytes interleaved
with resource writes, and how will binding retain independent streams through
execution and partial failure? These are implementation choices within the
ticket. No developer decision emerged from the current evidence.
