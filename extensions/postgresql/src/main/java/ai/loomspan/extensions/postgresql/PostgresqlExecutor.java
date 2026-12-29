package ai.loomspan.extensions.postgresql;

import ai.loomspan.api.SkillExecutor;
import ai.loomspan.api.extensions.v1.SkillExecutorInvocation;
import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.StringJoiner;

final class PostgresqlExecutor {
    private final PostgresqlConnections connections;
    private final PostgresqlPolicy policy;

    PostgresqlExecutor(PostgresqlConnections connections, PostgresqlPolicy policy) {
        this.connections = connections;
        this.policy = policy;
    }

    @SkillExecutor(name = "postgresql")
    public String execute(SkillExecutorInvocation call) throws Exception {
        try {
            return connections.run(call, (db, statement, checkpoint) ->
                    new PostgresqlResults(policy, call.resources(), checkpoint).execute(statement));
        } catch (Exception failure) {
            try {
                call.diagnostics().error(detail(failure));
            } catch (RuntimeException ignored) {
                // Recording cannot replace the operation failure.
            }
            throw failure;
        }
    }

    private static String detail(Exception failure) {
        var pending = new ArrayDeque<Throwable>();
        var seen = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        var messages = new StringJoiner(" | ");
        pending.add(failure);
        while (!pending.isEmpty()) {
            var error = pending.remove();
            if (!seen.add(error)) continue;
            String message = error.getMessage();
            if (message == null || message.isBlank()) message = error.getClass().getSimpleName();
            if (error instanceof SQLException sql) {
                if (sql.getNextException() != null) pending.add(sql.getNextException());
                if ("08S01".equals(sql.getSQLState())
                        && message.startsWith("Result set exceeded maxResultBuffer limit")) {
                    message = "pgJDBC rejected the result. Select fewer rows or smaller values. " + message;
                }
                if (sql.getSQLState() != null) message = "SQLSTATE " + sql.getSQLState() + " " + message;
            }
            messages.add(message);
            if (error.getCause() != null) pending.add(error.getCause());
        }
        return messages.toString();
    }
}
