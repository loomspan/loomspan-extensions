package ai.loomspan.extensions.postgresql;

import ai.loomspan.api.extensions.v1.SkillExecutorInvocation;
import java.math.BigInteger;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;

/** A single invocation's settings. Credentials stay out of the URL and toString(). */
final class ConnectionSettings {
    private static final Set<String> FIELDS = Set.of("host", "port", "database", "username",
            "password", "ssl_mode", "ssl_ca_certificate");
    private static final Pattern LABEL = Pattern.compile("[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?");
    private final String url;
    private final Properties properties;

    private ConnectionSettings(String url, Properties properties) {
        this.url = url;
        this.properties = properties;
    }

    String url() {
        return url;
    }

    Properties properties() {
        return (Properties) properties.clone();
    }

    static ConnectionSettings resolve(SkillExecutorInvocation invocation, PostgresqlPolicy policy) {
        String name = required(invocation.skillConfig(), "connection");
        if (!(invocation.consumerExecutorConfig().get("connections") instanceof Map<?, ?> connections)
                || !(connections.get(name) instanceof Map<?, ?> entry)) {
            throw new IllegalArgumentException("Expected a named connection in consumer connections");
        }
        for (Object key : entry.keySet()) {
            if (!(key instanceof String field) || !FIELDS.contains(field)) {
                throw new IllegalArgumentException("Unknown connection field; expected one of " + FIELDS);
            }
        }
        String host = authorityHost(required(entry, "host"));
        int port = entry.containsKey("port") ? port(entry.get("port")) : 5432;
        String database = required(entry, "database");
        if (database.stripLeading().matches("(?is)(jdbc:postgresql:|postgres(ql)?://).*")) {
            throw new IllegalArgumentException("Expected database name, not a connection string");
        }
        var properties = new Properties();
        properties.setProperty("user", required(entry, "username"));
        properties.setProperty("password", required(entry, "password"));
        properties.setProperty("stringtype", "unspecified");
        // Allow for hex BYTEA. The driver measures payload, independently of serialized output.
        long bytes = policy.maxResultBytes();
        properties.setProperty("maxResultBuffer", Long.toString(bytes > Long.MAX_VALUE / 2 ? Long.MAX_VALUE : bytes * 2));
        properties.setProperty("gssEncMode", "disable");

        String mode = entry.containsKey("ssl_mode") ? required(entry, "ssl_mode") : "verify-full";
        if (!policy.permittedSslModes().contains(mode)) {
            throw new IllegalArgumentException("Unsupported or prohibited ssl_mode");
        }
        properties.setProperty("sslmode", mode);
        String pem = entry.containsKey("ssl_ca_certificate") ? required(entry, "ssl_ca_certificate") : null;
        if (pem != null) {
            ConnectionSslFactory.parseCa(pem);
        }
        if (mode.equals("verify-full")) {
            properties.setProperty("sslfactory", ConnectionSslFactory.class.getName());
            if (pem != null) {
                properties.setProperty(ConnectionSslFactory.CA_PROPERTY, pem);
            }
        }
        String segment = URLEncoder.encode(database, StandardCharsets.UTF_8).replace("+", "%20");
        return new ConnectionSettings("jdbc:postgresql://" + host + ":" + port + "/" + segment, properties);
    }

    private static String required(Map<?, ?> values, String field) {
        if (!(values.get(field) instanceof String text) || text.isBlank() || text.indexOf('\0') >= 0
                || !StandardCharsets.UTF_8.newEncoder().canEncode(text)) {
            throw new IllegalArgumentException("Expected a nonblank UTF-8 string for " + field);
        }
        return text;
    }

    private static int port(Object value) {
        if (value instanceof Byte || value instanceof Short || value instanceof Integer
                || value instanceof Long || value instanceof BigInteger || value instanceof String) {
            String digits = value.toString();
            if (digits.matches("[0-9]+")) {
                int port = 0;
                for (int i = 0; i < digits.length(); i++) {
                    port = port * 10 + (digits.charAt(i) - '0');
                    if (port > 65535) {
                        throw new IllegalArgumentException("port exceeds 65535");
                    }
                }
                if (port > 0) {
                    return port;
                }
            }
        }
        throw new IllegalArgumentException("Expected port in 1..65535");
    }

    private static String authorityHost(String host) {
        if (host.contains(":")) {
            String literal = host.startsWith("[") && host.endsWith("]")
                    ? host.substring(1, host.length() - 1) : host;
            if (literal.matches("[0-9a-fA-F:.]+")) {
                // URI validates bracketed IPv6 without resolving a name.
                try {
                    return URI.create("postgresql://[" + literal + "]").getHost();
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException("Invalid IPv6 host", ex);
                }
            }
            throw new IllegalArgumentException("Expected a single host without a port");
        }
        String[] labels = host.split("\\.", -1);
        boolean numeric = host.matches("[0-9.]+");
        if (host.length() > 253 || numeric && labels.length != 4) {
            throw new IllegalArgumentException("Invalid host");
        }
        for (String label : labels) {
            if (!LABEL.matcher(label).matches() || numeric && (label.length() > 3
                    || label.length() > 1 && label.startsWith("0") || Integer.parseInt(label) > 255)) {
                throw new IllegalArgumentException("Invalid DNS or IPv4 host");
            }
        }
        return host;
    }
}
