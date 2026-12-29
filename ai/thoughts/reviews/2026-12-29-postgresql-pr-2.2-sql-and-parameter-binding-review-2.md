## Code Review Findings

### [P2] Reject qualified SET transaction commands

- **Location** — `extensions/postgresql/src/main/java/ai/loomspan/extensions/postgresql/PostgresqlSql.java:9-13`
- **Evidence** — The initial command list missed four combinations of the optional LOCAL and SESSION qualifiers and the two transaction forms in the [PostgreSQL grammar](https://github.com/postgres/postgres/blob/REL_17_STABLE/src/backend/parser/gram.y#L1527-L1569).
- **Trigger** — For example, `SET LOCAL TRANSACTION READ ONLY`.
- **Impact** — Preparation proceeded without the required local failure or separate-connection explanation.
- **Recommendation** — Include the qualified forms in the existing bounded prefix check.

### [P2] Distinguish ordinary statement and setting names

- **Location** — `extensions/postgresql/src/main/java/ai/loomspan/extensions/postgresql/PostgresqlSql.java:112-124`
- **Evidence** — Prefix matching alone treated every occurrence of TRANSACTION after PREPARE or SET as control syntax. PostgreSQL accepts [unreserved transaction](https://github.com/postgres/postgres/blob/REL_17_STABLE/src/include/parser/kwlist.h#L453) as a [prepared statement name](https://github.com/postgres/postgres/blob/REL_17_STABLE/src/backend/parser/gram.y#L11263-L11276).
- **Trigger** — `PREPARE transaction AS SELECT 1`, a typed version, or `SET transaction.audit = 'yes'`.
- **Impact** — Valid ordinary commands failed locally.
- **Recommendation** — Keep the first relevant punctuation and distinguish AS, type lists and dotted setting names.

## Findings Resolved in This Context

Both P2 findings fixed in PostgresqlSql. Added controlled rejection cases and positive parser checks. Rechecked quoted transaction IDs, command matching across comments, ordinary statements, binding, caller ownership and docs. No remaining actionable findings.

## Open Questions and Assumptions

None. Reviewed working tree against cc5d06d on codex/scaffold-extensions, with no staged changes. Scope includes the pack POM and README plus the two new production and two test files. Excluded unrelated lifecycle planning.

## Verification Results

- PASS — `mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlSqlTest#adjacentOperatorPreservesBindOrder" test`
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlSqlTest" test` (21 before fixes)
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlStatementTest,DriverSettingsTest" test` (28 before fixes)
- PASS — `mvn -B -o validate`
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml validate`
- FAIL then PASS — `mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlSqlTest,PostgresqlStatementTest,DriverSettingsTest" test` (four missed rejections and two rejected PREPARE cases before fixes, 58 passing after fixes and added SET coverage)
- PASS — `git diff --check`
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml clean verify` (82 before fixes, 91 after, zero skips)

## Requirements and Plan Conformance

- Criteria 1–2. PostgresqlStatement checks exact presence before preparation. PostgresqlStatementTest observes repeated positions, null, conflicting configuration, unchanged SQL with varied input, precision and JSONB values. DriverSettingsTest covers string type. Failure tests preserve SQLSTATE and caller cleanup.
- Criteria 3–4. PostgresqlSqlTest uses the driver parser for literals, nested comments, casts, string modes and native operators including adjacent and doubled question marks. The binding tests verify zero setters for a bare question mark. Research records Spring and driver limitations.
- Criteria 5–6. Controlled JDBC checks reject multiple statements, positional binds and transaction commands before prepare. Parser checks admit CTE writes, DDL, functions, calls and ordinary PREPARE and SET.
- No partial or missing local criteria. Extra grammar cases remain lexical and within the approved contract. Package-private helpers use only Framework v1 accessors. No shims, public APIs, registration, startup, credential, logging, result or Console changes.

## Skill-Authoring Documentation Impact

Affected and **aligned**. `extensions/postgresql/README.md` gives a preparation fragment verified by bindsFinalInput. Framework 36caa7b `agent-skills/loomspan-docs/references/skill-authoring/` index, source-verification and executor-skills agree with ExecutionCoordinator and ExecutorInputTransformIntegrationTest on separate leaf configuration and final input. Coverage table current. LLM-first usability passes.

## Residual Risks and Optional Developer Checks

PG6 owns installed invocation, transforms and error propagation. PG8 owns live server behavior for casts, JSONB, operators, repeated binds, syntax errors and rejected SQL effects. No optional developer checks.

## Disposition

**Candidate clean, fresh review required.**
