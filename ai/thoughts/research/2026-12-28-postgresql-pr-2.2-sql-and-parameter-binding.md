---
date: 2026-12-28T23:46:59-08:00
researcher: Codex (GPT-6)
git_commit: ae7018557930e2842b8961826a871272c709433e
branch: codex/scaffold-extensions
repository: loomspan-extensions
topic: PostgreSQL authored statement boundaries and JDBC binding
tags: [research, codebase, postgresql, pgjdbc, executor-input]
status: complete
last_updated: 2026-12-28
last_updated_by: Codex (GPT-6)
---

# PostgreSQL statement and binding research

## Research question and summary

What does the [binding ticket](../tickets/postgresql-pr-2.2-sql-and-parameter-binding.md)
build on, and which required syntax do local parsers handle? The working tree
includes in-progress connection settings and test doubles. There is no pack
SQL preparation, binding, executor registration, result serialization, SQL
trace format or installed PostgreSQL skill consumer yet. Neither library
examined implements the entire authored language.

## Detailed findings and code references

Under `extensions/postgresql`, `pom.xml:14–51` selects Java 21, Boot
4.2.0-RC2, Framework beta.11-SNAPSHOT, pgJDBC and Boot test support.
The cached Boot BOM selects pgJDBC 42.7.14. Spring JDBC is not a declared
dependency. Under `src/{main,test}/java/ai/loomspan/extensions/postgresql/`:

- `PostgresqlAutoConfiguration.java:6–8` enables policy binding. No SQL
  bean, replacement condition, public SQL constructor or interface exists.
  The public `ConnectionSslFactory.java:22` is driver infrastructure.
- `ConnectionSettings.java:30–55` selects the leaf's connection, validates
  the selected consumer entry against fixed fields and sets
  `stringtype=unspecified`. Properties are cloned. `DriverSettingsTest.java:14–39`
  inspects the parsed setting. There is no author-provided driver options map.
- `Fixtures.java:30–37` mocks the four invocation maps.
  `ControlledJdbcTest.java:38–77` uses a local mock driver and fresh mock
  connections, tracking attempts and close counts. It has no statement
  observation yet. This research did not run the concurrent baseline build.

### Library evaluation

JDK 25 JShell called cached pgJDBC 42.7.14
`org.postgresql.core.Parser.parseJdbcSql(sql,true,true,true,false,true)`.
The arguments include standard-conforming strings, parameter handling and
statement splitting. Observations concern this parser call only.

| Input after SELECT | Native query fragment | Bind count |
| --- | --- | --- |
| `:doc?:key` | `:doc$1:key` | 1 |
| `????` | `??` | 0 |
| `???` | `?$1` | 1 |
| `? ?? ?` | `$1 ? $2` | 2 |
| `? ??\| ?` | `$1 ?\| $2` | 2 |
| `?::jsonb @?? ?` | `$1::jsonb @? $2` | 2 |
| `$tag$:fake?$tag$, ?` | `$tag$:fake?$tag$, $1` | 1 |
| `/* /* inner */ ? */ ?` | `/* /* inner */ ? */ $1` | 1 |

The driver consumes doubled marks from the left. Adjacent bind and escape
tokens therefore have order-sensitive spelling. The driver split
`select $1;commit` into two queries, both with zero generated binds.
It did not reject either the positional token or the transaction command.
Bytecode inspection of `PgPreparedStatement` shows a string type choice
based on `getStringVarcharFlag()`, a BigDecimal branch in `setObject` and
PGobject dispatch to `setPGobject`, which reads the object's type name.

Separately, cached Spring JDBC **7.0.8** (Boot manages 7.1.0-RC2, absent
from the local Spring JDBC cache) was exercised with
`NamedParameterUtils.substituteNamedParameters` and a
`MapSqlParameterSource` containing `items = List.of(2,3)`.
These results are specific to the examined version.

| Authored fragment after SELECT | Substitution |
| --- | --- |
| `:id::uuid` | `?::uuid` |
| `:doc?:key` | `??` |
| `$tag$:fake$tag$, :real` | `$tag$?, ?` |
| `/* /* inner */ :fake */ :real` | `/* /* inner */ ? */ ?` |
| `:a.b` | `?` |
| `:items` | `?, ?` |
| `$1;commit` | unchanged |

## Architecture and authoring evidence

Sibling Framework `36caa7b`, paths relative to `src/{main,test}/java/ai/loomspan/`:

- `internal/core/ExecutionCoordinator.java:177–200` records resolved mission
  input, then passes the executor input and three independent configuration
  maps to the registered method. It closes diagnostics in a finally block.
  `internal/skill/YamlSkillDefinition.java:23–40` returns the resolved input
  directly or applies compiled JSLT and reports transform failure separately.
- `api/extensions/v1/SkillExecutorInvocation.java:30–69` has a private
  constructor and supplies copied maps through the supported v1 API.
  The internal production classes above describe behavior only.
  `integration/ExecutorInputTransformIntegrationTest.java:214–232` checks
  pre-entry rejection and transformed input distinct from configuration.
- Drift classification **aligned** for the sibling beta.11
  `agent-skills/loomspan-docs/references/skill-authoring/executor-skills.md:37–82`
  on configuration ownership and final input handoff. SQL syntax, failure
  messages and JSONB are PostgreSQL authoring concerns. No Framework
  manifest grammar or Console protocol changes are part of this ticket.

## Historical context and related research

The [baseline research](2026-12-28-postgresql-pr-2.1-pack-configuration-and-tls.md)
predates the working-tree pack. The [design](../future/data-extension.md#sql-parameter-binding)
distinguishes exact top-level presence from null, binds every occurrence
in order and keeps objects and arrays whole. Its
[transaction rules](../future/data-extension.md#sql-execution-and-transactions)
require one statement and command-specific transaction rejection explaining
separate connections. PostgreSQL retains authorization and expression checks.

## Open questions

Planning owns lexical handling, bind and escape separation, concrete numeric
setters, JSON serialization and statement cleanup with a supplied connection.
[PG3](../phases/postgresql-implementation-roadmap.md#pg3--authored-sql-and-parameter-binding)
uses supplied direct and transformed shapes. Binary handles and actual
transform execution belong to later integration. Local parser observations
cannot establish server string settings, contextual typing, casts, JSONB
operator results, repeated binding, syntax failure for `WHERE id = ?` or
absence of rejected SQL effects. Those remain live-suite evidence.
