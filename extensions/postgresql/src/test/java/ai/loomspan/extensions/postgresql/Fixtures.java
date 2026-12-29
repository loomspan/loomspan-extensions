package ai.loomspan.extensions.postgresql;

import static org.mockito.Mockito.*;

import ai.loomspan.api.extensions.v1.SkillExecutorInvocation;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

final class Fixtures {
    static final PostgresqlPolicy DEFAULTS = policy("verify-full");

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
