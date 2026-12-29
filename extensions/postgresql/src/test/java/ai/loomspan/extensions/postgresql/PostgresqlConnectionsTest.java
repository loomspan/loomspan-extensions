package ai.loomspan.extensions.postgresql;

import static ai.loomspan.extensions.postgresql.Fixtures.*;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import ai.loomspan.api.ResourceWriter;
import ai.loomspan.api.SkillResource;
import ai.loomspan.api.SkillResources;
import java.io.*;
import java.sql.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

@Timeout(30)
class PostgresqlConnectionsTest {
    private final AtomicLong clock = new AtomicLong();
    private final ControlledJdbc jdbc = new ControlledJdbc();
    private final ExecutorService callers = Executors.newVirtualThreadPerTaskExecutor();
    private final List<Gate> gates = new ArrayList<>();
    private PostgresqlConnections manager;

    @ParameterizedTest
    @CsvSource({"10000,10485760,10001,20971520", "2,43,3,86", "2147483647,9223372036854775807,2147483647,9223372036854775807"})
    void statementBounds(int rows, long bytes, int expectedRows, String expectedBuffer) throws Exception {
        var policy = bounds(rows, bytes);
        manager = new PostgresqlConnections(policy, clock::get, jdbc::connect);
        for (String reason : List.of("maxResultBuffer exceeded", "communication error")) {
            var failure = new SQLException(reason, "08S01");
            jdbc.onEvent = (call, event) -> {
                if (event.equals("execute")) throw failure;
            };
            var request = new Request("app:test");
            assertThatThrownBy(() -> manager.run(request.invocation, (db, statement, checkpoint) ->
                    new PostgresqlResults(policy, request.invocation.resources(), checkpoint).execute(statement)))
                    .isSameAs(failure).hasMessage(reason);
            assertThat(failure.getSQLState()).isEqualTo("08S01");
            var call = jdbc.calls.getLast();
            assertThat(call.settings).containsEntry("maxResultBuffer", expectedBuffer);
            verify(call.connection, never()).setAutoCommit(anyBoolean());
            verify(call.connection).prepareStatement("SELECT ?, ?");
            var order = inOrder(call.statement);
            order.verify(call.statement).setMaxRows(expectedRows);
            order.verify(call.statement).execute();
            order.verify(call.statement).close();
            verifyNoInteractions(call.rows);
            assertThat(call.events).containsOnlyOnce("execute", "closed");
        }
        assertThat(jdbc.calls).hasSize(2);
    }

    private void limits(int engine, int app) {
        manager = new PostgresqlConnections(new PostgresqlPolicy(engine, app,
                Duration.ofSeconds(5), Duration.ofSeconds(30), 10000, 10485760,
                Set.of("verify-full", "disable")), clock::get, jdbc::connect);
    }

    @AfterEach
    void drain() throws Exception {
        gates.forEach(Gate::release);
        if (manager != null) manager.close();
        callers.shutdownNow();
        assertThat(callers.awaitTermination(5, SECONDS)).isTrue();
        if (manager != null) {
            var lock = (java.util.concurrent.locks.ReentrantLock) field("lock");
            org.awaitility.Awaitility.await().pollInterval(Duration.ofMillis(5)).untilAsserted(() -> {
                lock.lock();
                try {
                    assertThat((Set<?>) field("active")).isEmpty();
                    assertThat((Map<?, ?>) field("counts")).isEmpty();
                } finally {
                    lock.unlock();
                }
            });
        }
        assertThat(jdbc.outstanding()).isZero();
    }

    private Object field(String name) throws Exception {
        var f = PostgresqlConnections.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(manager);
    }

    private Gate gate() {
        var gate = new Gate();
        gates.add(gate);
        return gate;
    }

    private static class Gate {
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch open = new CountDownLatch(1);

        void hold() {
            entered.countDown();
            while (true) {
                try {
                    if (!open.await(10, SECONDS)) throw new AssertionError("gate timed out");
                    return;
                } catch (InterruptedException ignored) {
                    // Simulate a driver that continues physical work after interruption.
                }
            }
        }

        void await() throws Exception {
            assertThat(entered.await(5, SECONDS)).isTrue();
        }

        void release() {
            open.countDown();
        }
    }

    private Future<String> submit(Request request) {
        return callers.submit(() -> manager.run(request.invocation, (connection, statement, checkpoint) -> {
            checkpoint.check();
            statement.execute();
            checkpoint.check();
            try (var rows = statement.getResultSet()) {
                rows.next();
                checkpoint.check();
                jdbc.event(connection, "process");
                checkpoint.check();
                return "ok";
            }
        }));
    }

    private void success(Future<String> call) throws Exception {
        assertThat(call.get(5, SECONDS)).isEqualTo("ok");
    }

    private Throwable failure(Future<?> call) {
        var error = catchThrowable(() -> call.get(5, SECONDS));
        assertThat(error).isInstanceOf(ExecutionException.class);
        return error.getCause();
    }

    private void waiting(Request request, int attempts) throws Exception {
        assertThat(request.polls.await(5, SECONDS)).isTrue();
        assertThat(jdbc.calls).hasSize(attempts);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void acquisitionCutoff(boolean engine) throws Exception {
        limits(engine ? 1 : 2, engine ? 2 : 1);
        Gate slow = gate(), connect = gate(), close = gate();
        jdbc.onEvent = (call, event) -> {
            if (event.equals("execute")) slow.hold();
            if (call.settings.getProperty("user").equals("late")) {
                if (event.equals("connect")) connect.hold();
                if (event.equals("close")) close.hold();
            }
        };
        var first = submit(new Request("a:first"));
        slow.await();
        var late = new Request("a:late", "crm", "late");
        var call = submit(late);
        waiting(late, 1);
        clock.set(SECONDS.toNanos(4));
        slow.release();
        success(first);
        connect.await();
        clock.set(SECONDS.toNanos(5));
        assertThat(failure(call)).hasMessageContaining("acquisition");
        var probe = new Request(engine ? "b:probe" : "a:probe");
        var next = submit(probe);
        waiting(probe, 2);
        connect.release();
        close.await();
        var other = new Request(engine ? "c:probe" : "a:other");
        var last = submit(other);
        waiting(other, 2);
        close.release();
        success(next);
        success(last);
        assertThat(jdbc.calls.get(1).events).containsExactly("connect", "close", "closed");
        assertThat(jdbc.peak.get()).isOne();
    }

    @Test
    void unused() {
        limits(1, 1);
        manager.close();
        assertThat(jdbc.calls).isEmpty();
    }

    @Test
    void capturedSettings() throws Exception {
        limits(3, 3);
        var old = new Request("app:read", "data", "old");
        var fresh = new Request("app:read", "data", "fresh");
        for (var request : List.of(old, fresh)) {
            String user = (String) request.selected.get("username");
            request.selected.putAll(Map.of("database", user, "host", user + ".example.org",
                    "password", user + "-pw", "ssl_ca_certificate", pem(request == old ? "private" : "java")));
        }
        var held = gate();
        jdbc.onEvent = (call, event) -> {
            if (event.equals("execute")) held.hold();
        };
        int previous = DriverManager.getLoginTimeout();
        try {
            DriverManager.setLoginTimeout(10);
            var first = submit(fresh);
            held.await();
            var second = submit(old);
            var third = submit(old);
            org.awaitility.Awaitility.await().until(() -> jdbc.calls.size() == 3);
            held.release();
            success(first);
            success(second);
            success(third);
            success(submit(old));
        } finally {
            DriverManager.setLoginTimeout(previous);
        }
        assertThat(jdbc.calls).hasSize(4).extracting(call -> call.connection).doesNotHaveDuplicates();
        for (var call : jdbc.calls) {
            String user = call == jdbc.calls.getFirst() ? "fresh" : "old";
            assertThat(call.url).isEqualTo("jdbc:postgresql://" + user + ".example.org:5432/" + user);
            assertThat(call.settings).containsEntry("loginTimeout", "0").containsEntry("sslmode", "verify-full")
                    .containsEntry("user", user).containsEntry("password", user + "-pw")
                    .containsEntry(ConnectionSslFactory.CA_PROPERTY, pem(user.equals("old") ? "private" : "java"));
        }
    }

    @Test
    void sharedLimits() throws Exception {
        limits(3, 2);
        var slow = gate();
        var spare = gate();
        var both = new CountDownLatch(2);
        var owners = new AtomicInteger();
        var peak = new AtomicInteger();
        jdbc.onEvent = (call, event) -> {
            String user = call.settings.getProperty("user");
            if (user.startsWith("a")) {
                if (event.equals("connect")) peak.accumulateAndGet(owners.incrementAndGet(), Math::max);
                if (event.equals("close")) owners.decrementAndGet();
                if (event.equals("execute") && !user.equals("a-new")) {
                    both.countDown();
                    slow.hold();
                }
            }
            if (user.equals("b") && event.equals("execute")) spare.hold();
        };
        var first = submit(new Request("owner-a:one", "crm", "a1"));
        var second = submit(new Request("owner-a:two", "reports", "a2"));
        assertThat(both.await(5, SECONDS)).isTrue();
        var fresh = new Request("owner-a:one", "crm", "a-new");
        var queued = submit(fresh);
        waiting(fresh, 2);
        var third = submit(new Request("owner-b:one", "crm", "b"));
        spare.await();
        var burst = new ArrayList<Future<String>>();
        for (int i = 0; i < 12; i++) {
            var shortCall = new Request("owner-c" + i + ":read");
            var task = submit(shortCall);
            waiting(shortCall, 3);
            if (i % 3 == 0) {
                shortCall.cancelled.set(true);
                assertThat(failure(task)).isInstanceOf(CancellationException.class);
            } else burst.add(task);
        }
        try (var other = new PostgresqlConnections(DEFAULTS, clock::get, new ControlledJdbc()::connect)) {
            String result = other.run(fresh.invocation, (db, prepared, checkpoint) -> "ok");
            assertThat(result).isEqualTo("ok");
        }
        spare.release();
        success(third);
        for (var task : burst) success(task);
        assertThat(queued.isDone()).isFalse();
        slow.release();
        success(first);
        success(second);
        success(queued);
        assertThat(peak.get()).isEqualTo(2);
        assertThat(jdbc.peak.get()).isEqualTo(3);
        assertThat(jdbc.closes.get()).isEqualTo(12);
    }

    @ParameterizedTest
    @CsvSource({"wait,cancel", "wait,deadline", "wait,operator", "wait,interrupt",
            "connect,cancel", "connect,deadline", "connect,interrupt", "grant,operator"})
    void cutOffBeforeSql(String stage, String reason) throws Exception {
        limits(1, 1);
        var hold = gate();
        boolean waiting = stage.equals("wait");
        jdbc.onEvent = (call, event) -> {
            if (event.equals(waiting ? "execute" : "connect")) hold.hold();
        };
        var request = new Request("app:next");
        var first = waiting ? submit(new Request("app:first")) : null;
        if (waiting) hold.await();
        if (stage.equals("grant")) {
            var reads = new AtomicInteger();
            when(request.invocation.remainingTime()).thenAnswer(call -> {
                if (reads.incrementAndGet() == 3) clock.set(SECONDS.toNanos(5));
                return Optional.empty();
            });
        }
        var thread = new AtomicReference<Thread>();
        var interrupted = new AtomicBoolean();
        var task = callers.submit(() -> {
            thread.set(Thread.currentThread());
            try {
                return manager.run(request.invocation, (db, prepared, checkpoint) -> prepared.execute());
            } finally {
                interrupted.set(Thread.currentThread().isInterrupted());
            }
        });
        if (waiting) waiting(request, 1);
        if (stage.equals("connect")) hold.await();
        switch (reason) {
            case "cancel" -> request.cancelled.set(true);
            case "deadline" -> request.remaining = Duration.ZERO;
            case "interrupt" -> thread.get().interrupt();
            case "operator" -> { if (waiting) clock.set(SECONDS.toNanos(5)); }
        }
        assertThat(failure(task)).isInstanceOf(switch (reason) {
            case "cancel" -> CancellationException.class;
            case "interrupt" -> InterruptedException.class;
            default -> TimeoutException.class;
        });
        assertThat(interrupted.get()).isEqualTo(reason.equals("interrupt"));
        hold.release();
        if (first != null) success(first);
        success(submit(new Request("app:after")));
        assertThat(jdbc.calls).hasSize(stage.equals("grant") ? 1 : 2);
        if (stage.equals("connect")) assertThat(jdbc.calls.getFirst().events).containsExactly("connect", "close", "closed");
    }

    static java.util.stream.Stream<Arguments> stages() {
        return java.util.stream.Stream.of("prepare", "bind", "execute", "next", "process")
                .flatMap(stage -> java.util.stream.Stream.of("cancel", "deadline", "operator")
                        .map(reason -> Arguments.of(stage, reason)));
    }

    @ParameterizedTest
    @MethodSource("stages")
    void queryCutoff(String stage, String reason) throws Exception {
        limits(1, 1);
        var held = gate();
        var request = new Request("app:query");
        jdbc.onEvent = (call, event) -> {
            if (event.equals("connect")) clock.set(SECONDS.toNanos(4));
            if (event.equals("execute")) clock.set(SECONDS.toNanos(28));
            if (stage.equals(event)) held.hold();
        };
        var task = submit(request);
        held.await();
        switch (reason) {
            case "cancel" -> request.cancelled.set(true);
            case "deadline" -> request.remaining = Duration.ZERO;
            case "operator" -> clock.set(SECONDS.toNanos(34));
        }
        assertThat(failure(task)).hasMessageContaining(switch (reason) {
            case "cancel" -> "cancelled";
            case "deadline" -> "Framework deadline";
            default -> "query timeout";
        });
        var events = jdbc.calls.getFirst().events;
        org.awaitility.Awaitility.await().untilAsserted(() -> {
            assertThat(events).containsOnlyOnce("abort");
            if (!stage.equals("prepare")) assertThat(events).containsOnlyOnce("cancel");
        });
        jdbc.onEvent = (call, event) -> {};
        held.release();
        success(submit(new Request("app:after")));
        assertThat(events).containsOnlyOnce("statementClose", "close", "closed");
        if (stage.equals("bind")) assertThat(events).containsOnlyOnce("bind");
        if (stage.equals("prepare") || stage.equals("bind")) assertThat(events).doesNotContain("execute");
        else assertThat(events).containsOnlyOnce("execute");
        if (stage.equals("execute")) assertThat(events).doesNotContain("next");
        if (stage.equals("next")) assertThat(events).doesNotContain("process");
    }

    @ParameterizedTest
    @CsvSource({"cancel,true", "abort,true", "close,true", "cancel,false", "abort,false", "close,false"})
    void cleanupHoldsCapacity(String blocked, boolean engine) throws Exception {
        limits(engine ? 1 : 2, engine ? 2 : 1);
        Gate execute = gate(), cancel = gate(), abort = gate(), close = gate(), probe = gate();
        var holds = Map.of("execute", execute, "abort", abort, "cancel", cancel, "close", close);
        jdbc.onEvent = (call, event) -> {
            if (call == jdbc.calls.getFirst()) {
                if (holds.containsKey(event)) holds.get(event).hold();
                if (event.equals("cancel")) throw new SQLException("cancel failed");
            } else if (event.equals("execute")) probe.hold();
        };
        var request = new Request("app:query");
        var task = submit(request);
        execute.await();
        request.cancelled.set(true);
        var error = failure(task);
        assertThat(error).isInstanceOf(CancellationException.class);
        cancel.await();
        abort.await();
        execute.release();
        close.await();
        holds.forEach((event, gate) -> {
            if (!event.equals(blocked)) gate.release();
        });
        String name = engine ? "other:probe" : "app:probe";
        var next = new Request(name);
        var second = submit(next);
        waiting(next, 1);
        holds.get(blocked).release();
        probe.await();
        var last = new Request(name);
        var third = submit(last);
        waiting(last, 2);
        probe.release();
        success(second);
        success(third);
        assertThat(error.getSuppressed()).anyMatch(problem -> "cancel failed".equals(problem.getMessage()));
        assertThat(jdbc.calls.getFirst().events).containsOnlyOnce("cancel", "abort", "execute", "close", "closed");
        assertThat(jdbc.peak.get()).isOne();
    }

    @ParameterizedTest
    @ValueSource(strings = {"connect", "prepare", "bind", "execute", "next", "process", "statementClose", "close"})
    void failureAndRecovery(String stage) throws Exception {
        limits(1, 1);
        var cause = new java.security.cert.CertificateException("rejected certificate");
        var primary = new SQLException(stage, "08006", cause);
        var secondary = new SQLException("cleanup");
        jdbc.onEvent = (call, event) -> {
            if (event.equals(stage)) throw primary;
            if (event.equals("close")) throw secondary;
        };
        var thrown = failure(submit(new Request("app:fail")));
        assertThat(thrown).isSameAs(primary).hasCause(cause);
        assertThat(((SQLException) thrown).getSQLState()).isEqualTo("08006");
        assertThat(jdbc.calls).hasSize(1);
        var call = jdbc.calls.getFirst();
        assertThat(call.settings).containsEntry("sslmode", "verify-full");
        if (stage.equals("connect")) {
            assertThat(call.events).containsExactly("connect");
        } else {
            if (!stage.equals("close")) assertThat(thrown.getSuppressed()).containsExactly(secondary);
            assertThat(call.events).containsOnlyOnce("close", "closed");
            if (!stage.equals("prepare")) assertThat(call.events).containsOnlyOnce("statementClose");
            if (!Set.of("prepare", "bind").contains(stage)) assertThat(call.events).containsOnlyOnce("execute");
            else assertThat(call.events).doesNotContain("execute");
        }
        jdbc.onEvent = (c, event) -> {};
        success(submit(new Request("app:after")));
        assertThat(jdbc.calls).hasSize(2);
    }

    @RepeatedTest(10)
    void cancellationRace() throws Exception {
        limits(1, 1);
        var completing = gate();
        var request = new Request("app:race");
        jdbc.onEvent = (call, event) -> {
            if (event.equals("close")) completing.hold();
        };
        var task = submit(request);
        completing.await();
        var barrier = new CyclicBarrier(2);
        var cancel = callers.submit(() -> {
            barrier.await(5, SECONDS);
            request.cancelled.set(true);
            return null;
        });
        barrier.await(5, SECONDS);
        completing.release();
        cancel.get(5, SECONDS);
        try {
            success(task);
            assertThat(jdbc.calls.getFirst().events).doesNotContain("cancel", "abort");
        } catch (ExecutionException ex) {
            assertThat(ex.getCause()).isInstanceOf(CancellationException.class);
        }
        var after = new Request("app:after");
        success(submit(after));
        after.cancelled.set(true);
        assertThat(jdbc.calls.getLast().events).doesNotContain("cancel", "abort");
        assertThat(jdbc.calls.getFirst().events).containsOnlyOnce("execute", "close", "closed");
        assertThat(jdbc.peak.get()).isOne();
    }

    @Test
    void cleanupAndShutdown() throws Exception {
        limits(2, 1);
        var connect = gate();
        var execute = gate();
        jdbc.onEvent = (call, event) -> {
            if (call == jdbc.calls.getFirst() && event.equals("execute")) execute.hold();
            if (call != jdbc.calls.getFirst() && event.equals("connect")) connect.hold();
        };
        var running = submit(new Request("app:running"));
        execute.await();
        var opening = submit(new Request("other:opening"));
        connect.await();
        var pending = new Request("app:queued");
        var queued = submit(pending);
        waiting(pending, 2);
        manager.close();
        for (var task : List.of(running, opening, queued, submit(new Request("new:rejected")))) {
            assertThat(failure(task)).hasMessageContaining("closed");
        }
        org.awaitility.Awaitility.await().untilAsserted(() ->
                assertThat(jdbc.calls.getFirst().events).containsOnlyOnce("cancel", "abort"));
        execute.release();
        connect.release();
        org.awaitility.Awaitility.await().until(() -> jdbc.closes.get() == 2);
        assertThat(jdbc.calls).hasSize(2);
        assertThat(jdbc.calls.getLast().events).containsExactly("connect", "close", "closed");
    }

    @ParameterizedTest
    @CsvSource({"input,cancel", "rows,operator", "output,deadline", "output,cancel", "output,operator"})
    void streamingCutoff(String stage, String reason) throws Exception {
        limits(1, 1);
        var request = new Request("app:read");
        var resources = mock(SkillResources.class);
        when(request.invocation.resources()).thenReturn(resources);
        var handle = mock(SkillResource.class);
        when(handle.reference()).thenReturn("ref://first");
        var held = gate();
        var first = spy(new ByteArrayInputStream(new byte[]{1}));
        var slow = mock(InputStream.class);
        when(slow.read(any(byte[].class), anyInt(), anyInt())).thenReturn(1).thenAnswer(call -> {
            held.hold();
            return 1;
        }).thenReturn(-1);
        var target = mock(OutputStream.class);
        when(resources.create(isNull(), isNull(), any(ResourceWriter.class))).thenAnswer(call -> {
            call.<ResourceWriter>getArgument(2).write(target);
            return handle;
        });
        if (stage.equals("input")) {
            when(request.invocation.input()).thenReturn(Map.of("connection", handle));
            when(handle.getInputStream()).thenReturn(slow);
        }
        var meta = mock(ResultSetMetaData.class);
        when(meta.getColumnCount()).thenReturn(1);
        when(meta.getColumnLabel(1)).thenReturn("attachment");
        when(meta.getColumnTypeName(1)).thenReturn("bytea");
        jdbc.onEvent = (call, event) -> {
            if (event.equals("connect")) {
                doAnswer(bind -> bind.<InputStream>getArgument(1).readAllBytes())
                        .when(call.statement).setBinaryStream(anyInt(), any(InputStream.class));
                when(call.rows.getMetaData()).thenReturn(meta);
                doReturn(true).doAnswer(row -> {
                    if (stage.equals("rows")) held.hold();
                    return true;
                }).doReturn(false).when(call.rows).next();
                when(call.rows.getBinaryStream(1)).thenReturn(first, slow);
            }
            if (event.equals("execute")) clock.set(SECONDS.toNanos(24));
        };
        var task = callers.submit(() -> manager.run(request.invocation, (db, statement, checkpoint) ->
                new PostgresqlResults(DEFAULTS, resources, checkpoint).execute(statement)));
        held.await();
        switch (reason) {
            case "cancel" -> request.cancelled.set(true);
            case "deadline" -> request.remaining = Duration.ZERO;
            case "operator" -> clock.set(SECONDS.toNanos(30));
        }
        assertThat(failure(task)).hasMessageContaining(switch (reason) {
            case "cancel" -> "cancelled";
            case "deadline" -> "Framework deadline";
            default -> "query timeout";
        });
        jdbc.onEvent = (call, event) -> {};
        var probe = new Request("app:after");
        var next = submit(probe);
        waiting(probe, 1);
        held.release();
        success(next);
        var call = jdbc.calls.getFirst();
        assertThat(call.events).containsOnlyOnce("abort", "cancel", "closed", "statementClose");
        if (stage.equals("input")) {
            verify(call.statement, never()).execute();
            verify(call.statement).setBinaryStream(eq(1), any(InputStream.class));
        } else {
            verify(call.statement).execute();
            verify(first).close();
            verify(call.rows, times(2)).next();
            verify(call.rows, times(stage.equals("rows") ? 1 : 2)).getBinaryStream(1);
            verify(target, times(stage.equals("rows") ? 1 : 2)).write(any(byte[].class), anyInt(), anyInt());
            verify(call.rows).close();
        }
        if (!stage.equals("rows")) {
            verify(slow, times(2)).read(any(byte[].class), anyInt(), anyInt());
            verify(slow).close();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"SELECT x FROM t LIMIT 2", "UPDATE t SET x = 1 RETURNING x"})
    void rowLimitsAndCleanup(String sql) throws Exception {
        var policy = bounds(2, 100);
        manager = new PostgresqlConnections(policy, clock::get, jdbc::connect);
        var request = new Request("app:query");
        when(request.invocation.skillConfig()).thenReturn(Map.of("connection", "crm", "sql", sql));
        for (String mode : List.of("empty", "one", "exact", "overflow", "bytes", "conversion")) {
            var meta = mock(ResultSetMetaData.class);
            when(meta.getColumnCount()).thenReturn(1);
            when(meta.getColumnLabel(1)).thenReturn("x");
            when(meta.getColumnTypeName(1)).thenReturn("text");
            int count = switch (mode) {
                case "empty" -> 0;
                case "one" -> 1;
                case "overflow" -> 3;
                default -> 2;
            };
            var left = new AtomicInteger(count);
            jdbc.onEvent = (call, event) -> {
                if (!event.equals("connect")) return;
                when(call.rows.getMetaData()).thenReturn(meta);
                doAnswer(row -> left.getAndDecrement() > 0).when(call.rows).next();
                if (mode.equals("conversion")) when(call.rows.getString(1)).thenThrow(new SQLException("conversion"));
                else when(call.rows.getString(1)).thenReturn(mode.equals("bytes") ? "x".repeat(100) : "a");
            };
            Callable<String> run = () -> manager.run(request.invocation, (db, statement, checkpoint) ->
                    new PostgresqlResults(policy, request.invocation.resources(), checkpoint).execute(statement));
            switch (mode) {
                case "overflow" -> assertThatThrownBy(run::call).hasMessageContaining("max-rows");
                case "conversion" -> assertThatThrownBy(run::call).hasMessage("conversion");
                case "bytes" -> assertThatThrownBy(run::call).hasMessageContaining("max-result-bytes");
                default -> assertThat(run.call()).isEqualTo("{\"rows\":["
                        + String.join(",", Collections.nCopies(count, "{\"x\":\"a\"}")) + "]}");
            }
            var call = jdbc.calls.getLast();
            verify(call.connection).prepareStatement(sql);
            assertThat(call.events).containsOnlyOnce("execute", "rowsClose", "statementClose", "closed");
        }
    }
}
