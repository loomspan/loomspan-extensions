# PR 2.2 — PostgreSQL: Prepare one authored statement and bind named inputs

## Outcome

A skill author can write PostgreSQL using named parameters. Application SQL
controls the statement and runtime inputs supply only prepared values, even
when the input resembles SQL.

## Requirements

- Enforce [statement boundaries](../future/data-extension.md#sql-execution-and-transactions)
  on the SQL from `skillConfig()`. Allow one statement and reject explicit
  top-level transaction control. Separate invocations cannot depend on using
  the same pooled connection. Leave database authorization to PostgreSQL.
- Preserve PostgreSQL syntax under the [named parameter rules](../future/data-extension.md#named-parameter-syntax).
  Evaluate existing libraries against these cases before building a scanner.
- Bind the final [executor input](../future/data-extension.md#sql-parameter-binding)
  using JDBC. Framework owns validation and input transforms. Preserve scalar
  precision and structured values without guessing types from string contents.

## Acceptance criteria

- [ ] Controlled JDBC observations show the prepared SQL, ordered parameters,
  types and values for direct and transformed inputs. Repeated names bind at
  every position. Names match exact top-level keys, including case. Extra
  properties have no effect. Missing properties fail before execution and
  explicit nulls bind SQL NULL. Property paths cannot select nested values.
- [ ] Strings use `setString` with `stringtype=unspecified`. Boolean and
  numeric values retain their types and available precision. Each object
  or array, including an empty array, binds as one JSONB value. SQL-like text
  stays data and cannot change identifiers, operators or statement count.
- [ ] Literals, quoted identifiers, dollar-quoted bodies with and without tags,
  line and block comments preserve embedded punctuation. Both cast forms and
  JSONB `?`, `?|` and `?&` retain their meaning when prepared for pgJDBC.
  Record the library evaluation and any driver assumptions for live checks.
- [ ] Positional `$1` and JDBC `?` placeholders, multiple statements and
  explicit transaction commands produce zero executions, including when
  preceded by comments. Diagnostics identify rejected transaction commands
  and explain the connection lifetime. A valid single statement containing
  quoted semicolons, a CTE, a function call or authorized DDL passes the
  statement boundary without a general command allowlist.
- [ ] Reject top-level transaction control before any SQL reaches PostgreSQL,
  including transaction start/end, savepoints and prepared transaction
  control. Preserve transaction-like text inside quoted bodies. PostgreSQL
  owns statement atomicity. No cross-invocation transaction state is added.

## Context

GitHub PR 2, ticket 2 of 5. [PG3](../phases/postgresql-implementation-roadmap.md#pg3--authored-sql-and-parameter-binding)
uses the [PR 2.1 baseline](postgresql-pr-2.1-pack-configuration-and-tls.md).
Apply the [scalar binding rules](../future/data-extension.md#scalar-parameter-types)
to the actual driver configuration from PR 2.1. The extension owns
`stringtype=unspecified`. It does not expose arbitrary driver options,
parameter type declarations, array expansion or native array input binding.
Keep binding usable with a supplied JDBC connection. PR 2.4 adds binary
values and PR 2.5 integrates execution. Carry operator escaping, casts,
JSONB, repeated binds and absence of rejected SQL effects into live checks.

Use deterministic Extensions checks with test-only JDBC doubles. No database,
Docker, Cloud installation or external credentials are needed for local
acceptance. The separate Cloud Test Suite owns [live verification](../future/data-extension.md#release-and-provider-verification)
of the same candidate before V1 release. Keep changes in this repository.

## Execution profile

- **Recommended:** Full 6-Step Pipeline
- **Confidence:** high
- **Rationale:** SQL boundaries and type binding determine which statements reach the database and how user values are interpreted.
- **Reassessment triggers:** Parser limitations or incompatible driver behavior would change supported SQL syntax.

## Pipeline notes

- Read the linked design sections as settled requirements and the roadmap
  as the verification plan. Choose implementation details within those bounds.
  Revisit a decision only if new evidence exposes a material conflict. Record
  the evidence and affected guarantee, then continue independent work.
- Stay on the PR 2 branch. A checkpoint may temporarily break a dependent
  build or test. Carry the exact failure into the owning follow-up without
  disabling checks. PR 2.5 must close every local deferral before sign-off.
- Prefer clean pre-release breaking changes within scope. Update affected
  callers, tests, fixtures and examples directly. Omit shims, aliases and
  migration paths. Document current behavior without design history or
  ticket sequencing.
- Local commits need no sync. Follow the [checkpoint rules](../phases/postgresql-implementation-roadmap.md#local-checkpoints).
  Record deferred checks, causes, follow-up owners and required reruns.
  Keep failures visible and close all deferrals before release.
