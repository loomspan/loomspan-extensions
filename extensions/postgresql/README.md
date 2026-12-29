# Loomspan PostgreSQL

Boot registers the reference-only `default:postgresql` executor. Applications
declare callable YAML skills. Each invocation prepares and executes one
statement on a fresh connection and returns complete JSON text. Installation,
validation and publication open no database connections. The pack supplies
no DataSource. Java classes and Spring beans are internal construction details.

Start with the [customers application](examples/customers/README.md) for the
table definition, configuration file, sample calls and expected output.

## Install and verify

Install the [pinned JSLT dependency](https://github.com/loomspan/loomspan-framework/blob/main/docs/building-jslt.md)
and run `./mvnw.cmd -B install` in the sibling Framework checkout. Then run
these commands from the Extensions root with Java 21 and Maven 3.9+.

```shell
mvn -B -f extensions/postgresql/pom.xml clean install
mvn -B -f extensions/postgresql/examples/customers/pom.xml clean verify
```

Add the unpublished `ai.loomspan.extensions:loomspan-postgresql:0.1.0-SNAPSHOT` to the engine.
The tested combination uses JetBrains Java 21.0.2, Maven 3.9.6,
`ai.loomspan:loomspan-spring-boot-starter:1.0.0-beta.11-SNAPSHOT`,
Spring Boot 4.2.0-RC2 and pgJDBC 42.7.14. To check coexistence separately,
install Decisions and run the test profile.

```shell
mvn -B -f extensions/decisions/pom.xml clean install
mvn -B -f extensions/postgresql/pom.xml -Pboth-packs clean verify
```

## Engine operators

Boot discovers one immutable policy per engine. Omit the whole section for
these defaults. Unknown keys and invalid values fail startup. Changes require
an engine restart. Keep credentials and destinations in application settings.

```yaml
loomspan-extensions:
  postgresql:
    max-concurrent-operations: 20
    max-concurrent-operations-per-application: 5
    acquisition-timeout: 5s
    query-timeout: 30s
    max-rows: 10000
    max-result-bytes: 10485760
    permitted-ssl-modes: [verify-full]
```

Counts must be positive integers. The two concurrency limits are independent.
Bytes must fit a signed 64-bit integer, other counts a signed 32-bit integer.
Use positive Boot durations representable in nanoseconds. Zero is invalid.
The mode set must contain at least one of `verify-full` and `disable`, with
no other values. Applications and skills cannot override engine policy.

### Operation limits and cleanup

Each operation needs both an engine slot and a slot for the executing YAML
leaf's full namespace. For example, `billing:lookup` and `billing:report`
share one allowance across connection names and publications. Waiting for
that allowance leaves engine capacity available to other namespaces.

The acquisition timeout covers waiting and opening a fresh connection,
including TLS and authentication costs on every call. There is no pool or
session reuse. Once connected, one query timeout covers preparation,
binding, execution, retrieval and processing. Earlier Framework deadlines
and live cancellation apply throughout.

On cutoff the caller can leave while the driver is still busy. The manager
attempts cancellation of the statement and abort of the connection when
available. It closes a late connection without starting SQL. Both slots
remain occupied until physical work and cleanup finish, which may take
indefinitely if the driver stalls. Shutdown stops admission and requests
cancellation of active work. Server cancellation is best effort. A write
may already have committed under autocommit even if the call fails.
The manager never retries SQL.

## Application settings and skill selection

Use Framework YAML Config Data for startup or publish the complete application
namespace configuration. No PostgreSQL settings are needed at startup.
For a standalone application in `default`, supply the connection once.

```yaml
loomspan:
  executor-config:
    default:
      postgresql:
        connections:
          crm:
            host: db.example.org
            database: crm
            username: app
            password: { $var: CRM_PASSWORD }
```

The corresponding local leaf fragment selects the exact connection name.

```yaml
executor: postgresql
config:
  connection: crm
```

For a shared executor in `default`, publish that namespace as Public before
publishing a foreign leaf. The `billing` application supplies its own settings.
The owner needs no PostgreSQL entry.

```yaml
loomspan:
  executor-config:
    billing:
      postgresql:
        connections:
          crm:
            host: billing.example.org
            port: 5433
            database: billing
            username: billing_reader
            password: { $var: BILLING_PASSWORD }
            ssl_mode: verify-full
            ssl_ca_certificate: { $var: BILLING_CA }
```

```yaml
executor: default:postgresql
config:
  connection: crm
```

Framework resolves whole-node variable references. Supply each referenced
variable, including the complete multiline PEM for `BILLING_CA`. Publish
the complete target namespace again to rotate credentials or trust. New
admissions use the new snapshot after successful publication. Retained
invocations keep their captured values. Startup-only changes require restart.

The resolver reads the executing leaf's `config.connection` and looks up one
case-sensitive, literal key under that application's `connections`. Dots are
literal. Only the selected entry is validated. Missing settings fail before
connecting, even when another application or the owner has a matching entry.
Runtime input has no role in selection.

| Field | Requirement |
| --- | --- |
| `host` | Single ASCII DNS name without a trailing dot, dotted decimal IPv4 or IPv6 with optional brackets and no zone identifier. Supply the port separately. |
| `port` | Optional integer or decimal digit string from 1 to 65535. Defaults to 5432. |
| `database`, `username`, `password` | Required nonblank strings. Supply individual values. |
| `ssl_mode` | Optional exact mode, defaults to `verify-full`. |
| `ssl_ca_certificate` | Optional contents of one currently valid PEM X.509 CA certificate with BEGIN and END lines. Paths and bundles are rejected. |

Strings must be nonblank UTF-8 text without NUL. Connection strings and
extra fields, including driver options, are rejected. The resolver encodes
the database name and passes credentials separately.

### Transport security

`verify-full` requires encryption, chain validation and hostname verification.
The configured Java trust store remains active. A supplied CA adds trust only
for this connection and leaves JVM defaults unchanged. Validation failures
have no weaker fallback mode.

For isolated development, the operator can set
`permitted-ssl-modes: [verify-full, disable]`. Plaintext also requires the
connection to set `ssl_mode: disable` explicitly. An omitted mode fails if
the operator excludes `verify-full`. A supplied certificate must be valid
even for plaintext, where it adds no trust.

## SQL and final input

Put one PostgreSQL statement in the leaf's `config.sql`. This fragment shows
the preparation contract.

```yaml
executor: postgresql
config:
  connection: crm
  sql: SELECT :doc?:key, :customerId::uuid, CAST(:customerId AS uuid)
```

Given this final executor input, the four positions receive one JSONB object,
the key string and the same UUID string twice.

```json
{"doc":{"name":"Ada"},"key":"name","customerId":"2adfca0c-424e-47e6-b406-310846ffbafb","sql":"COMMIT"}
```

Framework validates business input and applies any `input_transform` before
handoff. Match final top-level keys exactly, including case. Start a name
with a letter or underscore and continue with letters, digits or underscores.
Use the transform to extract nested values. Missing names fail before
preparation, explicit null binds SQL NULL and unreferenced keys are ignored,
including the extra `sql` above. Values cannot supply identifiers or SQL syntax.

Strings use `setString` with `stringtype=unspecified`. Use casts where
PostgreSQL needs type context. Booleans and numbers use typed setters.
Each object or array, including an empty array, binds as one JSONB value.
Write native operators such as `?`, `?|`, `?&` and `@?` directly.
Only named parameters bind. A bare `?` in `WHERE id = ?` is left for
PostgreSQL to diagnose. Positional `$1` parameters are rejected.

An optional trailing semicolon and comments are allowed. Quoted text and
comments preserve embedded punctuation. Explicit top-level transaction
commands are rejected because each invocation requires a separate JDBC
connection. PostgreSQL governs permissions and expression validity.

### Binary parameters

Framework supplies a handle for each marked resource input when there is
no `input_transform`. An output-only transform preserves that behavior.
Each handle binds as a binary stream without additional configuration.

An input transform receives JSON. List the **final** SQL names that need
resource resolution in `config.binary_parameters`.

```yaml
input_schema:
  type: object
  properties:
    attachment: {type: string, x-loomspan-resource: true}
    caption: {type: string}
  required: [attachment, caption]
input_transform:
  language: jslt
  expression: '{"content": .attachment, "caption": .caption}'
config:
  connection: crm
  binary_parameters: [content]
  sql: INSERT INTO documents (content, caption) VALUES (:content, :caption)
```

For final input `{"content":"ref://one","caption":"ref://one"}`, only
`content` supplies bytes. The caption stays text. Use a list of nonblank
names. Each listed non-null binding resolves a handle, session reference
or Framework resource descriptor through the invocation. Invalid or
unavailable resources fail before execution. Repeated parameters use
independent streams. Explicit null still binds SQL NULL.

## Results and limits

Reads and writes with `RETURNING` produce `{"rows":[{"Id":42}]}` for one
matching row and `{"rows":[]}` for none. Preserve distinct labels with SQL
aliases. Exact duplicates fail even for empty results. Updates without
a result set produce a count such as `{"affectedRows":0}`.

| PostgreSQL value | JSON representation |
| --- | --- |
| SQL NULL, JSON null | null |
| Boolean | Boolean |
| Character, text, casts to text and unmapped types | Exact driver string including whitespace. Missing text for a non-null value fails. |
| Integer, NUMERIC, DECIMAL, real, double precision | Number with integer or decimal precision or round-trip floating precision. Nonfinite values fail. Cast to text for consumers with limited numeric precision. |
| DATE, TIME, TIMESTAMP | ISO date or local time or timestamp, retaining fractional seconds |
| TIMETZ, TIMESTAMPTZ | ISO time with its offset or UTC timestamp ending in `Z` |
| UUID | Lowercase hyphenated string |
| JSON, JSONB | Parsed value including scalars. Cast to text for stored formatting. |
| Native array | Nested arrays in element order with these same conversions, including nulls. Subscript bounds are omitted. Reuse as one JSONB input. |
| BYTEA | Session reference string, even for zero bytes. Select `encode(content, 'hex')` for inline text. |

Conversion failures stop the operation. Use resource references within the
same live Framework session. Framework controls access, expiry and session
capacity independently. Resources already published can remain charged
even if processing a later column fails.

Before `output_transform`, `max-rows` counts result rows, including
`RETURNING`, and excludes update counts. `max-result-bytes` counts the
complete UTF-8 JSON text including syntax, escaping, labels and references
plus every byte copied into new resources. Equality passes. Overflow fails
without a partial result. Use SQL `LIMIT` or select smaller values. Under
autocommit, a write may have committed before retrieval or conversion fails.

Internally the statement allows one excess row for detection up to the
driver's signed integer maximum. Even empty objects cannot fit in one Java
String at that maximum. The driver payload allowance (`maxResultBuffer`)
is twice the byte limit to allow for hex BYTEA, capped at the signed long
maximum. pgJDBC can reduce this based on heap size. Encoding prefixes or
stored JSON whitespace can trigger driver rejection before the final
result limit. The driver may buffer rows and decode a complete value before
exposing its stream. These limits do not guarantee a heap ceiling.

## Diagnosing failures

Framework checks authorization and input, applies any input transform,
then calls PostgreSQL. Invalid connection settings fail before opening.
SQL and binding checks may need a connection but fail before execution.
Output transforms and schema validation operate on the completed result.
The pack supplies compact JSON text independently of application mapper
formatting. The canonical trace can expose the original `executorOutput`
before projection. Restrict trace access to authorized readers.

The executor propagates failures and attempts to record an ERROR diagnostic
with the underlying details and available SQLSTATE. At cancellation or
deadline cutoff the recorder may already be closed. A diagnostic alone
does not determine the invocation outcome.

- For `max-rows`, `max-result-bytes` or an identified pgJDBC
  `maxResultBuffer` rejection, reduce rows or selected values in SQL.
  The driver's communication state `08S01` alone cannot identify overflow.
- For `max-session-size`, check all resources published in this session.
  A smaller output projection cannot reduce either charge.
- For an ambiguous write, inspect database state before considering another
  attempt. A timeout, driver rejection, failed transform or later workflow
  failure cannot undo a committed write. The executor never retries or
  issues compensating SQL.

## Verification scope

[Local tests](src/test/java/ai/loomspan/extensions/postgresql) cover startup
and shutdown (`PostgresqlStartupTest`), settings isolation (`ConnectionSettingsTest`),
JDBC fixture cleanup (`ControlledJdbcTest`), driver parsing (`DriverSettingsTest`)
and chain acceptance (`ConnectionTrustTest`). `PostgresqlSqlTest` checks
translation against pgJDBC's parser. `PostgresqlStatementTest` observes the
example's JDBC text, setter calls, binary inputs and rejection paths.
`PostgresqlResultsTest` checks typed output, resource bytes and exact limits.
`PostgresqlConnectionsTest`
checks admission, deadlines, cancellation and cleanup with controlled JDBC
calls and a simulated clock. The [installed consumer tests](examples/customers/src/test)
exercise actual Framework discovery, publication, invocation, session resources
and diagnostics with controlled JDBC. Local verification requires no database
or external credentials. Live TLS, server effects, driver buffering and
cancellation still require qualification against PostgreSQL.
