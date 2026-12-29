package ai.loomspan.examples.customers;

import static org.assertj.core.api.Assertions.*;

import ai.loomspan.api.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import okhttp3.mockwebserver.*;
import org.junit.jupiter.api.*;
import org.postgresql.Driver;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

abstract class Consumer {
    static final JsonMapper JSON = JsonMapper.builder().build();
    static final String POLICY = "loomspan-extensions.postgresql.";
    static final String CRM = "{connections: {crm: {host: db.example.org, database: crm, username: demo, password: fixture}}}";
    static final SkillDocument QUERY = leaf("query", "SELECT 1", "");
    final MockWebServer model = new MockWebServer();
    final List<SkillExecutionView> views = new CopyOnWriteArrayList<>();
    ConfigurableApplicationContext context;
    SkillTemplate skills;
    SkillReloader reload;

    @BeforeEach
    void setup() throws Exception {
        assertThat(Driver.class.getProtectionDomain().getCodeSource().getLocation().toString())
                .endsWith("/target/test-classes/");
        Driver.attempts.set(0);
        Files.createDirectories(Path.of(System.getProperty("java.io.tmpdir")));
        model.start();
    }

    @AfterEach
    void stop() throws Exception {
        try (model) {
            if (context != null) context.close();
            assertThat(Driver.scripts).isEmpty();
        } finally {
            Driver.scripts.clear();
        }
    }

    void start(String... properties) {
        boot(CustomersApplication.class, properties);
    }

    void boot(Class<?> source, String... properties) {
        if (context != null) context.close();
        var app = new SpringApplicationBuilder(CustomersApplication.class).web(WebApplicationType.NONE)
                .properties("loomspan.shutdown.timeout=1s", "spring.main.banner-mode=off", "logging.level.root=ERROR",
                        "loomspan.skills.locations=classpath:/empty/*.yaml",
                        "loomspan.execution-trace.persistence=always");
        if (source != CustomersApplication.class) app.sources(source);
        context = app.run(Arrays.stream(properties).map(s -> "--" + s).toArray(String[]::new));
        skills = context.getBean(SkillTemplate.class);
        reload = context.getBean(SkillReloader.class);
    }

    static SkillDocument leaf(String name, String sql, String extra) {
        return new SkillDocument(name + ".yaml", "name: " + name + "\ndescription: Database operation\n"
                + "executor: default:postgresql\nconfig:\n  connection: crm\n  sql: "
                + JSON.writeValueAsString(sql) + "\n" + extra);
    }

    static SkillDocument parent(String allowed) {
        return new SkillDocument("parent.yaml", "name: parent\ndescription: Delegate\nmodel: local\n"
                + "allowed_skills: [" + allowed + "]\n");
    }

    ExecutionConfiguration config(String namespace, String settings, String session) {
        return new ExecutionConfiguration("loomspan:\n"
                + (settings == null ? "" : "  executor-config:\n    " + namespace + ":\n      postgresql: " + settings + "\n")
                + "  connections:\n    local: {driver: openai, base-url: '" + model.url("/v1")
                + "', api-key: fixture, provider-retry: {enabled: false}}\n"
                + "  models:\n    local: {connection: local, provider-model: fixture}\n"
                + "  execution-trace: {persistence: always}\n  session: " + session + "\n");
    }

    void publish(SkillDocument... docs) {
        publish("default", config("default", CRM, "{}"), Map.of(), docs);
    }

    void publish(String namespace, ExecutionConfiguration config, Map<String, String> variables, SkillDocument... docs) {
        try (var update = reload.prepare(namespace, List.of(docs), config, NamespaceVisibility.PUBLIC, variables)) {
            reload.publish(update);
        }
    }

    String invoke(String namespace, String name) {
        return skills.invoke(namespace, name, Map.of(), views::add).text();
    }

    String query() { return invoke("default", "query"); }

    List<JsonNode> trace() throws Exception {
        String session = views.getLast().sessionId();
        try (var files = Files.walk(Path.of(System.getProperty("java.io.tmpdir")))) {
            var path = files.filter(p -> p.getFileName().toString().startsWith(session + ".")
                    && p.toString().endsWith(".execution-trace.ndjson")).findFirst().orElseThrow();
            return Files.readAllLines(path).stream().filter(s -> !s.isBlank())
                    .map(line -> JSON.readTree(line).path("data")).toList();
        }
    }

    String raw() throws Exception {
        return trace().stream().filter(n -> n.has("executorOutput")).findFirst().orElseThrow()
                .path("executorOutput").asString();
    }

    static MockResponse tool(String name, String arguments) {
        return response(Map.of("id", "fc_" + name, "type", "function_call", "call_id", name,
                "name", name.replace(":", "--"), "arguments", arguments, "status", "completed"));
    }

    static MockResponse done() {
        return response(Map.of("id", "msg_local", "type", "message", "role", "assistant", "status", "completed",
                "content", List.of(Map.of("type", "output_text", "text", "DONE", "annotations", List.of()))));
    }

    static MockResponse response(Map<String, Object> item) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(JSON.writeValueAsString(Map.of(
                "id", "fixture", "object", "response", "created_at", 1, "model", "fixture", "status", "completed",
                "output", List.of(item), "usage", Map.of("input_tokens", 1, "output_tokens", 1, "total_tokens", 2))));
    }
}
