## Code Review Findings

### [P2] Separate generated bind positions from preceding SQL words

- **Location:** `extensions/postgresql/src/main/java/ai/loomspan/extensions/postgresql/PostgresqlSql.java:90–95`
- **Evidence:** The scanner inserted a leading space only after a question mark. The new regression observed `SELECT? LIMIT?` at JDBC. pgJDBC substitutes numbered dollar tokens and PostgreSQL allows dollar signs within identifiers.
- **Trigger:** A name touches the preceding keyword, as in `SELECT:value LIMIT:count`.
- **Impact:** The resulting words `SELECT$1` and `LIMIT$2` lose the intended keyword and parameter boundaries. The statement fails despite two supplied values.
- **Recommendation:** Separate the bind from a preceding identifier character as well as a question mark.

## Findings Resolved in This Context

- P2 fixed in the scanner. `keywordAndParameterRemainSeparateTokens` now checks the JDBC text, order, query count, bind offsets and driver output `SELECT $1 LIMIT $2`. The lexical fix requires no keyword list. A second inspection of the scanner, binding, tests, dependencies and authoring contract found no further actionable issues.

## Open Questions and Assumptions

None. Review compares the unstaged README and POM and four new production and test files against `cc5d06d` on `codex/scaffold-extensions`. No staged changes. The separate connection-lifecycle planning work is unrelated.

## Verification Results

- FAIL before correction — `mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlSqlTest#keywordAndParameterRemainSeparateTokens" test` observed missing separators.
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlSqlTest#adjacentOperatorPreservesBindOrder" test`
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlSqlTest" test`
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlStatementTest,DriverSettingsTest" test`
- PASS — `mvn -B -o validate`
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml validate`
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml clean verify`
- PASS — `git diff --check`

Final clean verification ran 82 tests with zero skips, errors or failures.

## Requirements and Plan Conformance

- **1–2.** `PostgresqlStatementTest` exercises final input shapes, exact top-level presence, missing and null cases, repeated positions, invocation map separation and unchanged SQL under SQL-like input. Ordered setter checks cover numeric precision, strings and booleans. Captured JSONB values round-trip nested values and empty collections. `DriverSettingsTest` checks the effective string setting.
- **3–4.** Research compares Spring JDBC and pgJDBC. `PostgresqlSqlTest` checks quotes, comments, casts, operators and adjacent binds with pgJDBC 42.7.14 under both ordinary-string modes. The bare question mark has no setter and reaches the native query unchanged.
- **5–6.** Controlled rejection tests require no preparation for positional parameters, paths, malformed regions, multiple statements and transaction commands, including comments and command-specific diagnostics. Parser tests accept calls, CTE writes, ordinary SET and PREPARE, and function and table DDL.
- **Plan and compatibility.** Both phases complete. No partial or missing requirements. Caller-managed statement closure, unchanged JDBC failures and absence of replay are exercised. Helpers are package-private. Only the approved Framework v1 invocation is consumed. No new API, SPI, registration, log, lifecycle, shared build or Console contract. The managed Jackson dependency belongs to this pack. No legacy path or shim. Additional token separation preserves the existing grammar.

## Skill-Authoring Documentation Impact

- **Affected, aligned.** `extensions/postgresql/README.md` documents the preparation fragment, named binding, casts, transaction restrictions and current lack of executor registration. `bindsFinalInput` exercises its example.
- Framework `36caa7b` documentation under `agent-skills/loomspan-docs/references/skill-authoring/` (README, source-verification, executor-skills) agrees with `SkillExecutorInvocation`, `ExecutionCoordinator` and `ExecutorInputTransformIntegrationTest` on leaf configuration and final input separation.
- Coverage table current. LLM-first usability passes. SQL syntax stays in the pack guide.

## Residual Risks and Optional Developer Checks

No local deferrals. Controlled verification covers preparation, not server execution. PG6 owns installed invocation, actual transforms and SQL error propagation. PG8 owns live casts, JSONB operators, repeated binding, bare-question-mark syntax failure and rejected SQL effects.

## Disposition

**Candidate clean; fresh review required**
