package ai.loomspan.extensions.postgresql;

import ai.loomspan.api.SkillResources;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.UUID;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.ObjectReadContext;
import tools.jackson.core.ObjectWriteContext;
import tools.jackson.core.StreamWriteFeature;
import tools.jackson.core.json.JsonFactory;

/** One execution. Only a finished document can leave the operation. */
final class PostgresqlResults {
    private static final JsonFactory JSON = JsonFactory.builder()
            .disable(StreamWriteFeature.AUTO_CLOSE_CONTENT).build();

    private final PostgresqlPolicy policy;
    private final SkillResources resources;
    private final PostgresqlConnections.Checkpoint checkpoint;
    private final Output output;

    PostgresqlResults(PostgresqlPolicy policy, SkillResources resources, PostgresqlConnections.Checkpoint checkpoint) {
        this.policy = policy;
        this.resources = resources;
        this.checkpoint = checkpoint;
        this.output = new Output(policy.maxResultBytes());
    }

    String execute(PreparedStatement statement) throws Exception {
        try (var json = JSON.createGenerator(ObjectWriteContext.empty(), output)) {
            json.writeStartObject();
            checkpoint.check();
            if (statement.execute()) {
                checkpoint.check();
                try (var rows = statement.getResultSet()) {
                    rows(json, rows);
                }
            } else {
                checkpoint.check();
                long count = statement.getLargeUpdateCount();
                if (count < 0) throw new SQLException("Expected a result set or an update count");
                json.writeNumberProperty("affectedRows", count);
            }
            checkpoint.check();
            json.writeEndObject();
        }
        checkpoint.check();
        return output.toString(StandardCharsets.UTF_8);
    }

    private void rows(JsonGenerator json, ResultSet rows) throws Exception {
        checkpoint.check();
        var metadata = rows.getMetaData();
        checkpoint.check();
        var labels = new String[metadata.getColumnCount()];
        var seen = new HashMap<String, Integer>();
        for (int i = 1; i <= labels.length; i++) {
            checkpoint.check();
            String label = metadata.getColumnLabel(i);
            Integer first = seen.putIfAbsent(label, i);
            if (first != null) {
                throw new SQLException("Duplicate column label '" + label + "' at positions " + first
                        + " and " + i + ". Use unique SQL aliases.");
            }
            labels[i - 1] = label;
        }
        var types = new Column[labels.length];
        for (int i = 1; i <= labels.length; i++) {
            types[i - 1] = type(metadata, i);
        }
        json.writeName("rows");
        json.writeStartArray();
        int count = 0;
        while (next(json, rows)) {
            if (count++ >= policy.maxRows()) throw new SQLException("PostgreSQL max-rows exceeded");
            json.writeStartObject();
            for (int i = 1; i <= labels.length; i++) {
                checkpoint.check();
                json.writeName(labels[i - 1]);
                value(json, rows, i, types[i - 1]);
            }
            json.writeEndObject();
        }
        json.writeEndArray();
    }

    private record Column(boolean array, String name) {}

    private Column type(ResultSetMetaData metadata, int index) throws Exception {
        checkpoint.check();
        boolean array = metadata.getColumnType(index) == Types.ARRAY;
        checkpoint.check();
        return new Column(array, metadata.getColumnTypeName(index));
    }

    private void value(JsonGenerator json, ResultSet rows, int i, Column column) throws Exception {
        checkpoint.check();
        // pgJDBC shares JDBC codes between bool and bit strings, and between
        // local and offset times. Select the conversion by PostgreSQL name.
        if (column.array()) {
            array(json, rows, i);
            return;
        }
        String type = column.name();
        if (type.equals("bytea")) {
            binary(json, rows, i);
            return;
        }
        Object value = switch (type) {
            case "bool", "boolean" -> rows.getBoolean(i);
            case "int2", "int4", "int8", "smallint", "integer", "bigint", "smallserial", "serial", "bigserial" ->
                    rows.getLong(i);
            case "numeric", "decimal" -> rows.getBigDecimal(i);
            case "float4", "real" -> rows.getFloat(i);
            case "float8", "double precision" -> rows.getDouble(i);
            case "date" -> rows.getObject(i, LocalDate.class);
            case "time" -> rows.getObject(i, LocalTime.class);
            case "timetz" -> rows.getObject(i, OffsetTime.class);
            case "timestamp" -> rows.getObject(i, LocalDateTime.class);
            case "timestamptz" -> rows.getObject(i, OffsetDateTime.class);
            case "uuid" -> rows.getObject(i, UUID.class);
            default -> rows.getString(i);
        };
        checkpoint.check();
        if (rows.wasNull()) {
            json.writeNull();
            return;
        }
        switch (value) {
            case null -> throw new SQLException("No driver value for non-null " + type + " at column " + i);
            case Boolean b -> json.writeBoolean(b);
            case Long n -> json.writeNumber(n);
            case java.math.BigDecimal n -> json.writeNumber(n);
            case Float n -> {
                if (!Float.isFinite(n)) throw new SQLException("Non-finite " + type);
                json.writeNumber(n);
            }
            case Double n -> {
                if (!Double.isFinite(n)) throw new SQLException("Non-finite " + type);
                json.writeNumber(n);
            }
            case LocalTime t -> json.writeString(DateTimeFormatter.ISO_LOCAL_TIME.format(t));
            case OffsetTime t -> json.writeString(DateTimeFormatter.ISO_OFFSET_TIME.format(t));
            case LocalDateTime t -> json.writeString(DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(t));
            case OffsetDateTime t -> json.writeString(t.toInstant().toString());
            case String text when type.equals("json") || type.equals("jsonb") -> structured(json, text);
            default -> json.writeString(value.toString());
        }
    }

    private void binary(JsonGenerator json, ResultSet rows, int i) throws Exception {
        json.flush();
        checkpoint.check();
        try (var source = rows.getBinaryStream(i)) {
            checkpoint.check();
            if (source == null) {
                if (!rows.wasNull()) throw new SQLException("No driver stream for non-null bytea at column " + i);
                json.writeNull();
                return;
            }
            var resource = resources.create(null, null, destination -> {
                var chunk = new byte[8192];
                while (true) {
                    checkpoint.checkIO();
                    int length = output.remaining < chunk.length ? (int) output.remaining + 1 : chunk.length;
                    int read = source.read(chunk, 0, length);
                    checkpoint.checkIO();
                    if (read < 0) return;
                    output.charge(read);
                    destination.write(chunk, 0, read);
                }
            });
            checkpoint.check();
            json.writeString(resource.reference());
        }
    }

    private void structured(JsonGenerator json, String text) throws Exception {
        try (var parser = JSON.createParser(ObjectReadContext.empty(), text)) {
            int depth = 0;
            do {
                checkpoint.check();
                var token = parser.nextToken();
                if (token == null) throw new SQLException("Incomplete JSON value");
                if (token.isStructStart()) depth++;
                if (token.isStructEnd()) depth--;
                if (token.isNumeric()) json.writeNumber(parser.getString());
                else json.copyCurrentEvent(parser);
            } while (depth > 0);
            if (parser.nextToken() != null) throw new SQLException("Trailing JSON value");
        }
    }

    private void array(JsonGenerator json, ResultSet rows, int i) throws Exception {
        var array = rows.getArray(i);
        if (array == null) {
            if (!rows.wasNull()) throw new SQLException("No driver value for non-null array at column " + i);
            json.writeNull();
            return;
        }
        try (AutoCloseable free = array::free) {
            checkpoint.check();
            try (var elements = array.getResultSet(); var owner = elements.getStatement()) {
                checkpoint.check();
                var type = type(elements.getMetaData(), 2);
                json.writeStartArray();
                while (next(json, elements)) value(json, elements, 2, type);
                json.writeEndArray();
            }
        }
    }

    private boolean next(JsonGenerator json, ResultSet rows) throws Exception {
        json.flush();
        checkpoint.check();
        boolean more = rows.next();
        checkpoint.check();
        return more;
    }

    long remaining() {
        return output.remaining;
    }

    private static final class Output extends ByteArrayOutputStream {
        private long remaining;

        Output(long limit) {
            remaining = limit;
        }

        void charge(int length) {
            if (length > remaining) throw new IllegalStateException("PostgreSQL max-result-bytes exceeded");
            remaining -= length;
        }

        @Override
        public void write(byte[] bytes, int offset, int length) {
            charge(length);
            if (length > Integer.MAX_VALUE - 8 - count) throw new IllegalStateException("JSON exceeds buffer capacity");
            super.write(bytes, offset, length);
        }

        @Override
        public void write(int value) {
            write(new byte[]{(byte) value}, 0, 1);
        }
    }
}
