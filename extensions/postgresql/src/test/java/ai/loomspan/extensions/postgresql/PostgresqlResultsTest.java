package ai.loomspan.extensions.postgresql;

import static ai.loomspan.extensions.postgresql.Fixtures.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import ai.loomspan.api.ResourceWriter;
import ai.loomspan.api.SkillResource;
import ai.loomspan.api.SkillResources;
import java.io.*;
import java.util.ArrayList;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.sql.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.postgresql.PGConnection;
import org.postgresql.util.PGobject;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

class PostgresqlResultsTest {
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final SkillResources resources = mock(SkillResources.class);
    private final JsonMapper mapper = JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();

    private ResultSet rows(int count, String... names) throws Exception {
        var rows = mock(ResultSet.class);
        var meta = mock(ResultSetMetaData.class);
        when(rows.getMetaData()).thenReturn(meta);
        when(meta.getColumnCount()).thenReturn(names.length);
        for (int i = 1; i <= names.length; i++) {
            when(meta.getColumnLabel(i)).thenReturn(names[i - 1]);
            when(meta.getColumnTypeName(i)).thenReturn("text");
        }
        var left = new AtomicInteger(count);
        when(rows.next()).thenAnswer(call -> left.getAndDecrement() > 0);
        when(statement.execute()).thenReturn(true);
        when(statement.getResultSet()).thenReturn(rows);
        return rows;
    }

    private String execute(int cap, long bytes, long binary) throws Exception {
        var results = new PostgresqlResults(bounds(cap, bytes), resources, () -> {});
        String json = results.execute(statement);
        assertThat(bytes - results.remaining()).isEqualTo(json.getBytes(UTF_8).length + binary);
        return json;
    }

    @Test
    void envelopes() throws Exception {
        for (int size : new int[]{0, 1, 3}) {
            var rows = rows(size, "Id", "id");
            when(rows.getString(1)).thenReturn("one");
            when(rows.getString(2)).thenReturn("two");
            String row = "{\"Id\":\"one\",\"id\":\"two\"}";
            assertThat(execute(3, 500, 0)).isEqualTo("{\"rows\":["
                    + String.join(",", java.util.Collections.nCopies(size, row)) + "]}");
            verify(rows).close();

            var duplicate = rows(size, "Id", "id", "Id");
            assertThatThrownBy(() -> execute(3, 500, 0)).hasMessageContainingAll("Id", "1 and 3", "unique SQL aliases");
            verify(duplicate, never()).next();
            verify(duplicate).close();
        }
        when(statement.execute()).thenReturn(false);
        when(statement.getLargeUpdateCount()).thenReturn(0L, 3000000000L, -1L);
        assertThat(execute(1, 50, 0)).isEqualTo("{\"affectedRows\":0}");
        assertThat(execute(1, 50, 0)).isEqualTo("{\"affectedRows\":3000000000}");
        assertThatThrownBy(() -> execute(1, 50, 0)).hasMessageContaining("update count");
    }

    @Test
    void exactLimits() throws Exception {
        for (boolean query : new boolean[]{true, false}) {
            long length = 0;
            for (int attempt = 0; attempt < 3; attempt++) {
                if (query) {
                    var rows = rows(2, "é\"\n");
                    when(rows.getString(1)).thenReturn("δ\t\\🌍");
                } else {
                    when(statement.execute()).thenReturn(false);
                }
                if (attempt < 2) {
                    String json = execute(2, attempt == 0 ? 500 : length, 0);
                    length = json.getBytes(UTF_8).length;
                    if (query) assertThat(mapper.readTree(json).get("rows").get(1).get("é\"\n").asString()).isEqualTo("δ\t\\🌍");
                } else {
                    long tooSmall = length - 1;
                    assertThatThrownBy(() -> execute(2, tooSmall, 0)).hasMessageContaining("max-result-bytes");
                }
            }
        }
        var excess = rows(1000, "key");
        when(excess.getString(1)).thenReturn("v");
        assertThatThrownBy(() -> execute(4, 500, 0)).hasMessageContaining("max-rows");
        verify(excess, times(5)).next();
        verify(excess, times(4)).getString(1);
        verify(excess).close();

        for (int length : new int[]{100, 100000}) {
            var oversized = rows(1000, "x");
            when(oversized.getString(1)).thenReturn("x".repeat(length));
            assertThatThrownBy(() -> execute(10, 50, 0)).hasMessageContaining("max-result-bytes");
            verify(oversized).next();
            verify(oversized).close();
        }
    }

    private ResultSet column(String type) throws Exception {
        var rows = rows(1, "x");
        when(rows.getMetaData().getColumnTypeName(1)).thenReturn(type);
        return rows;
    }

    private String single() throws Exception {
        String json = execute(1, 4096, 0);
        return json.substring("{\"rows\":[{\"x\":".length(), json.length() - 3);
    }

    @Test
    void mappedValues() throws Exception {
        for (var text : List.of("  x ", "", "00123", "false", "{\"n\":42}")) {
            for (String type : List.of("text", "bpchar", "varchar", "custom", "bit", "array")) {
                var rows = column(type);
                when(rows.getString(1)).thenReturn(text);
                assertThat(mapper.readTree(single()).asString()).isEqualTo(text);
            }
        }
        for (boolean value : new boolean[]{true, false}) {
            when(column("bool").getBoolean(1)).thenReturn(value);
            assertThat(single()).isEqualTo(Boolean.toString(value));
        }
        when(column("int8").getLong(1)).thenReturn(Long.MAX_VALUE);
        assertThat(single()).isEqualTo("9223372036854775807");
        for (String type : List.of("numeric", "decimal")) {
            var number = new BigDecimal("12345678901234567890.000000000123456789");
            when(column(type).getBigDecimal(1)).thenReturn(number);
            assertThat(single()).isEqualTo(number.toString());
        }
        when(column("float4").getFloat(1)).thenReturn(1.2345678f);
        assertThat(single()).isEqualTo("1.2345678");
        when(column("float8").getDouble(1)).thenReturn(Math.PI);
        assertThat(single()).isEqualTo(Double.toString(Math.PI));
        when(column("date").getObject(1, LocalDate.class)).thenReturn(LocalDate.of(2026, 2, 3));
        assertThat(single()).isEqualTo("\"2026-02-03\"");
        when(column("time").getObject(1, LocalTime.class)).thenReturn(LocalTime.NOON);
        assertThat(single()).isEqualTo("\"12:00:00\"");
        when(column("timetz").getObject(1, OffsetTime.class)).thenReturn(OffsetTime.parse("12:00:00.123456-03:30"));
        assertThat(single()).isEqualTo("\"12:00:00.123456-03:30\"");
        when(column("timestamp").getObject(1, LocalDateTime.class)).thenReturn(LocalDateTime.parse("2026-01-01T01:00:00.000001"));
        assertThat(single()).isEqualTo("\"2026-01-01T01:00:00.000001\"");
        when(column("timestamptz").getObject(1, OffsetDateTime.class)).thenReturn(OffsetDateTime.parse("2026-01-01T01:00:00.000001+02:00"));
        assertThat(single()).isEqualTo("\"2025-12-31T23:00:00.000001Z\"");
        var uuid = UUID.fromString("550E8400-E29B-41D4-A716-446655440000");
        when(column("uuid").getObject(1, UUID.class)).thenReturn(uuid);
        assertThat(single()).isEqualTo("\"550e8400-e29b-41d4-a716-446655440000\"");

        for (String type : List.of("bool", "float4", "int8", "numeric", "text", "unknown", "date", "uuid", "jsonb")) {
            when(column(type).wasNull()).thenReturn(true);
            assertThat(single()).isEqualTo("null");
        }
        column("unknown");
        assertThatThrownBy(this::single).hasMessageContaining("non-null unknown");
        when(column("float4").getFloat(1)).thenReturn(Float.NaN);
        assertThatThrownBy(this::single).hasMessageContaining("Non-finite");
        when(column("float8").getDouble(1)).thenReturn(Double.NEGATIVE_INFINITY);
        assertThatThrownBy(this::single).hasMessageContaining("Non-finite");
        var failed = column("numeric");
        var cause = new SQLException("conversion");
        when(failed.getBigDecimal(1)).thenThrow(cause);
        assertThatThrownBy(this::single).isSameAs(cause);
        verify(failed, never()).getString(1);
        verify(failed).close();
    }

    private ResultSet array(ResultSet parent, int index, String type, int length) throws Exception {
        when(parent.getMetaData().getColumnType(index)).thenReturn(Types.ARRAY);
        var array = mock(Array.class);
        when(parent.getArray(index)).thenReturn(array);
        var elements = mock(ResultSet.class);
        var owner = mock(Statement.class);
        when(array.getResultSet()).thenReturn(elements);
        when(elements.getStatement()).thenReturn(owner);
        var metadata = mock(ResultSetMetaData.class);
        when(elements.getMetaData()).thenReturn(metadata);
        when(metadata.getColumnTypeName(2)).thenReturn(type);
        var left = new AtomicInteger(length);
        when(elements.next()).thenAnswer(call -> left.getAndDecrement() > 0);
        when(elements.getInt(1)).thenReturn(-5, -4, -3);
        return elements;
    }

    @Test
    void structuredValues() throws Exception {
        for (String type : List.of("json", "jsonb")) {
            for (String value : List.of("null", "false", "123.456789012345678901", "\"x\"", "{\"a\":[null,1]}", "[true]")) {
                when(column(type).getString(1)).thenReturn("  " + value + " ");
                assertThat(single()).isEqualTo(value);
            }
            for (String invalid : List.of("", "[", "null true", "not-json")) {
                when(column(type).getString(1)).thenReturn(invalid);
                assertThatThrownBy(this::single).isInstanceOf(Exception.class);
            }
        }
        var nil = column("_int4");
        when(nil.getMetaData().getColumnType(1)).thenReturn(Types.ARRAY);
        when(nil.wasNull()).thenReturn(true);
        assertThat(single()).isEqualTo("null");
        array(column("_int4"), 1, "int4", 0);
        assertThat(single()).isEqualTo("[]");
        for (boolean fail : new boolean[]{false, true}) {
            var rows = column("_int4");
            var outer = array(rows, 1, "_int4", 1);
            var inner = array(outer, 2, "int4", 3);
            when(inner.wasNull()).thenReturn(false, true, false);
            if (fail) {
                when(inner.getLong(2)).thenReturn(3L).thenThrow(new SQLException("element"));
                assertThatThrownBy(this::single).hasMessage("element");
            } else {
                when(inner.getLong(2)).thenReturn(3L, 0L, 2L);
                String result = single();
                assertThat(result).isEqualTo("[[3,null,2]]");
                var request = invocation(Map.of("sql", "SELECT :a"), Map.of(), Map.of());
                Object decoded = mapper.readValue(result, Object.class);
                when(request.input()).thenReturn(Map.of("a", decoded));
                var db = mock(Connection.class);
                var pg = mock(PGConnection.class);
                when(db.unwrap(PGConnection.class)).thenReturn(pg);
                try (var binder = new PostgresqlStatement(db, request)) {
                    binder.bind(statement, () -> {});
                }
                var capture = ArgumentCaptor.forClass(PGobject.class);
                verify(statement).setObject(eq(1), capture.capture());
                assertThat(capture.getValue().getType()).isEqualTo("jsonb");
                assertThat(capture.getValue().getValue()).isEqualTo(result);
            }
            verify(rows.getArray(1)).free();
            verify(outer.getArray(2)).free();
            for (var elements : List.of(outer, inner)) {
                verify(elements).close();
                verify(elements.getStatement()).close();
                verify(elements, never()).getInt(1);
            }
        }
    }

    private final List<byte[]> payloads = new ArrayList<>();

    private void recordResources() throws Exception {
        when(resources.create(isNull(), isNull(), any(ResourceWriter.class))).thenAnswer(call -> {
            var destination = spy(new ByteArrayOutputStream());
            call.<ResourceWriter>getArgument(2).write(destination);
            verify(destination, never()).close();
            payloads.add(destination.toByteArray());
            var handle = mock(SkillResource.class);
            when(handle.reference()).thenReturn("ref://" + payloads.size());
            return handle;
        });
    }

    @Test
    void binaryBudget() throws Exception {
        recordResources();
        byte[] data = new byte[9000];
        data[8999] = -1;
        String expected = "{\"rows\":[{\"x\":\"ref://1\"},{\"x\":\"ref://2\"},{\"x\":null}]}";
        long exact = expected.getBytes(UTF_8).length + data.length;
        for (long limit : new long[]{exact, exact - 1}) {
            payloads.clear();
            var rows = rows(3, "x");
            when(rows.getMetaData().getColumnTypeName(1)).thenReturn("bytea");
            var full = spy(new ByteArrayInputStream(data));
            var empty = spy(new ByteArrayInputStream(new byte[0]));
            when(rows.getBinaryStream(1)).thenReturn(full, empty, null);
            when(rows.wasNull()).thenReturn(true);
            if (limit == exact) assertThat(execute(3, limit, data.length)).isEqualTo(expected);
            else assertThatThrownBy(() -> execute(3, limit, data.length)).hasMessageContaining("max-result-bytes");
            assertThat(payloads).hasSize(2);
            assertThat(payloads.getFirst()).containsExactly(data);
            assertThat(payloads.getLast()).isEmpty();
            verify(full).close();
            verify(empty).close();
            verify(rows).close();
        }
        var nested = array(column("_bytea"), 1, "bytea", 1);
        when(nested.getBinaryStream(2)).thenReturn(new ByteArrayInputStream(new byte[]{7}));
        assertThat(execute(1, Long.MAX_VALUE, 1)).isEqualTo("{\"rows\":[{\"x\":[\"ref://3\"]}]}");
        assertThat(payloads.getLast()).containsExactly(7);
    }

    @Test
    void sharedBudgetStopsEitherDestination() throws Exception {
        recordResources();
        int prefix = "{\"rows\":[{\"x\"".getBytes(UTF_8).length;
        for (int allowance : new int[]{0, 5, 6}) {
            var source = spy(new ByteArrayInputStream(new byte[6]));
            var rows = column("bytea");
            when(rows.getBinaryStream(1)).thenReturn(source);
            assertThatThrownBy(() -> execute(1, prefix + allowance, 0)).hasMessageContaining("max-result-bytes");
            verify(source).read(any(byte[].class), eq(0), eq(allowance + 1));
            if (allowance < 6) {
                verify(source, times(1)).read(any(byte[].class), anyInt(), anyInt());
                assertThat(payloads).isEmpty();
                verify(rows, times(1)).next();
            } else assertThat(payloads).hasSize(1);
            verify(source).close();
            verify(rows).close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"access", "source", "writer", "session limit"})
    void binaryFailure(String stage) throws Exception {
        var rows = column("bytea");
        var source = mock(InputStream.class);
        when(rows.getBinaryStream(1)).thenReturn(source);
        var failure = new IOException(stage);
        when(source.read(any(byte[].class), anyInt(), anyInt())).thenReturn(3, 2, -1);
        if (stage.equals("source")) {
            when(source.read(any(byte[].class), anyInt(), anyInt())).thenReturn(3).thenThrow(failure);
        }
        var target = mock(OutputStream.class);
        if (stage.equals("writer") || stage.equals("session limit")) {
            doNothing().doThrow(failure).when(target).write(any(byte[].class), anyInt(), anyInt());
        }
        when(resources.create(isNull(), isNull(), any(ResourceWriter.class))).thenAnswer(call -> {
            if (stage.equals("access")) throw failure;
            call.<ResourceWriter>getArgument(2).write(target);
            throw new AssertionError();
        });
        assertThatThrownBy(() -> execute(3, 10000, 0)).isSameAs(failure);
        verify(source, times(stage.equals("access") ? 0 : 2)).read(any(byte[].class), anyInt(), anyInt());
        verify(target, never()).close();
        verify(source).close();
        verify(rows).next();
        verify(rows).close();
    }
}
