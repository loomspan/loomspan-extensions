package ai.loomspan.extensions.postgresql;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Lexical translation only. PostgreSQL owns expression syntax and authorization. */
record PostgresqlSql(String jdbc, List<String> names) {
    private static final List<String> TRANSACTIONS = List.of(
            "SET SESSION CHARACTERISTICS AS TRANSACTION",
            "SET LOCAL SESSION CHARACTERISTICS AS TRANSACTION",
            "SET SESSION SESSION CHARACTERISTICS AS TRANSACTION",
            "SET TRANSACTION", "SET LOCAL TRANSACTION", "SET SESSION TRANSACTION",
            "START TRANSACTION", "PREPARE TRANSACTION", "COMMIT PREPARED", "ROLLBACK PREPARED",
            "ROLLBACK TO SAVEPOINT", "ROLLBACK TO", "RELEASE SAVEPOINT",
            "BEGIN", "END", "COMMIT", "ABORT", "ROLLBACK", "SAVEPOINT", "RELEASE");
    private static final int COMMAND_LIMIT = TRANSACTIONS.stream().mapToInt(String::length).max().orElseThrow();

    static PostgresqlSql compile(Object configured, boolean standardStrings) {
        if (!(configured instanceof String sql) || sql.isBlank()) {
            throw new IllegalArgumentException("Expected nonblank sql in skill configuration");
        }
        var jdbc = new StringBuilder(sql.length());
        var names = new ArrayList<String>();
        var prefix = new StringBuilder();
        boolean readingCommand = true;
        boolean started = false;
        boolean ended = false;
        for (int i = 0; i < sql.length();) {
            int start = i;
            char c = sql.charAt(i++);
            if (Character.isWhitespace(c)) {
                jdbc.append(c);
                continue;
            }
            if (sql.startsWith("--", start)) {
                while (i < sql.length() && sql.charAt(i) != '\n' && sql.charAt(i) != '\r') {
                    i++;
                }
                jdbc.append(sql, start, i);
                continue;
            }
            if (sql.startsWith("/*", start)) {
                i = blockEnd(sql, start);
                jdbc.append(sql, start, i);
                continue;
            }
            if (ended || c == ';' && !started) {
                throw new IllegalArgumentException("Expected one sql statement");
            }
            if (c == ';') {
                ended = true;
                jdbc.append(c);
                continue;
            }
            started = true;
            boolean escape = (c == 'e' || c == 'E') && sql.startsWith("'", i);
            if (identifierStart(c) && !escape) {
                while (i < sql.length() && (identifierPart(sql.charAt(i)) || sql.charAt(i) == '$')) {
                    i++;
                }
                if (prefix.length() + i - start > COMMAND_LIMIT) {
                    readingCommand = false;
                }
                if (readingCommand) {
                    if (!prefix.isEmpty()) {
                        prefix.append(' ');
                    }
                    prefix.append(sql.substring(start, i).toUpperCase(Locale.ROOT));
                }
                jdbc.append(sql, start, i);
                continue;
            }
            // TRANSACTION is also a legal statement name or custom setting prefix.
            if (readingCommand && (c == '(' || c == '.')) {
                prefix.append(' ').append(c);
            }
            readingCommand = false;
            if (escape || c == '\'' || c == '"') {
                i = quotedEnd(sql, escape ? i : start, escape || c == '\'' && !standardStrings);
            } else if (c == '$') {
                i = dollarEnd(sql, start);
            } else if (sql.startsWith("::", start)) {
                i++;
            } else if (c == ':' && i < sql.length() && nameStart(sql.codePointAt(i))) {
                int name = i;
                while (i < sql.length()) {
                    int point = sql.codePointAt(i);
                    if (!nameStart(point) && !Character.isDigit(point)) {
                        break;
                    }
                    i += Character.charCount(point);
                }
                if (sql.startsWith(".", i)) {
                    throw new IllegalArgumentException("Expected a top-level sql parameter, not a property path");
                }
                names.add(sql.substring(name, i));
                // pgJDBC pairs ?? from the left, and PostgreSQL reads LIMIT$1 as an identifier.
                char previous = jdbc.isEmpty() ? ' ' : jdbc.charAt(jdbc.length() - 1);
                if (previous == '?' || identifierPart(previous) || previous == '$') {
                    jdbc.append(' ');
                }
                jdbc.append('?');
                if (sql.startsWith("?", i)) {
                    jdbc.append(' ');
                }
                continue;
            } else if (c == '?') {
                jdbc.append('?');
            }
            jdbc.append(sql, start, i);
        }
        if (!started) {
            throw new IllegalArgumentException("Expected one sql statement");
        }
        String words = prefix.toString();
        for (String command : TRANSACTIONS) {
            if (command.equals("PREPARE TRANSACTION")
                    && (words.equals(command + " (") || words.startsWith(command + " AS "))) {
                continue;
            }
            if (command.startsWith("SET ") && words.equals(command + " .")) {
                continue;
            }
            if (words.equals(command) || words.startsWith(command + " ")) {
                throw new IllegalArgumentException("Unsupported " + command
                        + " because each invocation opens a separate JDBC connection");
            }
        }
        return new PostgresqlSql(jdbc.toString(), List.copyOf(names));
    }

    private static boolean nameStart(int point) {
        return point == '_' || Character.isLetter(point);
    }

    private static boolean identifierStart(char c) {
        return c >= 128 || nameStart(c);
    }

    private static boolean identifierPart(char c) {
        return identifierStart(c) || Character.isDigit(c);
    }

    private static int blockEnd(String sql, int start) {
        int depth = 1;
        for (int i = start + 2; i < sql.length(); i++) {
            if (sql.startsWith("/*", i)) {
                depth++;
                i++;
            } else if (sql.startsWith("*/", i)) {
                if (--depth == 0) {
                    return i + 2;
                }
                i++;
            }
        }
        throw new IllegalArgumentException("Unterminated sql comment");
    }

    private static int quotedEnd(String sql, int start, boolean backslashes) {
        char quote = sql.charAt(start);
        for (int i = start + 1; i < sql.length(); i++) {
            if (backslashes && sql.charAt(i) == '\\') {
                i++;
            } else if (sql.charAt(i) == quote) {
                if (i + 1 == sql.length() || sql.charAt(i + 1) != quote) {
                    return i + 1;
                }
                i++;
            }
        }
        throw new IllegalArgumentException("Unterminated sql quote");
    }

    private static int dollarEnd(String sql, int start) {
        int i = start + 1;
        if (i < sql.length() && Character.isDigit(sql.charAt(i))) {
            throw new IllegalArgumentException("Positional sql parameters are unsupported");
        }
        while (i < sql.length() && identifierPart(sql.charAt(i))) {
            i++;
        }
        if (!sql.startsWith("$", i)) {
            return start + 1;
        }
        String tag = sql.substring(start, i + 1);
        int close = sql.indexOf(tag, i + 1);
        if (close < 0) {
            throw new IllegalArgumentException("Unterminated sql dollar quote");
        }
        return close + tag.length();
    }
}
