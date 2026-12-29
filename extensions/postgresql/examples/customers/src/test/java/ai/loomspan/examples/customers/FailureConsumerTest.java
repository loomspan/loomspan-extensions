package ai.loomspan.examples.customers;

import static org.assertj.core.api.Assertions.*;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.postgresql.Driver;
import org.postgresql.util.*;

class FailureConsumerTest extends Consumer {
    private static final String WRITE = "INSERT INTO customers (name) VALUES ('Ada') RETURNING id";

    @Test
    void beforeProhibitedEffect() {
        start();
        publish("default", config("default", CRM.replace("db.example.org", "db:123"), "{}"),
                java.util.Map.of(), QUERY);
        assertThatThrownBy(this::query).hasStackTraceContaining("host");
        assertThat(Driver.attempts.get()).isZero();
        for (String sql : new String[]{"SELECT :missing", "BEGIN"}) {
            publish(leaf("query", sql, ""));
            var jdbc = new Jdbc();
            assertThatThrownBy(this::query).hasStackTraceContaining(sql.equals("BEGIN") ? "BEGIN" : ":missing");
            assertThat(jdbc.events).containsExactly("connect", "close");
        }
    }

    @Test
    void syntaxFailurePreservesPostgresCause() throws Exception {
        start();
        publish(leaf("query", "SELECT id FROM customers WHERE id = ?", ""));
        var jdbc = new Jdbc();
        jdbc.failure = new SQLException("syntax error near ?", "42601");
        assertThatThrownBy(this::query).hasRootCause(jdbc.failure);
        assertThat(jdbc.sql).isEqualTo("SELECT id FROM customers WHERE id = ??");
        assertThat(jdbc.binds).isEmpty();
        assertThat(error()).contains("SQLSTATE 42601", "syntax error near ?");
        jdbc.completed();
    }

    @Test
    void returningCannotBeReplayedOrCompensated() throws Exception {
        start(POLICY + "max-concurrent-operations=1", POLICY + "max-result-bytes=32");
        publish(leaf("query", WRITE, ""));
        for (String message : new String[]{"communication failure after write",
                "Result set exceeded maxResultBuffer limit. Received:  65; Current limit: 64"}) {
            var jdbc = new Jdbc();
            jdbc.failure = new PSQLException(message, PSQLState.COMMUNICATION_ERROR);
            assertThatThrownBy(this::query).hasRootCause(jdbc.failure);
            assertThat(error()).contains("SQLSTATE 08S01", message).doesNotContain("max-result-bytes");
            if (message.contains("maxResultBuffer")) assertThat(error()).contains("fewer rows or smaller values");
            else assertThat(error()).doesNotContain("fewer rows");
            assertThat(jdbc.sql).isEqualTo(WRITE);
            jdbc.completed();
        }
        var excess = new Jdbc("id:int8", new Object[]{Long.MAX_VALUE});
        assertThatThrownBy(this::query).hasStackTraceContaining("max-result-bytes");
        assertThat(error()).contains("max-result-bytes").doesNotContain("maxResultBuffer");
        excess.completed();
        var success = new Jdbc("id:int4", new Object[]{1L});
        assertThat(query()).isEqualTo("{\"rows\":[{\"id\":1}]}");
        success.completed();
        publish(leaf("query", WRITE, """
                output_transform:
                  language: jslt
                  expression: 'error("downstream failure")'
                """));
        var downstream = new Jdbc("id:int4", new Object[]{2L});
        assertThatThrownBy(this::query).hasStackTraceContaining("downstream failure");
        downstream.completed();
        assertThat(Driver.attempts.get()).isEqualTo(5);
    }

    private String error() throws Exception {
        var data = trace();
        assertThat(data).noneMatch(n -> n.has("executorOutput"));
        return data.stream().filter(n -> "ERROR".equals(n.path("severity").asString("")))
                .findFirst().orElseThrow().path("message").asString();
    }
}
