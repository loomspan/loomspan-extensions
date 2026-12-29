package ai.loomspan.extensions.postgresql;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import ai.loomspan.api.extensions.v1.ExecutorDiagnostics;
import java.sql.SQLException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PostgresqlExecutorTest {
    @Test
    void originalFailureSurvivesRecordingAndCyclicDatabaseDetails() {
        var call = new Fixtures.Request("app:leaf").invocation;
        var diagnostics = mock(ExecutorDiagnostics.class);
        when(call.diagnostics()).thenReturn(diagnostics);
        doThrow(new IllegalStateException("trace unavailable")).when(diagnostics).error(anyString());
        var cause = new SQLException("network lost with maxResultBuffer enabled", "08S01");
        var chained = new SQLException("connection failure", "08006");
        cause.setNextException(chained);
        chained.initCause(cause);
        var failure = new IllegalStateException("open failed", cause);
        var attempts = new AtomicInteger();
        try (var manager = new PostgresqlConnections(Fixtures.DEFAULTS, System::nanoTime, (url, properties) -> {
            attempts.incrementAndGet();
            throw failure;
        })) {
            assertThatThrownBy(() -> new PostgresqlExecutor(manager, Fixtures.DEFAULTS).execute(call))
                    .isSameAs(failure);
        }
        var detail = ArgumentCaptor.forClass(String.class);
        verify(diagnostics).error(detail.capture());
        assertThat(detail.getValue()).contains("open failed", "SQLSTATE 08S01 network lost with maxResultBuffer enabled",
                "SQLSTATE 08006 connection failure").doesNotContain("fewer rows");
        assertThat(attempts.get()).isOne();
    }
}
