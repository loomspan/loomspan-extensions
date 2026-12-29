package ai.loomspan.extensions.postgresql;

import static ai.loomspan.extensions.postgresql.ControlledJdbc.rejected;
import static ai.loomspan.extensions.postgresql.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ConnectionSettingsTest {
    private final Map<String, Object> owner = consumer(entry());
    private final Map<String, Object> skill = Map.of("connection", "crm");

    @Test
    void localAndForeignReadOnlySkillAndConsumer() {
        for (var settings : List.of(owner, Map.<String, Object>of())) {
            var call = invocation(skill, owner, settings);
            assertThat(ConnectionSettings.resolve(call, DEFAULTS).url())
                    .isEqualTo("jdbc:postgresql://db.example.org:5432/billing");
            verify(call).skillConfig();
            verify(call).consumerExecutorConfig();
            verifyNoMoreInteractions(call);
        }
    }

    @Test
    void exactSelectionAndSnapshotIsolation() throws Exception {
        var before = entry();
        before.put("ssl_ca_certificate", pem("private"));
        var after = entry();
        after.put("host", "second.example.org");
        after.put("password", "new-value");
        after.put("ssl_ca_certificate", pem("java"));
        var first = invocation(skill, consumer(before), owner);
        var second = invocation(skill, consumer(after), owner);
        var retained = ConnectionSettings.resolve(first, DEFAULTS);
        retained.properties().clear();
        for (var call : List.of(second, first, second)) {
            var result = ConnectionSettings.resolve(call, DEFAULTS);
            var expected = call == first ? before : after;
            assertThat(result.url()).isEqualTo("jdbc:postgresql://" + expected.get("host") + ":5432/billing");
            assertThat(result.properties()).containsEntry("password", expected.get("password"))
                    .containsEntry(ConnectionSslFactory.CA_PROPERTY, expected.get("ssl_ca_certificate"));
        }
        var dotted = invocation(Map.of("connection", "crm.v2"),
                Map.of("connections", Map.of("crm", after, "crm.v2", before, "unused", false)), owner);
        assertThat(ConnectionSettings.resolve(dotted, DEFAULTS).properties()).isEqualTo(retained.properties());
        assertThat(retained.toString()).doesNotContain("synthetic-password");
    }

    @Test
    void malformedViewsAndMissingForeignCredentialsNeverFallBack() throws Exception {
        rejected("connection", () -> ConnectionSettings.resolve(invocation(Map.of(), owner, owner), DEFAULTS));
        for (Object value : new Object[]{null, false, List.of(), " ", "CRM", "crm ", "crm\0"}) {
            rejected("connection", () -> ConnectionSettings.resolve(
                    invocation(Collections.singletonMap("connection", value), owner, owner), DEFAULTS));
        }
        for (Object value : new Object[]{null, "crm", 1, Map.of(), List.of()}) {
            rejected("connection", () -> ConnectionSettings.resolve(invocation(skill,
                    Collections.singletonMap("connections", value), owner), DEFAULTS));
            rejected(value instanceof Map ? "host" : "connection", () -> ConnectionSettings.resolve(invocation(skill,
                    Map.of("connections", Collections.singletonMap("crm", value)), owner), DEFAULTS));
        }
        rejected("connection", () -> ConnectionSettings.resolve(invocation(skill, Map.of(), owner), DEFAULTS));
        for (String key : entry().keySet()) {
            var broken = entry();
            broken.remove(key);
            rejected(key, () -> resolve(broken, DEFAULTS));
            for (Object bad : new Object[]{false, " ", null, "abc\0", Map.of("$var", "SECRET")}) {
                broken.put(key, bad);
                rejected(key, () -> resolve(broken, DEFAULTS));
            }
        }
    }

    @Test
    void policyCannotBeOverridden() throws Exception {
        var entry = entry();
        var overrides = Map.<String, Object>of("permitted-ssl-modes", "disable", "max-rows", 99);
        var consumer = new HashMap<>(consumer(entry));
        consumer.putAll(overrides);
        var config = new HashMap<>(skill);
        config.putAll(overrides);
        config.put("ssl_mode", "disable");
        var call = invocation(config, consumer, consumer);
        assertThat(ConnectionSettings.resolve(call, DEFAULTS).properties()).containsEntry("sslmode", "verify-full");
        entry.put("ssl_mode", "disable");
        rejected("ssl_mode", () -> ConnectionSettings.resolve(call, DEFAULTS));
        assertThat(DEFAULTS.maxRows()).isEqualTo(10000);
    }

    @Test
    void invalidPort() throws Exception {
        for (Object value : new Object[]{null, true, 0, -1, 65536, 4.2, "", " 5", "1&sslmode=disable",
                "9999999999999999999999999", "-1", "+3"}) {
            var entry = entry();
            entry.put("port", value);
            rejected("port", () -> resolve(entry, DEFAULTS));
        }
    }
}
