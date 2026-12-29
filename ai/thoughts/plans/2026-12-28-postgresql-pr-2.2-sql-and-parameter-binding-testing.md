# PostgreSQL authored SQL and binding testing plan

[Implementation](2026-12-28-postgresql-pr-2.2-sql-and-parameter-binding.md) ·
[Ticket](../tickets/postgresql-pr-2.2-sql-and-parameter-binding.md) ·
[Parser evidence](../research/2026-12-28-postgresql-pr-2.2-sql-and-parameter-binding.md)

## Scope and failing test first

`DriverSettingsTest.java:14–39` protects string typing.
`ControlledJdbcTest.java:38–77` observes connections only. There is no SQL
implementation, public SQL API or earlier binding behavior to retain.
Main risks are shifted bind positions, quoting mistakes that hide commands,
wrong input ownership, numeric loss and treating a JSON array as many values.

Under `extensions/postgresql/src/test/java/ai/loomspan/extensions/postgresql`
write `PostgresqlSqlTest.adjacentOperatorPreservesBindOrder` first. Assert
`SELECT :doc?:key` compiles to `SELECT ? ?? ?` with names doc, key. Parse the
result using pgJDBC and expect `SELECT $1 ? $2` with two binds. The scanner
is initially absent. Record that compilation gap and exercise the assertion
against the first implementation. A naive four-mark sequence yields two
literal marks and zero binds. No production test switches.

## Automated coverage by ticket criterion

1. **PostgresqlSqlTest** — parameterized scanner units and socket-free
   pgJDBC integration (3, 4, 6). Use the research call to
   `Parser.parseJdbcSql` and inspect native text, bind positions and query
   count alongside exact generated JDBC SQL and names. Cover both casts,
   `attributes ? :key`, adjacent and repeated binds, `?|`, `?&`, `@?`,
   authored `??` and `WHERE id = ?` (JDBC `WHERE id = ??`, zero binds).
   Test quoted semicolons, fake names, dollar positions, question marks
   and transaction text inside doubled quotes, escape strings, tagged and
   untagged bodies, line comments with CR/LF and nested blocks. Include
   ordinary backslashes in both session modes, dollar-bearing identifiers,
   comments after a delimiter, CTE writes, function calls, function DDL,
   ordinary PREPARE and SET. Preserve literal text exactly.

2. **PostgresqlStatementTest.rejectsBeforePreparation** — controlled JDBC
   unit (1, 5). Mock the v1 handoff with `Fixtures.java:30–37` and override
   final input. Supply a mock Connection unwrapping to PGConnection with
   the string setting. Verify zero prepare, plain statement or execute
   calls for missing/null/wrong/blank SQL, only comments or delimiter,
   unfinished quotes or blocks, second statement, standalone `$1` and
   `$12`, dotted paths, absent late parameters and case mismatches.
   Parameterize every rejected command in phase 1 with mixed case, leading
   and interleaved comments, savepoint and prepared transaction variants.
   Require the actual command and separate-connection explanation. Assert
   missing-key errors name the key even when other maps contain it.

3. **PostgresqlStatementTest.bindsFinalInput** — controlled JDBC unit
   (1–4). Use `ControlledJdbc` with real ConnectionSettings, stub unwrap
   and prepare, capture exact SQL and verify setter order with Mockito.
   Use direct and supplied renamed input, conflicting SQL in input and
   owner settings, extra unused properties, distinct case, underscores,
   digits, Unicode and repeated values. Verify one-based indexes, explicit
   null and all setters from phase 2. Include integers above 2^53, beyond
   long, high-scale decimals, floats and doubles. Verify unchanged UUID,
   date, numeric-looking, reference-like and SQL-like strings under
   effective `stringtype=unspecified`. Change only input and assert identical
   SQL, including text resembling identifiers, operators and a second write.
   Capture PGobjects and verify type jsonb and losslessly parsed structures
   including escaped text, nested nulls, large numbers, empty objects and
   empty/nonempty lists. One setter per occurrence. No JDBC execution here.

4. **PostgresqlStatementTest.preservesFailureAndOwnership** — controlled
   unit (1, 2). Fail preparation, a later setter and unsupported scalar
   binding separately. Assert original JDBC exception and SQLSTATE survive,
   no execution or replay, and caller try-with-resources closes the statement
   once on success and bind failure. Connection remains caller-owned.

## Run and exit criteria

From root with Java 21, Maven 3.9+, cached starter and BOM dependencies.
No profile, server, credentials or Docker required.

```powershell
mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlSqlTest#adjacentOperatorPreservesBindOrder" test
mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlSqlTest" test
mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlStatementTest,DriverSettingsTest" test
mvn -B -o validate
mvn -B -o -f extensions/postgresql/pom.xml validate
mvn -B -o -f extensions/postgresql/pom.xml clean verify
```

- [x] Record first failure, reruns, counts, skips, actual driver and string
  mode assumptions. Check README examples against observed statements.
  Preserve startup and connection tests. Document any checkpoint failure,
  cause, owner and required rerun for closure by PR 2.5.
- [x] Hand off actual transforms, installed invocation, closure and simulated
  SQL error propagation to PG6. PG8 live verification on the same candidate
  covers casts, string settings, JSONB operators, adjacent and repeated
  values, server syntax failure for `WHERE id = ?` and absence of rejected
  SQL effects. Driver parsing and doubles cannot establish server behavior.

## Implementation evidence

Java 21.0.2, Maven 3.9.6 and pgJDBC 42.7.14. The first adjacent-operator
test failed compilation because `PostgresqlSql` was absent. The focused
rerun passed, as did all 20 scanner checks and 28 binding and driver checks.
Windows denied the sandboxed Mockito agent's attach pipe. The focused run
was interrupted and repeated outside the sandbox. Both descriptor validations
and clean pack verification passed with 81 tests and zero skips. No deferrals.

`PostgresqlStatementTest.bindsFinalInput` matches the README example and
observes unchanged JDBC text with SQL-like input. The scanner assumes
pgJDBC's left-to-right pairing of question marks and the connection's
`standard_conforming_strings` status (`on` for standard literals, otherwise
backslash escapes). Parser tests exercise both modes. Driver settings use
`stringtype=unspecified`. Framework beta.11 documentation remains **aligned**
with the separate configuration and final input handoff. The PG6 and PG8
checks above remain with their respective owners.
