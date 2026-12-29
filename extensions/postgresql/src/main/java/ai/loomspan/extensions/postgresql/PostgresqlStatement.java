package ai.loomspan.extensions.postgresql;

import ai.loomspan.api.SkillResource;
import ai.loomspan.api.SkillResources;
import ai.loomspan.api.extensions.v1.SkillExecutorInvocation;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.postgresql.PGConnection;
import org.postgresql.util.PGobject;
import tools.jackson.databind.json.JsonMapper;

/** One invocation. The caller owns the connection and closes the statement even if binding fails. */
final class PostgresqlStatement implements AutoCloseable {
    private final SkillResources resources;
    private final HashSet<String> binary = new HashSet<>();
    private final List<InputStream> readers = new ArrayList<>();
    private final Connection connection;
    private final PostgresqlSql sql;
    private final Map<String, Object> input;

    PostgresqlStatement(Connection connection, SkillExecutorInvocation invocation) throws SQLException {
        this.connection = connection;
        String mode = connection.unwrap(PGConnection.class).getParameterStatus("standard_conforming_strings");
        sql = PostgresqlSql.compile(invocation.skillConfig().get("sql"), "on".equalsIgnoreCase(mode));
        input = invocation.input();
        resources = invocation.resources();
        Object names = invocation.skillConfig().getOrDefault("binary_parameters", List.of());
        if (!(names instanceof List<?> list)) {
            throw new IllegalArgumentException("Expected binary_parameters to be a list of parameter names");
        }
        for (Object item : list) {
            if (!(item instanceof String name) || name.isBlank()) {
                throw new IllegalArgumentException("Expected nonblank names in binary_parameters");
            }
            binary.add(name);
        }
        for (String name : sql.names()) {
            if (!input.containsKey(name)) {
                throw new IllegalArgumentException("Missing sql parameter :" + name);
            }
        }
    }

    PreparedStatement prepare() throws SQLException {
        return connection.prepareStatement(sql.jdbc());
    }

    void bind(PreparedStatement statement, PostgresqlConnections.Checkpoint checkpoint) throws Exception {
        int index = 0;
        for (String name : sql.names()) {
            checkpoint.check();
            index++;
            Object argument = input.get(name);
            if (argument != null && binary.contains(name)) {
                argument = resources.resolve(argument);
                checkpoint.check();
            }
            switch (argument) {
                case SkillResource resource -> {
                    var reader = resource.getInputStream();
                    readers.add(reader);
                    checkpoint.check();
                    statement.setBinaryStream(index, new InputStream() {
                        @Override
                        public int read() throws IOException {
                            checkpoint.checkIO();
                            int value = reader.read();
                            checkpoint.checkIO();
                            return value;
                        }

                        @Override
                        public int read(byte[] bytes, int offset, int length) throws IOException {
                            checkpoint.checkIO();
                            int count = reader.read(bytes, offset, length);
                            checkpoint.checkIO();
                            return count;
                        }
                    });
                }
                case null -> statement.setNull(index, Types.NULL);
                case String value -> statement.setString(index, value);
                case Boolean value -> statement.setBoolean(index, value);
                case Byte value -> statement.setShort(index, value);
                case Short value -> statement.setShort(index, value);
                case Integer value -> statement.setInt(index, value);
                case Long value -> statement.setLong(index, value);
                case Float value -> statement.setFloat(index, value);
                case Double value -> statement.setDouble(index, value);
                case BigInteger value -> statement.setBigDecimal(index, new BigDecimal(value));
                case BigDecimal value -> statement.setBigDecimal(index, value);
                case Map<?, ?> value -> statement.setObject(index, jsonb(value));
                case List<?> value -> statement.setObject(index, jsonb(value));
                default -> throw new IllegalArgumentException("Unsupported value for sql parameter :" + name);
            }
        }
    }

    @Override
    public void close() throws Exception {
        Exception failure = null;
        for (var reader : readers) {
            try {
                reader.close();
            } catch (Exception ex) {
                if (failure == null) failure = ex;
                else if (failure != ex) failure.addSuppressed(ex);
            }
        }
        if (failure != null) throw failure;
    }

    private static PGobject jsonb(Object value) throws SQLException {
        var json = new PGobject();
        json.setType("jsonb");
        json.setValue(Json.MAPPER.writeValueAsString(value));
        return json;
    }

    private static final class Json {
        static final JsonMapper MAPPER = JsonMapper.builder().build();
    }
}
