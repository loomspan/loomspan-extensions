package ai.loomspan.extensions.postgresql;

import static org.mockito.Mockito.*;

import ai.loomspan.api.extensions.v1.SkillExecutorInvocation;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

final class Fixtures {
    static final class Request {
        final SkillExecutorInvocation invocation;
        final AtomicBoolean cancelled = new AtomicBoolean();
        final CountDownLatch polls = new CountDownLatch(4);
        volatile Duration remaining;
        final Map<String, Object> selected = entry();

        Request(String name) {
            this(name, "crm", "clerk");
        }

        Request(String name, String connection, String user) {
            selected.put("username", user);
            invocation = invocation(Map.of("connection", connection, "sql", "SELECT :connection, :connection"),
                    Map.of("connections", Map.of(connection, selected, "sibling", entry())), consumer(entry()));
            when(invocation.skillName()).thenReturn(name);
            when(invocation.consumerConfigGenerationId()).thenReturn(user);
            when(invocation.isCancelled()).thenAnswer(call -> cancelled.get());
            when(invocation.remainingTime()).thenAnswer(call -> {
                polls.countDown();
                return Optional.ofNullable(remaining);
            });
        }
    }
    static final PostgresqlPolicy DEFAULTS = policy("verify-full");

    static PostgresqlPolicy bounds(int rows, long bytes) {
        return new PostgresqlPolicy(1, 1, DEFAULTS.acquisitionTimeout(), DEFAULTS.queryTimeout(),
                rows, bytes, DEFAULTS.permittedSslModes());
    }

    static PostgresqlPolicy policy(String... modes) {
        return new PostgresqlPolicy(20, 5, Duration.ofSeconds(5), Duration.ofSeconds(30),
                10000, 10485760, Set.of(modes));
    }

    static Map<String, Object> entry() {
        return new HashMap<>(Map.of("host", "db.example.org", "database", "billing",
                "username", "clerk", "password", "synthetic-password"));
    }

    static Map<String, Object> consumer(Map<String, Object> entry) {
        return Map.of("connections", Map.of("crm", entry));
    }

    static SkillExecutorInvocation invocation(Map<String, Object> skill, Map<String, Object> consumer,
                                                Map<String, Object> owner) {
        var invocation = mock(SkillExecutorInvocation.class);
        when(invocation.skillConfig()).thenReturn(skill);
        when(invocation.consumerExecutorConfig()).thenReturn(consumer);
        when(invocation.executorConfig()).thenReturn(owner);
        when(invocation.input()).thenReturn(Map.of("connection", "crm", "connections", owner));
        return invocation;
    }

    static ConnectionSettings resolve(Map<String, Object> entry, PostgresqlPolicy policy) {
        return ConnectionSettings.resolve(invocation(Map.of("connection", "crm"), consumer(entry),
                consumer(entry())), policy);
    }

    static String pem(String name) throws IOException {
        try (var input = Fixtures.class.getResourceAsStream("/" + name + ".pem")) {
            return new String(input.readAllBytes(), StandardCharsets.US_ASCII);
        }
    }
}
