package ai.loomspan.examples.triage;

import ai.loomspan.api.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.*;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;

/** Reusable real-application seam for additional consumer qualification scenarios. */
final class ConsumerHarness implements AutoCloseable {
    static final JsonMapper JSON = JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .enable(DeserializationFeature.USE_BIG_INTEGER_FOR_INTS).build();
    final MockWebServer provider = new MockWebServer();
    final MockWebServer planner = new MockWebServer();
    final ConfigurableApplicationContext context;
    final SkillTemplate skills;
    final SkillReloader reloader;
    final List<SkillExecutionView> views = new java.util.concurrent.CopyOnWriteArrayList<>();
    final Map<String,String> options;
    final ConsumerProbe probe;

    ConsumerHarness(String... properties) throws Exception {
        options = new LinkedHashMap<>();
        options.put("loomspan.session.mission-timeout", "15s");
        for (String property : properties) { int equals = property.indexOf('='); options.put(property.substring(0, equals), property.substring(equals + 1)); }
        Files.createDirectories(Path.of(System.getProperty("java.io.tmpdir")));
        provider.start(); planner.start();
        var application = new SpringApplicationBuilder(TriageApplication.class, ConsumerProbe.Configuration.class).web(WebApplicationType.NONE).properties(
                "spring.main.banner-mode=off", "logging.level.root=WARN",
                "loomspan.skills.locations=classpath:/empty/*.yaml",
                "loomspan.connections.local.driver=openai", "loomspan.connections.local.base-url=" + planner.url("/v1"),
                "loomspan.connections.local.api-key=planner-test-key", "loomspan.connections.local.provider-retry.enabled=false",
                "loomspan.models.local.connection=local", "loomspan.models.local.provider-model=fixture",
                "loomspan.execution-trace.persistence=always");
        application.properties(new LinkedHashMap<String,Object>(options));
        context = application.run();
        skills = context.getBean(SkillTemplate.class); reloader = context.getBean(SkillReloader.class);
        probe = context.getBean(ConsumerProbe.class);
        authenticate();
    }
    static void authenticate() {
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("local-support-user", "unused",
                        org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_SUPPORT_TRIAGE")));
    }
    void publish(List<SkillDocument> documents, Map<String,Object> settings) {
        publish("default", NamespaceVisibility.PRIVATE, documents, settings);
    }
    void publish(String namespace, NamespaceVisibility visibility, List<SkillDocument> documents, Map<String,Object> settings) {
        publish(namespace, visibility, documents, "typesafe", settings);
    }
    void publishProbe(List<SkillDocument> documents) {
        publish("default", NamespaceVisibility.PRIVATE, documents, "probe", settings());
    }
    private void publish(String namespace, NamespaceVisibility visibility, List<SkillDocument> documents,
                         String executor, Map<String,Object> settings) {
        var session = new LinkedHashMap<String,Object>();
        var quotas = new LinkedHashMap<String,Object>();
        options.forEach((key, value) -> {
            if (key.startsWith("loomspan.session.quotas.")) quotas.put(key.substring("loomspan.session.quotas.".length()), value);
            else if (key.startsWith("loomspan.session.")) session.put(key.substring("loomspan.session.".length()), value);
        });
        if (!quotas.isEmpty()) session.put("quotas", quotas);
        String configuration = "loomspan:\n  executor-config:\n    " + namespace + ":\n      " + executor + ": " + JSON.writeValueAsString(settings) + "\n"
                + "  connections:\n    local: {driver: openai, base-url: '" + planner.url("/v1") + "', api-key: {$var: planner-key}, provider-retry: {enabled: false}}\n"
                + "  models:\n    local: {connection: local, provider-model: fixture}\n  execution-trace: {persistence: always}\n"
                + "  session: " + JSON.writeValueAsString(session) + "\n";
        try (var update = reloader.prepare(namespace, documents, new ExecutionConfiguration(configuration), visibility, Map.of("planner-key", "planner-test-key"))) { reloader.publish(update); }
    }
    void publishNative() { publish(List.of(nativeLeaf("decision")), settings()); }
    Map<String,Object> settings() { return Map.of("api_key", "namespace-test-key", "base_url", provider.url("/prefix").toString()); }
    static SkillDocument nativeLeaf(String name) {
        return new SkillDocument(name + ".yaml", "name: " + name + "\ndescription: Native request\nexecutor: typesafe\n");
    }
    static SkillDocument transformedLeaf(String name, String expression) {
        var leaf = nativeLeaf(name);
        return new SkillDocument(leaf.sourceName(), leaf.yaml() + "input_transform:\n  language: jslt\n  expression: "
                + JSON.writeValueAsString(expression) + "\n");
    }
    static Map<String,Object> nativeRequest(Object state, String type) {
        var question = new LinkedHashMap<String,Object>(); question.put("type", type); question.put("instructions", "Judge the supplied state");
        if (type.equals("choice")) question.put("criteria", Map.of("yes", "Fits", "other", "Does not fit"));
        if (type.equals("score")) question.put("criteria", List.of("Low", Map.of("level", "High")));
        var request = new LinkedHashMap<String,Object>(); request.put("model", "jev-latest"); request.put("state", state); request.put("questions", Map.of("identity/kept", question));
        return request;
    }
    String invoke(Map<String,Object> input) { return skills.invoke("default", "decision", input, views::add).text(); }
    void response(String body) { provider.enqueue(new MockResponse().setHeader("Content-Type", "application/json").setBody(body)); }
    RecordedRequest take() throws Exception { return provider.takeRequest(2, TimeUnit.SECONDS); }
    List<JsonNode> trace() throws Exception { return trace(views.getLast().sessionId()); }
    List<JsonNode> trace(String session) throws Exception {
        return Files.readAllLines(traceFile(session)).stream().filter(s -> !s.isBlank()).map(JSON::readTree).toList();
    }
    Path traceFile(String session) throws Exception {
        try (var files = Files.walk(Path.of(System.getProperty("java.io.tmpdir")))) {
            return files.filter(p -> p.getFileName().toString().startsWith(session + ".") && p.toString().endsWith(".execution-trace.ndjson")).findFirst().orElseThrow();
        }
    }
    static MockResponse text(Object value) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(JSON.writeValueAsString(Map.of(
                "id", "fixture", "object", "response", "created_at", 1, "model", "fixture", "status", "completed",
                "output", List.of(Map.of("id", "msg_0", "type", "message", "role", "assistant", "status", "completed",
                        "content", List.of(Map.of("type", "output_text", "text", JSON.writeValueAsString(value), "annotations", List.of())))),
                "usage", Map.of("input_tokens", 1, "output_tokens", 1, "total_tokens", 2))));
    }
    @Override public void close() throws Exception {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
        context.close(); provider.close(); planner.close();
    }
}
