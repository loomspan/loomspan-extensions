package ai.loomspan.examples.customers;

import static org.assertj.core.api.Assertions.*;

import ai.loomspan.api.SkillDocument;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.postgresql.Driver;

class BinaryConsumerTest extends Consumer {
    private static final String READ = "SELECT content FROM files";
    private static final String INPUT = """
            input_schema:
              type: object
              properties:
                file: {type: string, x-loomspan-resource: true}
              required: [file]
            """;

    @ParameterizedTest
    @ValueSource(strings = {"direct", "output", "duplicate"})
    void passRealReference(String mode) throws Exception {
        start();
        var read = leaf("read", READ, """
                output_transform:
                  language: jslt
                  expression: '{"file": .rows[0].content}'
                """);
        SkillDocument write = switch (mode) {
            case "duplicate" -> leaf("save", "INSERT INTO files (content, backup) VALUES (:data, :copy)", """
                      binary_parameters: [data, copy]
                    """ + INPUT + """
                    input_transform:
                      language: jslt
                      expression: '{"data": .file, "copy": .file}'
                    """);
            case "output" -> leaf("save", "INSERT INTO files (content) VALUES (:file)", INPUT + """
                    output_transform:
                      language: jslt
                      expression: '{"count": .affectedRows}'
                    """);
            default -> leaf("save", "INSERT INTO files (content) VALUES (:file)", INPUT);
        };
        publish(read, write, parent("{name: default:read}, {name: default:save}"));
        byte[] bytes = mode.equals("output") ? new byte[0] : new byte[]{0, 1, -1};
        var source = new Jdbc("content:bytea", new Object[]{bytes});
        model.enqueue(tool("default:read", "{}"));
        var parent = CompletableFuture.supplyAsync(() -> invoke("default", "parent"));
        String ref;
        try {
            assertThat(model.takeRequest(8, TimeUnit.SECONDS)).isNotNull();
            var next = model.takeRequest(8, TimeUnit.SECONDS);
            assertThat(next).isNotNull();
            var input = JSON.readTree(next.getBody().readUtf8()).path("input");
            String result = input.valueStream().filter(n -> "function_call_output".equals(n.path("type").asString()))
                    .findFirst().orElseThrow().path("output").asString();
            ref = JSON.readTree(result).path("file").asString();
            assertThat(ref).startsWith("ref://");
            reject(ref);
            reject("ref://");
            assertThat(Driver.attempts.get()).isOne();
            var save = new Jdbc();
            model.enqueue(tool("default:save", result));
            model.enqueue(done());
            assertThat(parent.get(10, TimeUnit.SECONDS)).isEqualTo("DONE");
            assertThat(save.binds).hasSize(mode.equals("duplicate") ? 2 : 1);
            for (Object value : save.binds) assertThat((byte[]) value).isEqualTo(bytes);
            save.completed();
            source.completed();
            assertThat(source.events).containsOnlyOnce("stream.close");
        } finally {
            if (!parent.isDone()) model.enqueue(done());
        }
        reject(ref);
        assertThat(Driver.attempts.get()).isEqualTo(2);
    }

    private void reject(String ref) {
        assertThatThrownBy(() -> skills.invoke("default", "save", Map.of("file", ref)))
                .hasStackTraceContaining("ref");
    }

    @Test
    void limitsPrecedeProjection() throws Exception {
        byte[] bytes = new byte[40];
        var project = leaf("query", READ, """
                output_transform:
                  language: jslt
                  expression: '{"ok": true}'
                """);
        start();
        publish(project);
        var baseline = new Jdbc("content:bytea", new Object[]{bytes});
        assertThat(JSON.readTree(query()).path("ok").asBoolean()).isTrue();
        String envelope = raw();
        assertThat(envelope).contains("ref://");
        int total = envelope.getBytes(StandardCharsets.UTF_8).length + bytes.length;
        baseline.completed();
        start(POLICY + "max-result-bytes=" + total, "loomspan.resources.max-session-size=40B");
        publish(project);
        var exact = new Jdbc("content:bytea", new Object[]{bytes});
        query();
        assertThat(raw().getBytes(StandardCharsets.UTF_8)).hasSize(total - bytes.length);
        exact.completed();
        start(POLICY + "max-result-bytes=" + (total - 1));
        publish(project);
        var excess = new Jdbc("content:bytea", new Object[]{bytes});
        assertThatThrownBy(this::query).hasStackTraceContaining("max-result-bytes");
        excess.completed();
        start(POLICY + "max-rows=1", "loomspan.resources.max-session-size=39B");
        publish(project);
        var session = new Jdbc("content:bytea", new Object[]{bytes});
        assertThatThrownBy(this::query).hasStackTraceContaining("max-session-size");
        session.completed();
        var rows = new Jdbc("content:bytea", new Object[]{new byte[1]}, new Object[]{new byte[1]});
        assertThatThrownBy(this::query).hasStackTraceContaining("max-rows");
        assertThat(rows.maxRows).isEqualTo(2);
        rows.completed();
    }
}
