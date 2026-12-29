package ai.loomspan.extensions.postgresql;

import static ai.loomspan.extensions.postgresql.ControlledJdbc.rejected;
import static ai.loomspan.extensions.postgresql.DriverSettingsTest.effective;
import static ai.loomspan.extensions.postgresql.Fixtures.*;
import static org.assertj.core.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Properties;
import javax.net.ssl.SSLContext;
import javax.net.ssl.X509TrustManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.postgresql.core.SocketFactoryFactory;
import org.postgresql.ssl.PGjdbcHostnameVerifier;

class ConnectionTrustTest {
    @Test
    void configuredAndAdditionalTrustAreIndependent(@TempDir Path temp) throws Exception {
        Path store = temp.resolve("test.jks");
        KeyStore keys = KeyStore.getInstance("JKS");
        keys.load(null, null);
        keys.setCertificateEntry("java", certificate("java"));
        try (var out = Files.newOutputStream(store)) {
            keys.store(out, "test-only".toCharArray());
        }
        byte[] original = Files.readAllBytes(store);
        // Surefire uses a separate JVM per class.
        System.setProperty("javax.net.ssl.trustStore", store.toString());
        System.setProperty("javax.net.ssl.trustStoreType", "JKS");
        System.setProperty("javax.net.ssl.trustStorePassword", "test-only");
        var global = SSLContext.getDefault();

        var plain = trust(null);
        var extra = trust("private");
        var replaced = trust("java");
        for (var trust : List.of(extra, plain, replaced, extra, trust(null))) {
            trust.checkServerTrusted(chain("java"), "ECDHE_ECDSA");
            if (trust == extra) {
                trust.checkServerTrusted(chain("private"), "ECDHE_ECDSA");
            } else {
                assertThatThrownBy(() -> trust.checkServerTrusted(chain("private"), "ECDHE_ECDSA"))
                        .isInstanceOf(CertificateException.class);
            }
            assertThatThrownBy(() -> trust.checkServerTrusted(chain("unrelated"), "ECDHE_ECDSA"))
                    .isInstanceOf(CertificateException.class);
        }
        assertThat(SSLContext.getDefault()).isSameAs(global);
        assertThat(System.getProperty("javax.net.ssl.trustStore")).isEqualTo(store.toString());
        assertThat(Files.readAllBytes(store)).isEqualTo(original);
        assertThat(PGjdbcHostnameVerifier.INSTANCE.verifyHostName("db.example.org", "db.example.org")).isTrue();
        assertThat(PGjdbcHostnameVerifier.INSTANCE.verifyHostName("wrong.example.org", "db.example.org")).isFalse();
    }

    private static X509TrustManager trust(String name) throws Exception {
        var entry = entry();
        if (name != null) {
            entry.put("ssl_ca_certificate", pem(name));
        }
        Properties properties = effective(resolve(entry, DEFAULTS));
        assertThat(SocketFactoryFactory.getSslSocketFactory(properties)).isInstanceOf(ConnectionSslFactory.class);
        return ConnectionSslFactory.serverTrust(properties);
    }

    private static X509Certificate[] chain(String name) throws Exception {
        return new X509Certificate[]{certificate(name + "-leaf"), certificate(name)};
    }

    private static X509Certificate certificate(String name) throws Exception {
        try (var input = Fixtures.class.getResourceAsStream("/" + name + ".pem")) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(input);
        }
    }

    @Test
    void invalidPemRejectedEvenWhenPlaintextSelected() throws Exception {
        String valid = pem("private");
        var policy = policy("verify-full", "disable");
        for (String mode : List.of("verify-full", "disable")) {
            var entry = entry();
            entry.put("ssl_mode", mode);
            for (Object invalid : new Object[]{null, false, "", "C:\\ca.crt", "/tmp/server.pem", "no pem",
                    valid.substring(0, 120), valid + valid, valid + "garbage", valid.replaceFirst("MI", "**"),
                    valid.replace("-----END", "AAAA\n-----END"), pem("private-leaf"), pem("expired")}) {
                entry.put("ssl_ca_certificate", invalid);
                rejected("ssl_ca_certificate", () -> resolve(entry, policy));
            }
            entry.put("ssl_ca_certificate", valid);
            assertThat(resolve(entry, policy).properties().getProperty(ConnectionSslFactory.CA_PROPERTY))
                    .isEqualTo(mode.equals("disable") ? null : valid);
        }
    }
}
