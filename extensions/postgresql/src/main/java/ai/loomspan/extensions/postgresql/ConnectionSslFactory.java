package ai.loomspan.extensions.postgresql;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Base64;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import org.postgresql.ssl.WrappedFactory;

/** Internal pgJDBC reflection entry point. pgJDBC verifies the hostname in verify-full mode. */
public final class ConnectionSslFactory extends WrappedFactory {
    static final String CA_PROPERTY = "loomspan.postgresql.ca";
    private static final Pattern PEM = Pattern.compile(
            "-----BEGIN CERTIFICATE-----\\R([A-Za-z0-9+/=\\r\\n]+)\\R-----END CERTIFICATE-----");

    public ConnectionSslFactory(Properties properties) throws GeneralSecurityException, IOException {
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, new TrustManager[]{serverTrust(properties)}, null);
        factory = context.getSocketFactory();
    }

    static X509Certificate parseCa(String pem) {
        try {
            var match = PEM.matcher(pem.strip());
            if (!match.matches()) {
                throw new CertificateException("Expected one PEM certificate");
            }
            String body = match.group(1).replace("\r", "").replace("\n", "");
            byte[] bytes = Base64.getDecoder().decode(body);
            var x509 = CertificateFactory.getInstance("X.509");
            var certificate = (X509Certificate) x509.generateCertificate(new ByteArrayInputStream(bytes));
            if (!Base64.getEncoder().encodeToString(certificate.getEncoded()).equals(body)) {
                throw new CertificateException("Expected one complete DER certificate");
            }
            certificate.checkValidity();
            boolean[] usage = certificate.getKeyUsage();
            if (certificate.getBasicConstraints() < 0 || usage != null && (usage.length < 6 || !usage[5])) {
                throw new CertificateException("Certificate cannot sign certificates");
            }
            return certificate;
        } catch (CertificateException | IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid ssl_ca_certificate", ex);
        }
    }

    static X509TrustManager serverTrust(Properties properties) throws GeneralSecurityException, IOException {
        var configured = trustManager(null);
        String pem = properties.getProperty(CA_PROPERTY);
        if (pem == null) {
            return configured;
        }
        KeyStore additional = KeyStore.getInstance(KeyStore.getDefaultType());
        additional.load(null, null);
        additional.setCertificateEntry("connection", parseCa(pem));
        return new CombinedTrust(configured, trustManager(additional));
    }

    private static X509TrustManager trustManager(KeyStore store) throws GeneralSecurityException {
        var factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init(store);
        for (TrustManager manager : factory.getTrustManagers()) {
            if (manager instanceof X509TrustManager x509) {
                return x509;
            }
        }
        throw new GeneralSecurityException("No X.509 trust manager");
    }

    private record CombinedTrust(X509TrustManager configured, X509TrustManager additional)
            implements X509TrustManager {
        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            try {
                // An intentionally empty JVM trust store can have no PKIX anchors.
                additional.checkServerTrusted(chain, authType);
            } catch (CertificateException original) {
                try {
                    configured.checkServerTrusted(chain, authType);
                } catch (CertificateException failure) {
                    failure.addSuppressed(original);
                    throw failure;
                }
            }
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            configured.checkClientTrusted(chain, authType);
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return Stream.concat(Arrays.stream(configured.getAcceptedIssuers()), Arrays.stream(additional.getAcceptedIssuers()))
                    .toArray(X509Certificate[]::new);
        }
    }
}
