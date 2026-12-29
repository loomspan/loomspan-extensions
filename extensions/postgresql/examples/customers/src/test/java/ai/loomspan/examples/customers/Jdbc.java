package ai.loomspan.examples.customers;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.*;
import java.lang.reflect.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import org.postgresql.Driver;
import org.postgresql.PGConnection;

/** One scripted physical operation, including calls after the logical caller has left. */
final class Jdbc {
    final List<String> events = new CopyOnWriteArrayList<>();
    final List<Object> binds = new ArrayList<>();
    final CountDownLatch entered = new CountDownLatch(1);
    final CountDownLatch release = new CountDownLatch(1);
    final CountDownLatch closed = new CountDownLatch(1);
    String url;
    Properties properties;
    String sql;
    int maxRows;
    SQLException failure;
    String hold;
    private final String[] columns;
    private final Object[][] data;
    private int cursor = -1;

    Jdbc(String columns, Object[]... data) {
        this.columns = columns.isEmpty() ? new String[0] : columns.split(" ");
        this.data = data;
        Driver.scripts.add(this::connect);
    }

    Jdbc() { this(""); }

    private void event(String name) {
        events.add(name);
        if (!name.equals(hold)) return;
        entered.countDown();
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (true) {
            try {
                if (!release.await(end - System.nanoTime(), TimeUnit.NANOSECONDS))
                    throw new AssertionError("JDBC gate never released");
                return;
            } catch (InterruptedException ignored) {
                events.add("interrupted");
            }
        }
    }

    private Connection connect(String url, Properties properties) {
        this.url = url;
        this.properties = properties;
        event("connect");
        return proxy(Connection.class, (db, method, args) -> switch (method.getName()) {
            case "unwrap" -> proxy(PGConnection.class, (pg, query, values) -> {
                assertThat(query.getName()).isEqualTo("getParameterStatus");
                assertThat(values).containsExactly("standard_conforming_strings");
                return "on";
            });
            case "prepareStatement" -> {
                sql = (String) args[0];
                event("prepare");
                yield proxy(PreparedStatement.class, this::statement);
            }
            case "abort", "rollback" -> { event(method.getName()); yield null; }
            case "close" -> { event("close"); closed.countDown(); yield null; }
            default -> throw new AssertionError(method);
        });
    }

    private Object statement(Object target, Method method, Object[] args) throws Exception {
        return switch (method.getName()) {
            case "setMaxRows" -> { maxRows = (int) args[0]; yield null; }
            case "setString", "setInt", "setLong", "setObject", "setBigDecimal", "setBinaryStream" -> {
                assertThat(args[0]).isEqualTo(binds.size() + 1);
                binds.add(args[1] instanceof InputStream stream ? stream.readAllBytes() : args[1]);
                yield null;
            }
            case "execute" -> {
                event("execute");
                if (failure != null) throw failure;
                yield columns.length > 0;
            }
            case "getLargeUpdateCount" -> 0L;
            case "getResultSet" -> proxy(ResultSet.class, this::result);
            case "cancel" -> { event("cancel"); yield null; }
            case "close" -> { event("statement.close"); yield null; }
            default -> throw new AssertionError(method);
        };
    }

    private Object result(Object target, Method method, Object[] args) {
        return switch (method.getName()) {
            case "getMetaData" -> proxy(ResultSetMetaData.class, (meta, getter, values) -> switch (getter.getName()) {
                case "getColumnCount" -> columns.length;
                case "getColumnType" -> Types.OTHER;
                case "getColumnLabel" -> columns[(int) values[0] - 1].split(":")[0];
                case "getColumnTypeName" -> columns[(int) values[0] - 1].split(":")[1];
                default -> throw new AssertionError(getter);
            });
            case "next" -> ++cursor < data.length;
            case "wasNull" -> false;
            case "getLong", "getString", "getBigDecimal" -> data[cursor][(int) args[0] - 1];
            case "getBinaryStream" -> new ByteArrayInputStream((byte[]) data[cursor][(int) args[0] - 1]) {
                @Override public int read(byte[] b, int off, int len) {
                    event("read");
                    return super.read(b, off, len);
                }
                @Override public void close() { event("stream.close"); }
            };
            case "close" -> { event("rows.close"); yield null; }
            default -> throw new AssertionError(method);
        };
    }

    void completed() {
        assertThat(events).containsOnlyOnce("connect", "prepare", "execute", "statement.close", "close")
                .doesNotContain("rollback");
        if (failure == null && columns.length > 0) assertThat(events).containsOnlyOnce("rows.close");
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
