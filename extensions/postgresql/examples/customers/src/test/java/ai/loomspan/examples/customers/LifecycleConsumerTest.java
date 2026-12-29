package ai.loomspan.examples.customers;

import static org.assertj.core.api.Assertions.*;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.postgresql.Driver;

class LifecycleConsumerTest extends Consumer {
    @ParameterizedTest
    @CsvSource({"connect,caller", "execute,caller", "read,caller",
            "connect,mission", "execute,mission", "read,mission",
            "connect,operator", "execute,operator", "read,operator"})
    void lateCleanupRetainsCapacity(String phase, String cutoff) throws Exception {
        boolean mission = cutoff.equals("mission");
        boolean opening = phase.equals("connect");
        start(POLICY + "max-concurrent-operations=1",
                POLICY + "acquisition-timeout=" + (mission && opening ? "2s" : "500ms"),
                POLICY + "query-timeout=" + (cutoff.equals("operator") ? "500ms" : "15s"));
        var config = config("default", CRM, mission ? "{mission-timeout: 850ms}" : "{mission-timeout: 15s}");
        publish("default", config, java.util.Map.of(), QUERY);

        var jdbc = new Jdbc("bytes:bytea", new Object[]{new byte[]{1}});
        jdbc.hold = phase;
        var failure = new AtomicReference<Throwable>();
        var caller = Thread.ofPlatform().start(() -> failure.set(catchThrowable(this::query)));
        try {
            assertThat(jdbc.entered.await(5, TimeUnit.SECONDS)).isTrue();
            if (cutoff.equals("caller")) caller.interrupt();
            caller.join(5000);
            assertThat(caller.isAlive()).isFalse();
            var outcome = assertThat(failure.get()).isNotNull();
            switch (cutoff) {
                case "caller" -> outcome.hasStackTraceContaining("InterruptedException");
                case "mission" -> outcome.hasStackTraceContaining("Mission execution timed out");
                case "operator" -> outcome.hasStackTraceContaining(opening
                        ? "PostgreSQL acquisition timeout" : "PostgreSQL query timeout");
            }
            assertThat(jdbc.closed.getCount()).isOne();
            publish(QUERY);
            assertThatThrownBy(this::query).hasStackTraceContaining("PostgreSQL acquisition timeout");
            assertThat(Driver.attempts.get()).isOne();
        } finally {
            jdbc.release.countDown();
            caller.join(5000);
        }
        assertThat(jdbc.closed.await(5, TimeUnit.SECONDS)).isTrue();
        var next = new Jdbc();
        assertThat(query()).isEqualTo("{\"affectedRows\":0}");
        next.completed();
        if (opening) assertThat(jdbc.events).containsOnlyOnce("connect", "close").doesNotContain("prepare", "execute");
        else {
            assertThat(jdbc.events).containsOnlyOnce("execute", "cancel", "abort", "statement.close", "close");
            if (phase.equals("read")) assertThat(jdbc.events).containsSubsequence(
                    "stream.close", "rows.close", "statement.close", "close");
        }
        assertThat(Driver.attempts.get()).isEqualTo(2);
    }
}
