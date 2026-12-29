package ai.loomspan.extensions.postgresql;

import static ai.loomspan.extensions.postgresql.ControlledJdbc.rejected;
import static ai.loomspan.extensions.postgresql.Fixtures.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.postgresql.Driver;
import org.postgresql.jdbc.SslMode;

class DriverSettingsTest {
    @Test
    void retrievalBounds() throws Exception {
        for (var policy : List.of(DEFAULTS, bounds(2, 43), bounds(Integer.MAX_VALUE, Long.MAX_VALUE))) {
            var raw = effective(resolve(entry(), policy)).getProperty("maxResultBuffer");
            long expected = policy == DEFAULTS ? 20971520 : policy.maxRows() == 2 ? 86 : Long.MAX_VALUE;
            assertThat(raw).isEqualTo(Long.toString(expected));
            long parsed = org.postgresql.util.PGPropertyMaxResultBufferParser.parseProperty(raw);
            assertThat(parsed).isPositive().isLessThanOrEqualTo(expected);
            if (expected == Long.MAX_VALUE) assertThat(parsed).isLessThan(expected);
            else assertThat(parsed).isEqualTo(expected);
        }
    }

    static Properties effective(ConnectionSettings settings) {
        return Driver.parseURL(settings.url(), settings.properties());
    }

    @Test
    void individualDataSurvivesDriverParsing() {
        String text = "δ +/%2F?sslmode=disable&host=elsewhere#= ";
        for (String host : List.of("db.example.org", "127.0.0.1", "[2001:db8::1]", "::1")) {
            for (Object port : new Object[]{null, 1, "65535", 3444L}) {
                var entry = entry();
                entry.put("host", host);
                entry.put("database", text);
                entry.put("username", "user:" + text);
                entry.put("password", "pass:" + text);
                if (port != null) {
                    entry.put("port", port);
                }
                var settings = resolve(entry, DEFAULTS);
                assertThat(settings.url()).doesNotContain("user:", "pass:", "?", "#", "&");
                var parsed = effective(settings);
                assertThat(parsed.getProperty("PGHOST")).isEqualTo(host.equals("::1") ? "[::1]" : host);
                assertThat(parsed.getProperty("PGPORT")).isEqualTo(port == null ? "5432" : port.toString());
                assertThat(parsed.getProperty("PGDBNAME")).isEqualTo(text);
                assertThat(parsed.getProperty("user")).isEqualTo("user:" + text);
                assertThat(parsed.getProperty("password")).isEqualTo("pass:" + text);
                assertThat(parsed.getProperty("stringtype")).isEqualTo("unspecified");
                assertThat(parsed.getProperty("sslmode")).isEqualTo("verify-full");
            }
        }
    }

    @Test
    void rejectDestinationAndDriverOverrides() throws Exception {
        for (String host : List.of("db:80", "db,other", "db/other", "a@b", "db?user=sa", "a#b",
                "a%2Cb", "host\\path", "db&x=1", "db example", "a..b", "db.", "-db", "127.1",
                "127.0.0.999", "010.0.0.1", "[::1]:80", "a:::b", "[::1,::2]", "[fe80::1%eth0]")) {
            var entry = entry();
            entry.put("host", host);
            rejected("host", () -> resolve(entry, DEFAULTS));
        }
        for (String key : List.of("url", "sslfactory", "sslhostnameverifier", "options", "socketFactory",
                "sslmode", "sslrootcert", "gssEncMode", "max-rows")) {
            var entry = entry();
            entry.put(key, "synthetic-password");
            rejected("connection field", () -> resolve(entry, DEFAULTS));
        }
        for (String key : List.of("host", "database")) {
            for (String url : List.of("jdbc:postgresql://other/db", "postgres://user@db", "postgresql://db")) {
                var entry = entry();
                entry.put(key, url);
                rejected(key, () -> resolve(entry, DEFAULTS));
            }
        }
    }

    @Test
    void effectiveModesRequireBothPermissions() throws Exception {
        for (var policy : List.of(DEFAULTS, policy("disable"), policy("disable", "verify-full"))) {
            for (String mode : List.of("omitted", "disable", "verify-full")) {
                var entry = entry();
                if (!mode.equals("omitted")) {
                    entry.put("ssl_mode", mode);
                }
                boolean tls = !mode.equals("disable");
                if (!policy.permittedSslModes().contains(tls ? "verify-full" : "disable")) {
                    rejected("ssl_mode", () -> resolve(entry, policy));
                    continue;
                }
                var parsed = effective(resolve(entry, policy));
                assertThat(parsed.getProperty("gssEncMode")).isEqualTo("disable");
                assertThat(parsed.getProperty("sslhostnameverifier")).isNull();
                var actual = SslMode.of(parsed);
                assertThat(actual).isEqualTo(tls ? SslMode.VERIFY_FULL : SslMode.DISABLE);
                assertThat(actual.requireEncryption()).isEqualTo(tls);
                assertThat(actual.verifyCertificate()).isEqualTo(tls);
                assertThat(actual.verifyPeerName()).isEqualTo(tls);
                assertThat(parsed.getProperty("sslfactory")).isEqualTo(tls ? ConnectionSslFactory.class.getName() : null);
            }
        }
        for (Object mode : new Object[]{null, true, "", " ", "verify-ca", "prefer", "allow", "require",
                " disable", "verify_full", "DISABLE"}) {
            var entry = entry();
            entry.put("ssl_mode", mode);
            rejected("ssl_mode", () -> resolve(entry, policy("disable", "verify-full")));
        }
    }
}
