package ai.loomspan.extensions.postgresql;

import static ai.loomspan.extensions.postgresql.Fixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import org.junit.jupiter.api.RepeatedTest;

class ControlledJdbcTest {
    @RepeatedTest(2)
    void distinctConnectionsAndCleanup() throws Exception {
        var jdbc = new ControlledJdbc();
        try (var first = jdbc.open(() -> resolve(entry(), DEFAULTS))) {
            assertThat(jdbc.url).isEqualTo("jdbc:postgresql://db.example.org:5432/billing");
            assertThat(jdbc.settings.getProperty("password")).isEqualTo("synthetic-password");
            assertThatThrownBy(() -> {
                try (var second = jdbc.open(() -> resolve(entry(), DEFAULTS))) {
                    assertThat(second).isNotSameAs(first);
                    assertThat(jdbc.outstanding()).isEqualTo(2);
                    throw new SQLException("controlled failure");
                }
            }).isInstanceOf(SQLException.class);
            assertThat(jdbc.outstanding()).isOne();
        }
        assertThat(jdbc.attempts).isEqualTo(2);
        assertThat(jdbc.closes).isEqualTo(2);
        assertThat(jdbc.outstanding()).isZero();
    }
}

// Direct Driver use keeps the fixture out of DriverManager's global registry.
final class ControlledJdbc {
    private final Driver driver = mock(Driver.class);
    int attempts;
    int closes;
    String url;
    Properties settings;

    ControlledJdbc() throws SQLException {
        when(driver.connect(anyString(), any())).thenAnswer(call -> {
            attempts++;
            url = call.getArgument(0);
            settings = call.getArgument(1);
            var connection = mock(Connection.class);
            var closed = new AtomicBoolean();
            doAnswer(ignored -> {
                if (!closed.getAndSet(true)) {
                    closes++;
                }
                return null;
            }).when(connection).close();
            return connection;
        });
    }

    int outstanding() {
        return attempts - closes;
    }

    Connection open(Supplier<ConnectionSettings> resolve) throws SQLException {
        var result = resolve.get();
        return driver.connect(result.url(), result.properties());
    }

    static void rejected(String field, Supplier<ConnectionSettings> resolve) throws SQLException {
        var jdbc = new ControlledJdbc();
        assertThatThrownBy(() -> jdbc.open(resolve)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(field).hasMessageNotContaining("synthetic-password");
        assertThat(jdbc.attempts).isZero();
        assertThat(jdbc.settings).isNull();
    }
}
