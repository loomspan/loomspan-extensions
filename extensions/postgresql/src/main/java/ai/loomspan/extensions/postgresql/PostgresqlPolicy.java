package ai.loomspan.extensions.postgresql;

import java.time.Duration;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "loomspan-extensions.postgresql", ignoreUnknownFields = false)
record PostgresqlPolicy(
        int maxConcurrentOperations, int maxConcurrentOperationsPerApplication,
        Duration acquisitionTimeout, Duration queryTimeout,
        int maxRows, long maxResultBytes, Set<String> permittedSslModes) {

    // Direct numeric binding can silently truncate fractional YAML values.
    @ConstructorBinding
    PostgresqlPolicy(
            @DefaultValue("20") String maxConcurrentOperations,
            @DefaultValue("5") String maxConcurrentOperationsPerApplication,
            @DefaultValue("5s") Duration acquisitionTimeout,
            @DefaultValue("30s") Duration queryTimeout,
            @DefaultValue("10000") String maxRows,
            @DefaultValue("10485760") String maxResultBytes,
            @DefaultValue("verify-full") Set<String> permittedSslModes) {
        this(count(maxConcurrentOperations, "max-concurrent-operations", Integer::valueOf),
                count(maxConcurrentOperationsPerApplication, "max-concurrent-operations-per-application", Integer::valueOf),
                acquisitionTimeout, queryTimeout, count(maxRows, "max-rows", Integer::valueOf),
                count(maxResultBytes, "max-result-bytes", Long::valueOf), permittedSslModes);
    }

    private static <T extends Number> T count(String text, String key, java.util.function.Function<String, T> parse) {
        try {
            return parse.apply(text);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(key + " must be an integer in range", ex);
        }
    }

    PostgresqlPolicy {
        positive(maxConcurrentOperations, "max-concurrent-operations");
        positive(maxConcurrentOperationsPerApplication, "max-concurrent-operations-per-application");
        positive(maxRows, "max-rows");
        positive(maxResultBytes, "max-result-bytes");
        timeout(acquisitionTimeout, "acquisition-timeout");
        timeout(queryTimeout, "query-timeout");
        if (permittedSslModes.isEmpty() || !Set.of("verify-full", "disable").containsAll(permittedSslModes)) {
            throw new IllegalArgumentException("permitted-ssl-modes must contain verify-full, disable or both");
        }
        permittedSslModes = Set.copyOf(permittedSslModes);
    }

    private static void positive(long value, String key) {
        if (value <= 0) {
            throw new IllegalArgumentException(key + " must be positive");
        }
    }

    private static void timeout(Duration value, String key) {
        try {
            positive(value.toNanos(), key);
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(key + " exceeds nanosecond range", ex);
        }
    }
}
