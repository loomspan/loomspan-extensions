package ai.loomspan.extensions.postgresql;

import ai.loomspan.api.extensions.v1.SkillExecutorInvocation;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongSupplier;

/** Engine-local admission. Only physical owners count against capacity. */
final class PostgresqlConnections implements AutoCloseable {
    interface Opener {
        Connection connect(String url, Properties settings) throws SQLException;
    }

    interface Checkpoint {
        void check() throws Exception;

        default void checkIO() throws java.io.IOException {
            try {
                check();
            } catch (Exception stopped) {
                throw new java.io.IOException("PostgreSQL transfer stopped", stopped);
            }
        }
    }

    interface Work<T> {
        T run(Connection connection, PreparedStatement bound, Checkpoint checkpoint) throws Exception;
    }

    private static final Duration POLL = Duration.ofMillis(10);
    private final PostgresqlPolicy policy;
    private final LongSupplier clock;
    private final Opener opener;
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition available = lock.newCondition();
    private final Set<Operation<?>> active = new HashSet<>();
    private final Map<String, Integer> counts = new HashMap<>();
    private volatile boolean closed;

    PostgresqlConnections(PostgresqlPolicy policy, LongSupplier clock, Opener opener) {
        this.policy = policy;
        this.clock = clock;
        this.opener = opener;
    }

    <T> T run(SkillExecutorInvocation invocation, Work<T> work) throws Exception {
        var operation = new Operation<T>(invocation);
        try {
            operation.check();
            var settings = ConnectionSettings.resolve(invocation, policy);
            admit(operation);
            try {
                operation.start(settings, work);
            } catch (RuntimeException | Error failure) {
                release(operation);
                throw failure;
            }
            return operation.await();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw interrupted;
        }
    }

    private void admit(Operation<?> operation) throws Exception {
        lock.lockInterruptibly();
        try {
            while (true) {
                long wait = operation.remaining();
                int used = counts.getOrDefault(operation.namespace, 0);
                if (active.size() < policy.maxConcurrentOperations()
                        && used < policy.maxConcurrentOperationsPerApplication()) {
                    active.add(operation);
                    counts.put(operation.namespace, used + 1);
                    return;
                }
                available.awaitNanos(wait);
            }
        } finally {
            lock.unlock();
        }
    }

    private void release(Operation<?> operation) {
        lock.lock();
        try {
            active.remove(operation);
            counts.compute(operation.namespace, (key, used) -> used == 1 ? null : used - 1);
            available.signalAll();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void close() {
        Set<Operation<?>> snapshot;
        lock.lock();
        try {
            closed = true;
            available.signalAll();
            snapshot = Set.copyOf(active);
        } finally {
            lock.unlock();
        }
        snapshot.forEach(operation -> operation.stop(new CancellationException("PostgreSQL manager closed")));
    }

    private final class Operation<T> {
        private final SkillExecutorInvocation invocation;
        private final String namespace;
        private final Thread caller = Thread.currentThread();
        private long started = clock.getAsLong();
        private Thread worker;
        private Connection connection;
        private PreparedStatement statement;
        private T result;
        private Throwable failure;
        private final CountDownLatch outcome = new CountDownLatch(1);
        private int owners = 1; // worker, plus each physical cancellation task

        Operation(SkillExecutorInvocation invocation) {
            this.invocation = invocation;
            String name = invocation.skillName();
            namespace = name.substring(0, name.indexOf(':'));
        }

        synchronized void start(ConnectionSettings settings, Work<T> work) {
            worker = Thread.ofVirtual().name("postgresql-operation").start(() -> {
                try {
                    complete(execute(settings, work), null);
                } catch (Throwable problem) {
                    complete(null, problem);
                } finally {
                    finished();
                }
            });
        }

        private T execute(ConnectionSettings settings, Work<T> work) throws Exception {
            var properties = settings.properties();
            // A positive JVM login timeout otherwise detaches pgJDBC's connect task.
            properties.setProperty("loginTimeout", "0");
            check();
            try (var db = opener.connect(settings.url(), properties)) {
                synchronized (this) {
                    check();
                    started = clock.getAsLong();
                    connection = db;
                }
                var sql = new PostgresqlStatement(db, invocation);
                check();
                try (sql; var prepared = sql.prepare()) {
                    synchronized (this) {
                        check();
                        statement = prepared;
                    }
                    // Leave room for the first excess row. Even empty objects cannot fit
                    // in a Java String at pgJDBC's maximum int row count.
                    prepared.setMaxRows((int) Math.min(Integer.MAX_VALUE, policy.maxRows() + 1L));
                    check();
                    sql.bind(prepared, this::check);
                    check();
                    T value = work.run(db, prepared, this::check);
                    check();
                    return value;
                }
            }
        }

        // Called before publication or with the operation monitor held.
        private long remaining() throws InterruptedException, TimeoutException {
            if (closed) throw new CancellationException("PostgreSQL manager closed");
            if (caller.isInterrupted()) throw new InterruptedException("PostgreSQL caller interrupted");
            if (invocation.isCancelled()) throw new CancellationException("Framework invocation cancelled");
            var limit = invocation.remainingTime().orElse(POLL);
            if (!limit.isPositive()) throw new TimeoutException("Framework deadline expired");
            boolean acquiring = connection == null;
            var budget = acquiring ? policy.acquisitionTimeout() : policy.queryTimeout();
            long left = budget.toNanos() - (clock.getAsLong() - started);
            if (left <= 0) {
                throw new TimeoutException("PostgreSQL " + (acquiring ? "acquisition" : "query") + " timeout");
            }
            return Math.min(left, limit.compareTo(POLL) < 0 ? limit.toNanos() : POLL.toNanos());
        }

        synchronized void check() throws Exception {
            if (outcome.getCount() == 0) throw new CancellationException("PostgreSQL operation stopped");
            try {
                remaining();
            } catch (Exception cutoff) {
                stop(cutoff);
                throw cutoff;
            }
        }

        T await() throws Exception {
            while (outcome.getCount() != 0) {
                try {
                    long wait;
                    synchronized (this) {
                        if (outcome.getCount() == 0) break;
                        wait = remaining();
                    }
                    outcome.await(wait, TimeUnit.NANOSECONDS);
                } catch (InterruptedException interrupted) {
                    caller.interrupt();
                    stop(interrupted);
                } catch (Exception cutoff) {
                    stop(cutoff);
                }
            }
            if (failure instanceof Error error) throw error;
            if (failure instanceof Exception exception) throw exception;
            return result;
        }

        private synchronized void complete(T value, Throwable problem) {
            if (outcome.getCount() == 0) {
                if (problem != null && problem != failure) failure.addSuppressed(problem);
                return;
            }
            try {
                remaining();
                result = value;
                failure = problem;
            } catch (Exception cutoff) {
                if (problem != null) cutoff.addSuppressed(problem);
                failure = cutoff;
            }
            outcome.countDown();
        }

        synchronized void stop(Exception cause) {
            if (outcome.getCount() == 0) return;
            failure = cause;
            outcome.countDown();
            if (worker != null && worker != Thread.currentThread()) dispatch(worker::interrupt);
            if (statement != null) dispatch(statement::cancel);
            if (connection != null) dispatch(() -> connection.abort(Runnable::run));
        }

        // Neither a blocked cancel nor an interrupt handler may hold up abort or caller exit.
        private void dispatch(Checkpoint action) {
            owners++;
            try {
                Thread.ofVirtual().name("postgresql-stop").start(() -> {
                    try {
                        action.check();
                    } catch (Exception problem) {
                        failure.addSuppressed(problem);
                    } finally {
                        finished();
                    }
                });
            } catch (RuntimeException | Error problem) {
                owners--;
                failure.addSuppressed(problem);
            }
        }

        private synchronized void finished() {
            if (--owners == 0) release(this);
        }
    }
}
