package org.postgresql;

import java.sql.Connection;
import java.util.Properties;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;

/** Surefire puts test classes first. Script direct construction on any operation thread. */
public final class Driver {
    public static final ConcurrentLinkedQueue<BiFunction<String, Properties, Connection>> scripts =
            new ConcurrentLinkedQueue<>();
    public static final AtomicInteger attempts = new AtomicInteger();

    public Connection connect(String url, Properties settings) {
        attempts.incrementAndGet();
        var script = scripts.poll();
        if (script == null) throw new AssertionError("Unexpected PostgreSQL connection");
        return script.apply(url, settings);
    }
}
