package ai.loomspan.extensions.postgresql;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.postgresql.core.Parser;

class PostgresqlSqlTest {
    @Test
    void operatorsAndCasts() throws Exception {
        check("SELECT attributes ? :key, :id::uuid, CAST(:id AS uuid)",
                "SELECT attributes ?? ?, ?::uuid, CAST(? AS uuid)",
                "SELECT attributes ? $1, $2::uuid, CAST($3 AS uuid)", true, "key", "id", "id");
        check("SELECT :a?|b, :a?&c, :a@?:path, a??b",
                "SELECT ? ??|b, ? ??&c, ?@?? ?, a????b",
                "SELECT $1 ?|b, $2 ?&c, $3@? $4, a??b", true, "a", "a", "a", "path");
        check("SELECT * FROM t WHERE id = ?", "SELECT * FROM t WHERE id = ??",
                "SELECT * FROM t WHERE id = ?", true);
    }

    @ParameterizedTest
    @ValueSource(strings = {"'a''; COMMIT ? :fake $1'", "\"a\"\"; COMMIT ? :fake $1\"",
            "E'a\\'; COMMIT ? :fake $1'", "$$; COMMIT ? :fake $1$$",
            "$tag_2$; $TAG_2$ COMMIT ? :fake $1$tag_2$", "id$1", "id$tag$",
            "1 -- ; COMMIT ? :fake $1\r", "1 -- ; COMMIT ? :fake $1\n",
            "1 /* /* inner */ ; COMMIT ? :fake $1 */"})
    void quotedAndCommentedText(String fragment) throws Exception {
        String prefix = "SELECT " + fragment + ", ";
        check(prefix + ":real", prefix + "?", prefix + "$1", true, "real");
    }

    @Test
    void stringModeControlsBackslashes() throws Exception {
        check("SELECT '\\', :x", "SELECT '\\', ?", "SELECT '\\', $1", true, "x");
        check("SELECT '\\'?:fake;', :x", "SELECT '\\'?:fake;', ?", "SELECT '\\'?:fake;', $1", false, "x");
        assertThatThrownBy(() -> PostgresqlSql.compile("SELECT '\\'; COMMIT", true))
                .hasMessageContaining("one sql statement");
    }

    @ParameterizedTest
    @ValueSource(strings = {"WITH changed AS (DELETE FROM t RETURNING *) SELECT * FROM changed",
            "SELECT f()", "CALL f()", "CREATE TABLE t (id int)", "SET search_path TO app",
            "PREPARE read_all AS SELECT * FROM t",
            "PREPARE transaction AS SELECT 1", "PREPARE transaction /* types */ (int) AS SELECT 1",
            "SET transaction.audit = 'yes'", "SET LOCAL transaction.audit = 'yes'", "SET SESSION search_path TO app",
            "CREATE FUNCTION f() RETURNS void LANGUAGE plpgsql AS $$BEGIN PERFORM 1; END;$$"})
    void singleStatement(String sql) throws Exception {
        check(sql, sql, sql, true);
        assertThat(PostgresqlSql.compile(sql + "; /*comment*/ -- done", true).jdbc())
                .isEqualTo(sql + "; /*comment*/ -- done");
    }

    @Test
    void keywordAndParameterRemainSeparateTokens() throws Exception {
        check("SELECT:value LIMIT:count", "SELECT ? LIMIT ?", "SELECT $1 LIMIT $2", true, "value", "count");
    }

    @Test
    void adjacentOperatorPreservesBindOrder() throws Exception {
        check("SELECT :doc?:key", "SELECT ? ?? ?", "SELECT $1 ? $2", true, "doc", "key");
    }

    private static void check(String authored, String jdbc, String nativeSql, boolean standard,
                              String... names) throws Exception {
        var compiled = PostgresqlSql.compile(authored, standard);
        assertThat(compiled.jdbc()).isEqualTo(jdbc);
        assertThat(compiled.names()).containsExactly(names);
        var queries = Parser.parseJdbcSql(compiled.jdbc(), standard, true, true, false, true);
        assertThat(queries).singleElement().satisfies(query -> {
            assertThat(query.nativeSql).isEqualTo(nativeSql);
            assertThat(query.bindPositions).hasSize(names.length);
            for (int i = 0; i < names.length; i++) {
                assertThat(nativeSql.substring(query.bindPositions[i])).startsWith("$" + (i + 1));
            }
        });
    }
}
