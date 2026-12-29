package ai.loomspan.extensions.postgresql;

import ai.loomspan.api.extensions.v1.SkillExecutorInvocation;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import java.util.Map;
import org.postgresql.PGConnection;
import org.postgresql.util.PGobject;
import tools.jackson.databind.json.JsonMapper;

/** One invocation. The caller owns the connection and closes the statement even if binding fails. */
final class PostgresqlStatement {
    private final Connection connection;
    private final PostgresqlSql sql;
    private final Map<String, Object> input;

    PostgresqlStatement(Connection connection, SkillExecutorInvocation invocation) throws SQLException {
        this.connection = connection;
        String mode = connection.unwrap(PGConnection.class).getParameterStatus("standard_conforming_strings");
        sql = PostgresqlSql.compile(invocation.skillConfig().get("sql"), "on".equalsIgnoreCase(mode));
        input = invocation.input();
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
            switch (input.get(name)) {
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
