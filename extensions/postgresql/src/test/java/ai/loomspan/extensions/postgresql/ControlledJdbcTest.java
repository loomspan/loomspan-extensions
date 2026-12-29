package ai.loomspan.extensions.postgresql;

import static ai.loomspan.extensions.postgresql.Fixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.sql.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.postgresql.PGConnection;
import java.util.function.Supplier;
import org.junit.jupiter.api.RepeatedTest;

class ControlledJdbcTest {
    @RepeatedTest(2)
    void distinctConnectionsAndCleanup() throws Exception {
        var jdbc = new ControlledJdbc();
        try (var first = jdbc.open(() -> resolve(entry(), DEFAULTS))) {
            assertThat(jdbc.calls.getFirst().url).isEqualTo("jdbc:postgresql://db.example.org:5432/billing");
            assertThat(jdbc.calls.getFirst().settings.getProperty("password")).isEqualTo("synthetic-password");
            assertThatThrownBy(() -> {
                try (var second = jdbc.open(() -> resolve(entry(), DEFAULTS))) {
                    assertThat(second).isNotSameAs(first);
                    assertThat(jdbc.outstanding()).isEqualTo(2);
                    throw new SQLException("controlled failure");
                }
            }).isInstanceOf(SQLException.class);
            assertThat(jdbc.outstanding()).isOne();
        }
        assertThat(jdbc.calls).hasSize(2);
        assertThat(jdbc.closes.get()).isEqualTo(2);
        assertThat(jdbc.outstanding()).isZero();
    }
}

final class ControlledJdbc {
    interface Hook {
        void accept(Call call, String event) throws SQLException;
    }

    final List<Call> calls = new CopyOnWriteArrayList<>();
    final AtomicInteger active = new AtomicInteger();
    final AtomicInteger peak = new AtomicInteger();
    final AtomicInteger closes = new AtomicInteger();
    volatile Hook onEvent = (call, event) -> {};

    final class Call {
        final String url;
        final Properties settings;
        final Connection connection = mock(Connection.class);
        final PreparedStatement statement = mock(PreparedStatement.class);
        final ResultSet rows = mock(ResultSet.class);
        final List<String> events = new CopyOnWriteArrayList<>();

        Call(String url, Properties settings) throws SQLException {
            this.url = url;
            this.settings = (Properties) settings.clone();
            when(connection.unwrap(PGConnection.class)).thenReturn(mock(PGConnection.class));
            when(connection.prepareStatement(anyString())).thenAnswer(i -> { emit("prepare"); return statement; });
            doAnswer(i -> emit("bind")).when(statement).setString(anyInt(), anyString());
            when(statement.execute()).thenAnswer(i -> { emit("execute"); return true; });
            when(statement.getResultSet()).thenReturn(rows);
            when(rows.next()).thenAnswer(i -> { emit("next"); return true; });
            doAnswer(i -> emit("rowsClose")).when(rows).close();
            doAnswer(i -> emit("cancel")).when(statement).cancel();
            doAnswer(i -> emit("abort")).when(connection).abort(any());
            doAnswer(i -> emit("statementClose")).when(statement).close();
            doAnswer(i -> {
                try {
                    emit("close");
                } finally {
                    events.add("closed");
                    closes.incrementAndGet();
                    active.decrementAndGet();
                }
                return null;
            }).when(connection).close();
        }

        Void emit(String event) throws SQLException {
            events.add(event);
            onEvent.accept(this, event);
            return null;
        }
    }

    Connection connect(String url, Properties settings) throws SQLException {
        var call = new Call(url, settings);
        calls.add(call);
        peak.accumulateAndGet(active.incrementAndGet(), Math::max);
        try {
            call.emit("connect");
            return call.connection;
        } catch (SQLException | RuntimeException | Error ex) {
            active.decrementAndGet();
            throw ex;
        }
    }

    void event(Connection connection, String event) throws SQLException {
        calls.stream().filter(call -> call.connection == connection).findFirst().orElseThrow().emit(event);
    }

    int outstanding() {
        return active.get();
    }

    Connection open(Supplier<ConnectionSettings> resolve) throws SQLException {
        var result = resolve.get();
        return connect(result.url(), result.properties());
    }

    static void rejected(String field, Supplier<ConnectionSettings> resolve) throws SQLException {
        var jdbc = new ControlledJdbc();
        assertThatThrownBy(() -> jdbc.open(resolve)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(field).hasMessageNotContaining("synthetic-password");
        assertThat(jdbc.calls).isEmpty();
    }
}
