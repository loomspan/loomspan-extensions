# PostgreSQL authored SQL and binding implementation plan

[Ticket](../tickets/postgresql-pr-2.2-sql-and-parameter-binding.md) ·
[Library observations](../research/2026-12-28-postgresql-pr-2.2-sql-and-parameter-binding.md) ·
[PG3](../phases/postgresql-implementation-roadmap.md#pg3--authored-sql-and-parameter-binding) ·
[Language](../future/data-extension.md#named-parameter-syntax)

The pack resolves connection properties (`ConnectionSettings.java:30–55`)
but has no statement preparation path. Spring JDBC 7.0.8 expands lists,
accepts paths and rewrites dollar bodies and nested comments. pgJDBC
42.7.14 consumes question marks left to right and understands neither
named inputs nor the pack's transaction restrictions. Use one pack-local
lexical pass and let the driver handle prepared execution. Keep driver
parser internals in tests. No dependency on Spring JDBC or SQL grammar.

## Contract and Compatibility Impact

| Surface | Owner, consumer and treatment |
| --- | --- |
| Framework dependency | Keep v1 `skillConfig()` and final `input()` distinct. Framework validates and transforms once. |
| Configuration and skill author | Application supplies `config.sql`. Introduce the design's named values and statement boundaries. Operator settings stay fixed. |
| Result and failure | Pack rejects invalid configuration and missing names locally. Preserve JDBC failures, including SQLSTATE, for executor reporting. No result, retry or diagnostics changes. |
| External integration | Retain pgJDBC and `stringtype=unspecified`. PostgreSQL owns authorization, casts and expression validity. |
| Internal implementation and extension consumer | Package-private preparation and binding only. No registration, bean, supported Java signature or public customization. |

Pipeline notes aligned. First SQL implementation. Update local tests and pack
README together. No existing SQL callers or Java-to-Go coordination.

## Phase 1 — Compile one statement

Under `extensions/postgresql/src/main/java/ai/loomspan/extensions/postgresql`
add a package-local scanner producing JDBC text and immutable occurrence names.
Read only nonblank string `sql` from the leaf. Keep state per call, scan
forward and retain only output, names and a bounded command prefix.

- Copy ordinary and escape strings (including doubled quotes and E-string
  backslash escapes), doubled quoted identifiers, exact case-sensitive tagged
  and untagged dollar bodies, CR/LF line comments and nested block comments.
  Fail closed on unterminated regions. Match the supplied pgJDBC session's
  ordinary-string backslash rules using `PGConnection.getParameterStatus`
  for `standard_conforming_strings` via JDBC unwrap, with no SQL probe.
  Respect token boundaries including dollar signs inside unquoted identifiers.
- Outside those regions preserve `::` before recognizing colon names.
  Match letters or underscore then letters, digits or underscores by code
  point. Reject dotted parameter paths and standalone positional dollar
  tokens followed by digits. Leave unrelated punctuation alone. Emit one
  placeholder per occurrence. Double each authored question mark and
  separate touching placeholders and escapes with spaces on either side
  as needed. Thus `:doc?:key` becomes `? ?? ?` and authored `??` becomes
  `????`. Never split a native operator or classify question-mark intent.
- Require one nonempty statement. Permit a trailing delimiter and trivia.
  Reject further statements. Inspect only initial unquoted command tokens
  ignoring whitespace and comments, case-insensitively. Reject BEGIN, START
  TRANSACTION, END, COMMIT, ABORT, ROLLBACK including TO, SAVEPOINT, RELEASE
  [SAVEPOINT], PREPARE TRANSACTION, COMMIT/ROLLBACK PREPARED and SET
  TRANSACTION or SET SESSION CHARACTERISTICS AS TRANSACTION. Match specific
  forms first. Include the command and explain that each invocation opens a
  separate JDBC connection. Leave ordinary PREPARE, SET, CTEs, calls and DDL
  alone. No command allowlist, path traversal or expression parser.

- [x] Run `mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlSqlTest" test`
  for boundaries and actual driver parsing per the testing plan.

## Phase 2 — Bind on a supplied connection

Add package-local `PostgresqlStatement`. Separate preparation from binding
so the lifecycle owner can use try-with-resources on the returned statement
before calling bind. Compile and check every name via exact `containsKey`
on the final input before `prepareStatement`. Report the missing name.
Retain ordered occurrences and the captured input for one invocation only.
Bind from index one, ignoring extras and never building SQL from values.

| Input | Setter |
| --- | --- |
| Present null, string, boolean | `setNull(Types.NULL)`, `setString`, `setBoolean` |
| Byte/short, integer, long | `setShort`, `setInt`, `setLong` |
| Float, double | `setFloat`, `setDouble` |
| BigInteger, BigDecimal | `setBigDecimal` via exact constructor or unchanged decimal |
| JSON map or array | `setObject` with one `PGobject` typed `jsonb` containing serialized JSON |

Declare BOM-managed `tools.jackson.core:jackson-databind` directly in the
pack POM as in Decisions (`pom.xml:48–49`). Use a reusable pack-local
Jackson 3 JsonMapper initialized on demand for structured inputs. Preserve
keys, nested nulls and precision. Reject unsupported scalar types without
stringification. Preserve causes on serialization errors. Never execute,
close the supplied connection, set autocommit or manage cancellation here.
PG4 owns lifecycle, PG7 adds binary values and PG6 integrates execution,
actual transforms, statement closure and database diagnostics.

- [x] Run focused binding and driver checks, descriptor validation and pack
  verification in the [testing plan](2026-12-28-postgresql-pr-2.2-sql-and-parameter-binding-testing.md).

## Skill-Authoring Documentation Impact

Affected in `extensions/postgresql/README.md`. Show a short config fragment,
exact final input, casts, JSONB, native question marks, missing versus null,
one-statement restriction and separate connections. Explain the preparation
scope without claiming installed execution. Back each example with the tests
below. Framework beta.11 `skill-authoring/executor-skills.md:37–82` is
**aligned** with `ExecutionCoordinator.java:177–200` and
`ExecutorInputTransformIntegrationTest.java:214–232`. No generic syntax,
topic routing or coverage table change.

- [x] Check README examples against observed JDBC text and setters. Record
  driver assumptions, verification and live handoff in the checkpoint.
