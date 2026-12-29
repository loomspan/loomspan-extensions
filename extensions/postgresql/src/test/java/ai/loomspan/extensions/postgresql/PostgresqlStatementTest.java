package ai.loomspan.extensions.postgresql;

import static ai.loomspan.extensions.postgresql.Fixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import ai.loomspan.api.SkillResource;
import ai.loomspan.api.SkillResources;
import ai.loomspan.api.extensions.v1.SkillExecutorInvocation;
import java.io.*;
import java.util.ArrayList;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.postgresql.PGConnection;
import org.postgresql.util.PGobject;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

class PostgresqlStatementTest {
    private final PreparedStatement statement = mock(PreparedStatement.class);

    private static SkillExecutorInvocation request(Object sql, Map<String, Object> input) {
        var leaf = new HashMap<String, Object>();
        leaf.put("connection", "crm");
        leaf.put("sql", sql);
        var invocation = invocation(leaf, consumer(entry()), Map.of("sql", "DROP TABLE t", "late", 7));
        when(invocation.input()).thenReturn(input);
        return invocation;
    }

    private void configure(Connection connection, String mode) throws SQLException {
        var pg = mock(PGConnection.class);
        when(connection.unwrap(PGConnection.class)).thenReturn(pg);
        when(pg.getParameterStatus("standard_conforming_strings")).thenReturn(mode);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
    }

    private static void prepareAndBind(Connection connection, SkillExecutorInvocation request) throws Exception {
        var sql = new PostgresqlStatement(connection, request);
        try (sql; var prepared = sql.prepare()) {
            sql.bind(prepared, () -> {});
        }
    }

    private void reject(SkillExecutorInvocation invocation, String... messages) throws SQLException {
        var connection = mock(Connection.class);
        configure(connection, "on");
        assertThatThrownBy(() -> prepareAndBind(connection, invocation))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContainingAll(messages);
        verify(connection).unwrap(PGConnection.class);
        verifyNoMoreInteractions(connection, statement);
    }

    @Test
    void rejectsBeforePreparation() throws Exception {
        reject(invocation(Map.of(), consumer(entry()), Map.of("sql", "SELECT 1")), "sql");
        for (Object sql : new Object[]{null, 4, "", " ", "-- nothing", "/**/;", "; SELECT 1",
                "SELECT 1; /* ... */ SELECT 2", "SELECT '", "SELECT E'\\'", "SELECT \"",
                "SELECT /* /* */", "SELECT $$x", "SELECT $t$x$T$", "SELECT $1", "SELECT $12",
                "SELECT :user.name"}) {
            reject(request(sql, Map.of("sql", "SELECT 1", "user", Map.of("name", "Ada"))), "sql");
        }
        reject(request("SELECT :x, :late", Map.of("x", 1, "Late", 2)), ":late");
        reject(request("SELECT :x", Map.of("X", 1)), ":x");
    }

    @ParameterizedTest
    @ValueSource(strings = {"BEGIN", "START TRANSACTION", "END", "COMMIT", "ABORT", "ROLLBACK",
            "ROLLBACK TO", "ROLLBACK TO SAVEPOINT", "SAVEPOINT", "RELEASE", "RELEASE SAVEPOINT",
            "PREPARE TRANSACTION", "COMMIT PREPARED", "ROLLBACK PREPARED",
            "SET TRANSACTION", "SET LOCAL TRANSACTION", "SET SESSION TRANSACTION",
            "SET SESSION CHARACTERISTICS AS TRANSACTION",
            "SET LOCAL SESSION CHARACTERISTICS AS TRANSACTION",
            "SET SESSION SESSION CHARACTERISTICS AS TRANSACTION"})
    void rejectsTransactionControl(String command) throws Exception {
        String sql = "-- leading\r\n/* nested /* */ */ " + command.charAt(0)
                + command.substring(1).toLowerCase(Locale.ROOT).replace(" ", "/*gap*/") + " example";
        reject(request(sql, Map.of()), "Unsupported " + command + " because", "separate JDBC connection");
    }

    @ParameterizedTest
    @ValueSource(strings = {"name", "identifier ? 'x'; DELETE FROM t; --"})
    void bindsFinalInput(String key) throws Exception {
        var jdbc = new ControlledJdbc();
        var invocation = request("SELECT :doc?:key, :customerId::uuid, CAST(:customerId AS uuid)",
                Map.of("doc", Map.of("name", "Ada"), "key", key,
                        "customerId", "2adfca0c-424e-47e6-b406-310846ffbafb", "sql", "COMMIT"));
        try (var connection = jdbc.open(() -> ConnectionSettings.resolve(invocation, DEFAULTS))) {
            configure(connection, "on");
            prepareAndBind(connection, invocation);
            assertThat(jdbc.calls.getFirst().settings.getProperty("stringtype")).isEqualTo("unspecified");
            verify(connection).prepareStatement("SELECT ? ?? ?, ?::uuid, CAST(? AS uuid)");
            var order = inOrder(statement);
            var doc = ArgumentCaptor.forClass(PGobject.class);
            order.verify(statement).setObject(eq(1), doc.capture());
            assertThat(doc.getValue().getType()).isEqualTo("jsonb");
            assertThat(doc.getValue().getValue()).isEqualTo("{\"name\":\"Ada\"}");
            order.verify(statement).setString(2, key);
            order.verify(statement).setString(3, "2adfca0c-424e-47e6-b406-310846ffbafb");
            order.verify(statement).setString(4, "2adfca0c-424e-47e6-b406-310846ffbafb");
            order.verify(statement).close();
            verifyNoMoreInteractions(statement);
            assertThat(jdbc.outstanding()).isOne();
        }
        assertThat(jdbc.closes.get()).isOne();
    }

    @Test
    void bindsRenamedScalarsWithoutInference() throws Exception {
        var connection = mock(Connection.class);
        configure(connection, "off");
        var input = new HashMap<String, Object>();
        input.put("Key", "2025-10-31");
        input.put("key", "00042");
        input.put("_β2", "resource://case");
        input.put("nothing", null);
        input.put("flag", true);
        input.put("b", (byte) 127);
        input.put("s", (short) 300);
        input.put("i", 100000);
        input.put("l", 9007199254740993L);
        input.put("f", 1.5f);
        input.put("d", 2.25d);
        input.put("big", new BigInteger("99999999999999999999999"));
        var decimal = new BigDecimal("0.000000000000000000000000000000001234567890");
        input.put("decimal", decimal);
        prepareAndBind(connection, request("SELECT '\\'?:fake;', attributes ? :Key, :key, :_β2, :nothing,"
                + " :flag, :b, :s, :i, :l, :f, :d, :big, :decimal", input));
        verify(connection).prepareStatement("SELECT '\\'?:fake;', attributes ?? ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?");
        var order = inOrder(statement);
        order.verify(statement).setString(1, "2025-10-31");
        order.verify(statement).setString(2, "00042");
        order.verify(statement).setString(3, "resource://case");
        order.verify(statement).setNull(4, Types.NULL);
        order.verify(statement).setBoolean(5, true);
        order.verify(statement).setShort(6, (short) 127);
        order.verify(statement).setShort(7, (short) 300);
        order.verify(statement).setInt(8, 100000);
        order.verify(statement).setLong(9, 9007199254740993L);
        order.verify(statement).setFloat(10, 1.5f);
        order.verify(statement).setDouble(11, 2.25d);
        order.verify(statement).setBigDecimal(12, new BigDecimal("99999999999999999999999"));
        order.verify(statement).setBigDecimal(13, decimal);
        order.verify(statement).close();
        verifyNoMoreInteractions(statement);
    }

    @Test
    void structuredValuesEachOccupyOnePosition() throws Exception {
        var connection = mock(Connection.class);
        configure(connection, "on");
        var array = Arrays.asList("a\"\\\n", null, new BigInteger("99999999999999999999999"),
                new BigDecimal("123.45678901234567890123456789"));
        var doc = Map.of("key.with.dots", array);
        prepareAndBind(connection, request("SELECT :obj, :array, :empty, :list",
                Map.of("obj", doc, "array", array, "empty", Map.of(), "list", List.of())));
        verify(connection).prepareStatement("SELECT ?, ?, ?, ?");
        var values = ArgumentCaptor.forClass(PGobject.class);
        for (int i = 1; i <= 4; i++) {
            verify(statement).setObject(eq(i), values.capture());
        }
        var mapper = JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
        assertThat(values.getAllValues()).allSatisfy(value -> assertThat(value.getType()).isEqualTo("jsonb"))
                .extracting(value -> mapper.readValue(value.getValue(), Object.class))
                .containsExactly(doc, array, Map.of(), List.of());
        verify(statement).close();
        verifyNoMoreInteractions(statement);
    }

    @Test
    void nativeQuestionMarkNeverBinds() throws Exception {
        var connection = mock(Connection.class);
        configure(connection, "on");
        prepareAndBind(connection, request("SELECT * FROM t WHERE id = ?", Map.of("id", 42)));
        verify(connection).prepareStatement("SELECT * FROM t WHERE id = ??");
        verify(statement).close();
        verifyNoMoreInteractions(statement);
    }

    @ParameterizedTest
    @ValueSource(strings = {"prepare", "setter", "unsupported"})
    void preservesFailureAndOwnership(String failure) throws Exception {
        var connection = mock(Connection.class);
        configure(connection, "on");
        var error = new SQLException("failure", "22003");
        if (failure.equals("prepare")) {
            when(connection.prepareStatement(anyString())).thenThrow(error);
        } else if (failure.equals("setter")) {
            doThrow(error).when(statement).setInt(2, 2);
        }
        var invocation = request("SELECT :a, :b", Map.of("a", 1, "b", failure.equals("unsupported") ? new Object() : 2));
        var thrown = catchThrowable(() -> prepareAndBind(connection, invocation));
        if (failure.equals("unsupported")) {
            assertThat(thrown).isInstanceOf(IllegalArgumentException.class).hasMessageContaining(":b");
        } else {
            assertThat(thrown).isSameAs(error);
            assertThat(error.getSQLState()).isEqualTo("22003");
        }
        verify(connection).unwrap(PGConnection.class);
        verify(connection).prepareStatement("SELECT ?, ?");
        if (!failure.equals("prepare")) {
            verify(statement).setInt(1, 1);
            if (failure.equals("setter")) {
                verify(statement).setInt(2, 2);
            }
            verify(statement).close();
        }
        verifyNoMoreInteractions(connection, statement);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void binaryInputs(boolean delayed) throws Exception {
        var connection = mock(Connection.class);
        configure(connection, "on");
        var handle = mock(SkillResource.class);
        var resources = mock(SkillResources.class);
        var readers = new ArrayList<InputStream>();
        var bytes = new byte[]{0, -1, 15};
        when(handle.getInputStream()).thenAnswer(call -> {
            var reader = spy(new ByteArrayInputStream(bytes));
            readers.add(reader);
            return reader;
        });
        var pending = new ArrayList<InputStream>();
        doAnswer(call -> {
            InputStream reader = call.getArgument(1);
            if (delayed) pending.add(reader);
            else assertThat(reader.readAllBytes()).containsExactly(bytes);
            return null;
        }).when(statement).setBinaryStream(anyInt(), any(InputStream.class));
        var descriptor = Map.of("$resource", "ref://one", "filename", "a");
        when(resources.resolve("ref://one")).thenReturn(handle);
        when(resources.resolve(descriptor)).thenReturn(handle);
        when(resources.resolve(handle)).thenReturn(handle);
        var inputs = new HashMap<String, Object>(Map.of("direct", handle, "renamed", "ref://one",
                "copy", "ref://one", "selected", descriptor, "caption", "ref://one", "extra", "ref://unused"));
        inputs.put("nil", null);
        var request = request("SELECT :direct, :renamed, :renamed, :copy, :selected, :caption, :nil", inputs);
        request.skillConfig().put("binary_parameters", List.of("direct", "renamed", "copy", "selected", "nil", "extra"));
        when(request.resources()).thenReturn(resources);
        try (var sql = new PostgresqlStatement(connection, request); var prepared = sql.prepare()) {
            sql.bind(prepared, () -> {});
            prepared.execute();
            for (var reader : pending) {
                assertThat(reader.read()).isZero();
                assertThat(reader.readAllBytes()).containsExactly(-1, 15);
            }
            assertThat(readers).hasSize(5);
            for (var reader : readers) verify(reader, never()).close();
        }
        verify(resources).resolve(handle);
        verify(resources).resolve(descriptor);
        verify(resources, times(3)).resolve("ref://one");
        verifyNoMoreInteractions(resources);
        for (int i = 1; i <= 5; i++) verify(statement).setBinaryStream(eq(i), any(InputStream.class));
        verify(statement).setString(6, "ref://one");
        verify(statement).setNull(7, Types.NULL);
        for (var reader : readers) verify(reader).close();
    }

    @Test
    void directAndOutputOnlyHandle() throws Exception {
        var connection = mock(Connection.class);
        configure(connection, "on");
        var handle = mock(SkillResource.class);
        doAnswer(call -> {
            assertThat(call.<InputStream>getArgument(1).read()).isEqualTo(-1);
            return null;
        }).when(statement).setBinaryStream(eq(1), any(InputStream.class));
        for (int call = 0; call < 2; call++) {
            var reader = spy(new ByteArrayInputStream(new byte[0]));
            when(handle.getInputStream()).thenReturn(reader);
            prepareAndBind(connection, request("SELECT :file", Map.of("file", handle)));
            verify(reader).read();
            verify(reader).close();
        }
        verify(statement, times(2)).setBinaryStream(eq(1), any(InputStream.class));
        verify(handle, never()).contentLength();
    }

    @Test
    void malformedBinaryList() throws Exception {
        for (Object names : new Object[]{null, "a", List.of(" "), List.of(42)}) {
            var request = request("SELECT :a", Map.of("a", 1));
            request.skillConfig().put("binary_parameters", names);
            reject(request, "binary_parameters");
        }
        var missing = request("SELECT :a", Map.of());
        missing.skillConfig().put("binary_parameters", List.of("a"));
        reject(missing, ":a");
    }

    @ParameterizedTest
    @ValueSource(strings = {"resolve", "open", "setter"})
    void closeAllAfterFailure(String stage) throws Exception {
        var connection = mock(Connection.class);
        configure(connection, "on");
        var resources = mock(SkillResources.class);
        var handle = mock(SkillResource.class);
        var first = mock(InputStream.class);
        var second = mock(InputStream.class);
        var third = mock(InputStream.class);
        doThrow(new IOException("close")).when(first).close();
        when(handle.getInputStream()).thenReturn(first, second, third);
        when(resources.resolve("ref://bad")).thenReturn(handle);
        var error = new IllegalStateException(stage);
        switch (stage) {
            case "resolve" -> when(resources.resolve("ref://bad")).thenThrow(error);
            case "open" -> when(handle.getInputStream()).thenReturn(first, second).thenThrow(error);
            case "setter" -> doThrow(error).when(statement).setBinaryStream(eq(3), any(InputStream.class));
        }
        var request = request("SELECT :a, :a, :b", Map.of("a", handle, "b", "ref://bad"));
        request.skillConfig().put("binary_parameters", List.of("b"));
        when(request.resources()).thenReturn(resources);
        assertThatThrownBy(() -> prepareAndBind(connection, request)).isSameAs(error);
        assertThat(error.getSuppressed()).extracting(Throwable::getMessage).containsExactly("close");
        verify(first).close();
        verify(second).close();
        if (stage.equals("setter")) verify(third).close();
        verify(statement, never()).execute();
        verify(statement).close();
    }
}
