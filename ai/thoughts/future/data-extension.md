# Data extension

## Guiding principles

Start with the simplest design that meets the need. Reuse Framework capabilities
and keep the extension focused on database work. Add complexity only when
experience building real applications shows a benefit that justifies the extra
work for application authors and maintainers.

Design the public API as a coherent whole. Make breaking changes where they
improve the design and update affected callers and tests directly. Omit
compatibility shims and migrations. Document only the intended behavior.

The engine operator sets resource limits to protect shared resources. Each
extension enforces the limits appropriate to its operations. Applications
and skills cannot override those limits. Operator policy never supplies
missing application settings or credentials.

### Extension independence

Use `ai.loomspan.extensions` as both the Maven group ID and Java package
prefix for official Loomspan extensions. Each extension has its own artifact,
Java package and release version.

The [Decisions namespace migration](../tickets/decisions-namespace-migration.md)
established these conventions for the reference extension.

Each extension owns its implementation, configuration interpretation, resource
management, lifecycle, and provider-specific behavior. Framework supplies
general-purpose execution, configuration delivery, validation, transformation,
cancellation, and diagnostics through its public contracts.

Adding an extension should ordinarily require no Framework changes. Any proposed
Framework enhancement must address a general-purpose need that benefits
Framework independently of the extension that prompted it.

Share implementation across extensions in the extensions repository when
demonstrated reuse justifies it.

## Binary resources

Use Framework's public `SkillResources` API to exchange temporary binary data
between skills in the same session. Framework owns resource creation, storage,
metadata and cleanup. A returned reference or session ID grants no access
after execution. To retain bytes, persist them through a storage extension
during execution and return the provider's identifier.

## Data hosting and ownership

Users choose their storage provider and grant their applications access through
Loomspan extensions. Cloud supports storage extensions in the same way it supports
other extensions. Supabase is an early integration target. Cloud leaves the choice
of provider to the user and has no recommended or default provider.

Users retain ownership and administrative control of their external data. They
manage provisioning, capacity, billing, backups, and retention with their provider.
In the initial release, Loomspan Cloud does not provision application databases,
meter external storage, or bill users for storage capacity. Deleting a Loomspan
application leaves its externally stored data intact.

## Documentation

Each extension owns its setup and usage guidance, including provider-specific
connection examples. This keeps the guidance useful to developers who use
Loomspan Framework directly. Cloud documentation covers Cloud-specific tasks
such as setting application variables. Provider documentation remains the
reference for administering the storage service.

## Extension configuration

Use Framework's executor configuration, skill configuration, variable
resolution and publication mechanisms for application settings. Decisions
illustrates how Framework delivers these settings. Each extension interprets
and validates its settings and manages its runtime resources. PostgreSQL uses
Spring Boot startup properties for its engine-wide operator policy.

In Loomspan Cloud, extensions must never use Cloud's own configuration or
credentials to fill missing application settings. The operation fails instead.
This rule applies to every extension.

## PostgreSQL extension

The first database extension will provide generic PostgreSQL connectivity using
standard PostgreSQL protocols and drivers.

The extension will operate independently of the database hosting provider and
Loomspan Cloud.

Provider-specific behavior will be accommodated through standard connection
configuration wherever practical. Additional provider-specific extensions may be
introduced when capabilities or authentication requirements justify them. Shared
implementation components may be extracted as those needs emerge.

### Release and provider verification

V1 requires passing evidence from levels 1 and 2 for the same extension
artifact. Level 3 qualifies the Cloud deployment separately.

1. **Extensions** owns fast, deterministic pack tests and an independent
   consumer using the installed JAR. Exercise real Framework invocation,
   transforms and session resources with test doubles at the JDBC boundary.
   Routine builds and ticket acceptance require no database, Docker or Cloud
   installation.
2. **Loomspan Cloud Test Suite** owns live PostgreSQL verification. Run the
   installed pack with Framework and pgJDBC against a disposable PostgreSQL
   instance, independently of K3s and Cloud. Verify actual SQL effects, type
   and binary fidelity, limits, cancellation, connection cleanup, credential
   rotation and TLS certificate validation. Missing or skipped
   live verification blocks release. No hosted account is required.
3. **Deployed Cloud** scenarios in the same suite verify publication,
   application and credential isolation, allowed public connectivity, private
   destination denial and recovery through supported Cloud interfaces.
   Keep Cloud's backend database inaccessible to application skills.

Schedule Supabase verification as the first separate milestone immediately
after the core extension is complete. Test live connectivity and each connection
mode intended for support. Publish Supabase setup guidance in the extension
documentation only after successful verification. Limit provider compatibility
claims to the providers and connection modes actually verified.

### Extension identity

| Property | Value |
| --- | --- |
| Display name | Loomspan PostgreSQL |
| Module directory | `extensions/postgresql` |
| Maven coordinates | `ai.loomspan.extensions:loomspan-postgresql` |
| Initial version | `0.1.0-SNAPSHOT` |
| Java package | `ai.loomspan.extensions.postgresql` |
| Executor name | `postgresql` |
| Framework configuration key | `postgresql`, derived from the executor name |

### Integration dependencies

Build the PostgreSQL extension in `loomspan-extensions`, using Decisions as the
reference for Framework integration. Both the extension and the Cloud engine
need a Framework build with name-based executor configuration and optional
owner and consumer entries (Framework PR 41), same-namespace consumer
configuration (PR 34.1), and the session resource API and transform support
(PR 40 series). Verify the actual artifacts in the target
environment during implementation research.

Framework owns tests of its generic executor contracts. Inspect the resolved
dependency, supported APIs and existing test evidence, then compile against
that dependency. Pack tests exercise PostgreSQL behavior with controlled
inputs. Use the installed production executor for Framework integration.
Do not add a test-only executor or a separate compatibility probe. A
behavioral mismatch may first surface in the installed consumer. Resolve
it before qualification. Both V1 verification levels remain mandatory.

Cloud owns outbound network protections across extensions. The authoritative
policy is `ai/security/network-isolation.md` in the `loomspan-cloud` repository.
Keep deployment-specific destination restrictions out of
the PostgreSQL extension. Development can proceed independently. Verify the
Cloud boundary before exposing arbitrary destinations to untrusted users.

### Named connections

Read resource limits and permitted SSL modes only from the
[engine startup policy](#operator-configuration-lifecycle).
Read named connections and credentials only from `consumerExecutorConfig()`,
which selects the executing YAML skill's namespace. Read the connection name,
SQL and binary parameter declarations from `skillConfig()`.

Declare `@SkillExecutor(name = "postgresql")`. Framework uses the resolved
local executor name as one exact key under `loomspan.executor-config` in
each namespace. Installation and publication require no placeholder entry.
An omitted entry and an explicit empty map both yield an immutable empty map.
An explicitly null, scalar or list entry fails structural validation.

For example, an application in the `billing` namespace can configure its
own connection even if the shared executor's owner supplies no settings.

```yaml
loomspan:
  executor-config:
    billing:
      postgresql:
        connections:
          crm:
            host: db.example.com
            database: crm
            username: app
            password: { $var: CRM_PASSWORD }
```

For a same-namespace application, one entry supplies equivalent owner and
consumer views. Always select connections from the consumer view. Never merge maps or use
`executorConfig()` as a fallback. Missing connections or required credentials
fail before opening a connection.

Applications can define multiple named PostgreSQL connections in their executor
configuration. Each skill selects a connection by name in its configuration.
Cloud uses its existing application configuration and variable management for
these connections. No separate connection management system is needed.

Each named connection uses individual properties. V1 accepts the following
fields and leaves JDBC URL construction to the extension.

| Property | Required | Default |
| --- | --- | --- |
| `host` | Yes | — |
| `port` | No | `5432` |
| `database` | Yes | — |
| `username` | Yes | — |
| `password` | Yes | — |
| `ssl_mode` | No | `verify-full` |
| `ssl_ca_certificate` | No | No additional CA |

Use Framework variable references such as `{ $var: CRM_PASSWORD }` for
credentials. V1 does not accept connection strings or arbitrary driver options.

### Transport security

V1 supports only `verify-full` and `disable`. The default connection mode
and the only mode permitted by default is `verify-full`. It requires encryption,
certificate chain validation and hostname verification. Certificate validation
failures fail the connection without a downgrade.

For local development and isolated tests, an unencrypted connection requires
both explicit operator permission for `disable` in the engine startup
policy and `ssl_mode: disable` on the named connection. Omitting
`ssl_mode` always selects `verify-full`. Reject unsupported or prohibited
modes before connecting.

V1 uses the configured Java trust store by default. Applications can supply an
additional PEM-encoded CA certificate for a single named connection. Trust stays
local to that connection. The extension accepts certificate contents, never a
filesystem path, and leaves the engine's global trust store unchanged.

In Cloud, paste the complete multiline PEM, including its BEGIN and END lines,
into an application variable such as `CRM_CA_CERTIFICATE`. Reference it in the
connection as `ssl_ca_certificate: { $var: CRM_CA_CERTIFICATE }`. Changes take
effect on the next successful publication.

### Parameterized SQL and JSONB

Application authors can ask an AI companion to design the database and skills
together or generate skills for an existing schema. They choose the tables,
relationships, and constraints. Skills can use relational columns, JSONB
documents, or both in the same query.

The application author defines the SQL statement in the skill configuration
and declares the skill's input schema. Runtime inputs cannot supply SQL text,
table names, or other SQL fragments.

JSONB support preserves structured values across the skill boundary. A skill
can accept an object or array as a JSONB parameter and return JSONB results as
structured values without requiring the caller to encode or parse JSON strings.

Separate extensions will handle file and object storage, such as Amazon S3.

### SQL parameter binding

As with the Decisions extension, Framework validates business input and applies
any JSLT `input_transform` before passing the resulting object to the executor.
Authors can omit the transform when the input already has the expected shape.

Named SQL parameters match top-level executor input properties directly. For
example, `:customerId` takes its value from `customerId`. The PostgreSQL executor
binds values through prepared statements and handles PostgreSQL type conversion,
including JSONB.

Apply these rules to the executor input after any `input_transform`:

- Bind each referenced property with a non-null value to its named SQL parameter.
- Bind an explicitly supplied null as SQL `NULL`.
- If any referenced property is missing, fail the skill before executing SQL.
- Ignore input properties the SQL statement does not reference.

Bind each JSON object or array, including an empty array, as a single JSONB
value. V1 does not expand arrays into lists of placeholders or bind them as
native PostgreSQL arrays. Authors can use PostgreSQL functions to work with
individual elements. For example, given `{"customerIds":[103,205,307]}`:

```sql
SELECT id, name, state
FROM customers
WHERE id IN (
  SELECT value::integer
  FROM jsonb_array_elements_text(:customerIds)
)
```

#### Scalar parameter types

Configure pgJDBC with `stringtype=unspecified` and bind strings with
`setString`. PostgreSQL infers the type from the SQL context. The extension
does not inspect string contents or implement its own type inference.
Authors can use explicit SQL casts to select a type or resolve ambiguity,
for example `:customerId::uuid IS NULL`.

Bind booleans and numbers using their corresponding JDBC types, preserving
the precision available in the executor input. The initial extension
introduces no separate mapping language or general parameter type declarations.

#### Binary input parameters

Bind a `SkillResource` directly as binary data through JDBC `setBinaryStream`.
Without an `input_transform`, Framework resolves inputs marked with
`x-loomspan-resource: true` into handles automatically. An `output_transform`
alone does not change this behavior. No `binary_parameters` entry is required
for a handle.

Input JSLT receives verified references for marked resource fields and can
rename or duplicate them. Its result reaches the executor as JSON. List the
final SQL parameter names in `config.binary_parameters` to resolve strings as
binary inputs. In this example only `content` supplies bytes.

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
  sql: |
    INSERT INTO documents (content, caption)
    VALUES (:content, :caption)
```

For each listed non-null parameter, call `invocation.resources().resolve(value)`.
Framework accepts a live handle or a valid reference in the current session.
Fail before SQL execution if resolution fails. Unlisted strings retain ordinary
string binding even when they begin with `ref://`. Missing parameters still
fail and explicit nulls bind as SQL `NULL`.

#### Named parameter syntax

Authored SQL accepts only named parameters. After the `:`, a name starts with
a letter or underscore and continues with letters, digits or underscores.
Match top-level executor input keys exactly, including case. Bind the same
value at every occurrence of a repeated name. Use `input_transform` to extract
nested properties. Parameter names do not support property paths.

Recognize parameters only outside string literals, quoted identifiers,
dollar-quoted text (including tagged delimiters), line comments and block
comments. Preserve PostgreSQL casts in both `:customerId::uuid` and
`CAST(:customerId AS uuid)`. Each expression binds only `customerId`.

Write PostgreSQL operators directly, including `?`, `?|`, `?&` and `@?`.
For example, `WHERE attributes ? :key` binds only `key`. Authors use native
SQL spelling throughout. There is no JDBC escape syntax in skill SQL.

Only named parameters generate JDBC placeholders. Outside the quoted regions
and comments above, escape every authored `?` as `??` for pgJDBC. Keep those
escapes separate from generated placeholders, including when tokens touch.
The example prepares as `WHERE attributes ?? ?`. Do not classify operators,
infer positional intent or treat an authored `??` as pre-escaped input.

Reject PostgreSQL positional parameter tokens such as `$1` before submission
because they could refer to driver-generated bindings. An authored `?` never
binds input. PostgreSQL determines whether the expression is valid. For
example, `WHERE id = ?` reaches PostgreSQL and fails as invalid SQL through
the usual database failure path.

Evaluate existing libraries against these requirements before implementing
a custom SQL scanner.

### SQL execution results

Statements that produce a result set, including writes with `RETURNING`, return
a JSON object containing a `rows` array. Each row is an object keyed by the
returned column labels, including aliases. A single row stays in the array.
An empty result is a successful response with `{"rows": []}`. The initial
result omits `rowCount` because callers can use the array length.

Check result metadata for duplicate column labels before reading any rows,
even when the result set is empty. Compare the labels returned by the driver
exactly, including case and any SQL aliases. If a label repeats, fail the skill
and report the label and its one-based column positions. Recommend unique SQL
aliases in the diagnostic. Never rename or discard columns automatically.

Data modification statements without a result set return an object containing
`affectedRows`, including when zero rows changed.

Authors use Framework's `output_transform` to shape the business result and
`output_schema` to validate it.

#### Result serialization

The extension owns JSON serialization settings for both `rows` and
`affectedRows`. Serialize once into bounded UTF-8 output as JDBC values are
processed. Finish the entire JSON document and check the final bytes before
returning its exact text as a Java `String`. Framework preserves that text
without quoting it. Application mapper settings cannot change the executor's
representation or its measured size.

Charge the actual bytes emitted by the serializer and the bytes streamed
into newly created resources against [one combined budget](#operator-controlled-resource-limits).
This keeps escaping, numeric formatting and structural bytes consistent with
the returned text. Avoid a complete intermediate result tree, a separate
size estimator or a second serialization pass. The completed JSON still
occupies memory and only a complete successful result reaches Framework.

#### JSON and JSONB results

Return PostgreSQL `JSON` and `JSONB` columns as native JSON values. Preserve
objects, arrays, strings, numbers and booleans. Both SQL `NULL` and JSON
`null` return JSON null. Structured output does not guarantee preservation
of formatting or duplicate object keys. Cast a column to `text` to retrieve
its stored textual representation.

Input binding remains unchanged. Objects and arrays bind as JSONB parameters.

#### Default result mapping

For a PostgreSQL type without an explicit result mapping, return the driver's
textual representation as a JSON string. Preserve the text without interpreting
its contents. SQL `NULL` remains JSON null. If the driver cannot supply text
for a non-null value, fail the skill explicitly. A conversion failure for an
explicitly mapped type also fails the skill.

Authors can use SQL expressions or casts to choose another representation.
Adding a dedicated mapping later can break callers that expect a string.

#### Boolean and text results

Return PostgreSQL `BOOLEAN` values as JSON booleans and `CHAR`, `VARCHAR`
and `TEXT` values as JSON strings. Preserve the text returned by the driver,
including whitespace and empty strings. Never infer another type from text
such as `"00123"` or `"false"`. Preserve SQL `NULL` as JSON null. Apply
these rules to native array elements as well.

#### Numeric results

- Return numeric columns as JSON numbers by default.
- Preserve each value and its available precision during serialization. Use
  `BigDecimal` for `NUMERIC` and `DECIMAL` without converting through `double`.
- Authors can cast a column to text, for example `customer_id::text AS customer_id`,
  when a caller needs a string to avoid precision loss.

#### Date and time results

Return date and time values as ISO 8601 strings. Preserve fractional seconds
when present, including microseconds. Keep the stored offset for `TIMETZ` and
normalize `TIMESTAMPTZ` to UTC. Leave `TIME` and `TIMESTAMP` without a time zone.

| PostgreSQL type | Example JSON value |
| --- | --- |
| `DATE` | `"2026-12-19"` |
| `TIME` | `"14:30:00"` |
| `TIMETZ` | `"14:30:00-08:00"` |
| `TIMESTAMP` | `"2026-12-19T14:30:00"` |
| `TIMESTAMPTZ` | `"2026-12-19T22:30:00.123456Z"` |

#### UUID results

Return PostgreSQL `UUID` values as lowercase, hyphenated JSON strings, such as
`"550e8400-e29b-41d4-a716-446655440000"`. Preserve SQL `NULL` as JSON null.
Another skill can pass the string directly as a parameter using the existing
string type inference rules. No UUID-specific configuration or transformation
is required.

#### PostgreSQL array results

Automatically return native PostgreSQL arrays as JSON arrays. Apply the
existing result conversion rules to each element. Preserve element order,
null elements and multidimensional nesting. Omit PostgreSQL subscript bounds
because JSON arrays cannot represent them.

Return an empty array as `[]` and a SQL `NULL` array as JSON null. Native
arrays and arrays in `JSON` or `JSONB` columns all produce JSON arrays on
output. Passing any of these arrays to another skill binds it as a single
JSONB value.

#### Binary results

For each non-null `BYTEA` value, stream the JDBC column into a Framework
resource through `invocation.resources().create(...)`. Close the source stream
and put the generated `reference()` string in the JSON row under the column
label. This lets downstream skills use the bytes without embedding them in JSON.
Preserve SQL `NULL` as JSON null. An empty `BYTEA` produces a valid zero-byte
resource with its own reference.

Authors who need inline text can select `encode(content, 'base64') AS content`
or `encode(content, 'hex') AS content`. Those expressions return ordinary text.
The extension provides no binary encoding settings.

### Example PostgreSQL skills

Both skills use the application's named `crm` connection. These examples assume
a `customers` table with a generated integer `id` and a JSONB `attributes` column.

#### Create a customer

The input transform extracts the state from a nested address and passes the
attributes object intact. For a database result of `{"rows":[{"id":103}]}`,
the output transform publishes `{"customerId":103}`.

```yaml
name: create-customer
description: Create a new customer
executor: postgresql

input_schema:
  type: object
  properties:
    customer:
      type: object
  required: [customer]

input_transform:
  language: jslt
  expression: |
    {
      "name": .customer.name,
      "state": .customer.address.state,
      "attributes": .customer.attributes
    }

config:
  connection: crm
  sql: |
    INSERT INTO customers (name, state, attributes)
    VALUES (:name, :state, :attributes)
    RETURNING id

output_transform:
  language: jslt
  expression: |
    {
      "customerId": .rows[0].id
    }

output_schema:
  type: object
  properties:
    customerId:
      type: integer
  required: [customerId]
```

#### Find customers

The caller's properties already match the SQL parameters. The output transform
returns the matching customers as an array, including `[]` when none match.

```yaml
name: find-customers
description: Find active customers in a particular state.
executor: postgresql

input_schema:
  type: object
  properties:
    state:
      type: string
    minimumRevenue:
      type: number
  required: [state, minimumRevenue]

config:
  connection: crm
  sql: |
    SELECT id, name, annual_revenue, attributes
    FROM customers
    WHERE state = :state
      AND annual_revenue >= :minimumRevenue
      AND active = true
    ORDER BY annual_revenue DESC

output_transform:
  language: jslt
  expression: .rows
```

### SQL execution and transactions

Each PostgreSQL skill invocation executes a single SQL statement against a single
named connection. PostgreSQL manages statement-level transaction semantics.
Keep JDBC autocommit enabled. Retrieval does not introduce a transaction
around the statement. A write with `RETURNING` may have committed even if
retrieval or result processing fails. Never retry or compensate automatically.

Reject explicit top-level transaction-control statements before sending SQL
to PostgreSQL. This includes commands that start or end a transaction, manage
savepoints or control prepared transactions. Report the unsupported command
and explain that each invocation opens a separate JDBC connection.

The extension has no general statement allowlist. PostgreSQL permissions
govern which operations the connection may perform, including schema changes
and administrative commands.

Application authors may use PostgreSQL functions, common table expressions, and
other native database capabilities to implement atomic operations involving
multiple changes.

The initial extension will not provide multi-statement execution configuration
or transaction coordination across skill invocations. Reconsider these capabilities
when demonstrated application requirements justify their complexity.

Database commits are independent of subsequent Framework output processing and
downstream workflow execution. A failure in either step does not roll back a
committed write.

### Error handling and retries

The PostgreSQL extension uses Framework's existing executor failure and
diagnostic mechanisms. Configuration errors, parameter binding failures,
database errors, and execution timeouts fail the skill. Successful statements
that return no rows or affect zero rows remain successful.

Framework already provides both mechanisms through its executor API. The
extension calls `invocation.diagnostics().error(message)` to record useful
database details, including the SQLSTATE code when available. Recording a
diagnostic alone leaves the execution outcome unchanged. The executor propagates
the exception so Framework handles the failed skill through its usual path.

This design decision is settled. All PostgreSQL-specific error handling belongs
in the extension. The work requires no new Framework error handling, exception
types, or diagnostic APIs.

The extension does not automatically retry SQL execution. A database change
may have committed before a failure became observable. Application authors
design retry-safe operations where needed.

### Operator configuration lifecycle

The PostgreSQL pack binds `loomspan-extensions.postgresql` using Spring Boot
`@ConfigurationProperties`. Validate the complete policy at engine startup.
Unknown properties under this prefix and invalid values fail startup. Inject
one immutable policy bean per engine. The prefix is separate from Framework's
strict `loomspan` settings and contains no application connections or credentials.

Changing resource limits, timeouts or permitted SSL modes requires an engine
restart. No invocation or namespace publication selects, refreshes or compares
policies. Startup, validation, publication and restoration must make zero
application database connection attempts.

Applications can still publish changes to named connections, credentials and
CA certificates without restarting the engine. This also applies when the
application and executor share a namespace. Only the operator settings are
fixed. A single policy keeps aggregate limits consistent while old and new
application generations overlap.

### Operator-controlled resource limits

Only the engine operator can configure PostgreSQL resource limits in V1.
Applications and skills cannot raise or lower them. Authors can use SQL
`LIMIT` to request a subset of rows. Reaching that SQL limit is a successful
query, while exceeding the operator's row limit fails the skill. Earlier
Framework deadlines still apply.

No explicit resource settings are required. Use these defaults for omitted
settings in every deployment. Cloud overrides belong in the Java engine's
trusted Spring Boot startup configuration. Keep Cloud's backend database
settings and reloadable quotas separate. Zero never means unlimited.

| Operator setting | Default |
| --- | --- |
| Maximum concurrent PostgreSQL operations per engine | 20 |
| Maximum concurrent PostgreSQL operations per application | 5 |
| Resource acquisition timeout | 5 seconds |
| Query timeout | 30 seconds |
| Maximum returned rows per invocation | 10,000 |
| Maximum combined result size per invocation | 10 MiB (10,485,760 bytes) |
| Permitted SSL modes | `verify-full` only |

The PostgreSQL extension enforces operator-configured limits on query duration,
returned rows, and combined result size for each invocation.

Count each row in the SQL result set before `output_transform`, including
rows returned by writes with `RETURNING`. A write without a result set
returns only `affectedRows`. Its value does not count toward the row limit.
The separate row limit bounds per-row processing even when many small rows
fit within the byte limit.

Count the UTF-8 bytes of the complete JSON executor result before Framework
applies `output_transform`. Include column labels, JSON syntax and resource
references. Add the bytes streamed into each binary resource the invocation
creates. Framework's session resource limits apply independently.

Enforce both limits incrementally as the extension consumes JDBC rows and
streams binary data. Equality passes each check. On overflow, stop consuming
the result, close owned resources and fail explicitly without returning
partial data. Never collect the entire result just to measure it.

#### JDBC retrieval limits

Apply finite JDBC row and driver buffer limits before execution. Allow the
extension to detect one excess row so a driver cutoff cannot turn overflow
into a successful truncated result. Derive the pgJDBC buffer allowance
internally from the operator's combined result limit. V1 exposes no additional
retrieval settings.

Driver bytes and final result bytes can differ substantially. For example,
binary data may travel as hex and structured JSON may lose whitespace.
The driver can reject a result that would fit the final budget. Report a
driver limit failure distinctly from row, combined byte and session limits
when the cause is available. Authors can request fewer rows or smaller values.

pgJDBC may buffer rows or decode a complete value before exposing a JDBC
stream. The limits do not guarantee a JVM heap ceiling or end-to-end
streaming. Use ordinary JDBC retrieval without requiring cursors, rewriting
SQL for limits or introducing a custom streaming protocol. Cursor fetching
would require transaction management and still could not bound a single
decoded value.

### Connection lifecycle

Each invocation opens one fresh pgJDBC connection for its statement using the
named connection captured in `consumerExecutorConfig()`. Close the result set,
statement and connection on every exit, including failures during binding,
streaming or cancellation. Skills cannot depend on session state carrying
across calls.

V1 uses no connection pool. Each call pays for connection setup, TLS and
authentication. The cost is most visible when a workflow makes several
sequential calls to a distant database. Closing each connection eliminates
idle sessions, cross-pool capacity accounting, session resets, housekeeping
and generation retirement listeners.

Retained work uses its captured settings even when it first connects after
credential rotation or removal. A fresh invocation receives the latest
successfully published settings. Failed publication leaves the serving
settings unchanged. A separate owner publication cannot change application
credentials. Publication has no effect on concurrency accounting.

### Resource availability and contention

The pack enforces two limits per engine. Every PostgreSQL operation counts
against the engine total and one application total. The application key is
the full namespace of the executing YAML skill, taken from Framework's
qualified `SkillExecutorInvocation.skillName()`. For example, `billing:lookup`
and `billing:report` share the `billing` allowance even when called by a
support workflow through a shared executor.

All skills, named connections and publications of an application share one
allowance. If five operations are running when an application republishes,
its next operation must wait for a slot under the default policy. The full
namespace stays stable across publications and works in standalone Framework
and Cloud. Each namespace has an independent allowance, even when one owner
controls several applications. V1 provides no per-owner quota. Never use
a generation ID, a Cloud naming convention or an application-supplied key
to group operations.

The engine default of 20 balances queueing against the cost of simultaneous
connection setup and result processing. In a local pgJDBC experiment with
20 ms of simulated round-trip latency, ten six-second queries occupied all
ten slots. All 40 short requests timed out waiting five seconds. With 20
slots all 40 completed. This experiment tested engine contention only.
The application default of five caps one namespace at a quarter of the
default engine capacity. Operators should size both limits for their workloads.

Require both limits to allow admission before connecting. Work waiting
for application capacity must leave engine capacity available to other
applications. Hold both slots until physical work and cleanup finish.
A caller timeout alone cannot release capacity. Account for driver
cancellation traffic separately when verifying server connection counts.

Defer advanced scheduling, resource reservations, and prioritization until
application requirements justify them.

### Database operation lifecycle

One pack-local lifecycle coordinates each database operation from admission
through physical cleanup. It owns both capacity slots once granted, the two
operator budgets and physical JDBC cancellation. Framework remains the
authority for invocation cancellation and deadlines. Observe the live
`isCancelled()` and `remainingTime()` throughout the operation, including
binding and streaming. Changing phases never extends a Framework deadline.

- The acquisition budget covers waiting and connecting together. Expiry or
  cancellation ends the caller's wait. Release a late grant and close a late
  connection without starting SQL.
- The separate query budget covers execution, retrieval and result processing.
  Fetching another row or opening a stream never restarts it. An earlier
  Framework deadline or cancellation takes precedence in either phase.

Stop new work and coordinate cancellation of blocked JDBC calls on timeout
or cancellation. Each component closes the resources it owns on every exit.
Only the operation releases capacity, exactly once after physical work and
cleanup finish, even if the caller has already returned. Separate stage
monitors could release capacity while a connection or stream is still active.
Report failures through the existing exception and diagnostic path. Never
replay SQL.
