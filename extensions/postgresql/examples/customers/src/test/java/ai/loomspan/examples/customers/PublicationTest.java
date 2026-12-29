package ai.loomspan.examples.customers;

import static org.assertj.core.api.Assertions.*;

import ai.loomspan.api.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.postgresql.Driver;

class PublicationTest extends Consumer {
    private final List<AdmittedSkillInvocation> admissions = new ArrayList<>();

    @org.junit.jupiter.api.AfterEach
    void releaseAdmissions() {
        admissions.forEach(AdmittedSkillInvocation::release);
    }

    private AdmittedSkillInvocation capture(String namespace) {
        var pending = context.getBean(SkillInvocationHandoff.class).handoff(namespace, "query", Map.of());
        admissions.add(pending);
        return pending;
    }

    static String ca(String name) throws Exception {
        try (var pem = PublicationTest.class.getResourceAsStream("/" + name + ".pem")) {
            return new String(pem.readAllBytes(), StandardCharsets.US_ASCII);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"default", "billing"})
    void captureBeforeFirstUse(String ns) throws Exception {
        start(POLICY + "max-result-bytes=512");
        boolean foreign = !ns.equals("default");
        if (foreign) publish("default", config("default", null, "{}"), Map.of());

        var first = Map.of("PASS", "first", "CA", ca("private"));
        var second = Map.of("PASS", "second", "CA", ca("unrelated"));
        var settings = config(ns, CRM.replace("password: fixture",
                "password: {$var: PASS}, ssl_ca_certificate: {$var: CA}"), "{}");
        publish(ns, settings, first, QUERY);
        var retained = capture(ns);
        publish(ns, settings, first, QUERY);
        var identical = capture(ns);
        publish(ns, settings, second, QUERY);
        var last = reload.snapshot(ns).generationId();
        assertThatThrownBy(() -> publish(ns, settings, Map.of("PASS", "invalid"), QUERY))
                .hasStackTraceContaining("ssl_ca_certificate");
        assertThat(reload.snapshot(ns).generationId()).isEqualTo(last);
        var rotated = capture(ns);
        if (foreign) publish("default", config("default", CRM.replace("demo", "owner"), "{}"), Map.of());
        assertThat(Driver.attempts.get()).isZero();
        check(first, retained::invoke, "1024");
        check(first, identical::invoke, "1024");
        check(second, () -> invoke(ns, "query"), "1024");
        publish(ns, config(ns, null, "{}"), Map.of(), QUERY);
        var removed = capture(ns);
        check(second, rotated::invoke, "1024");
        assertThatThrownBy(() -> invoke(ns, "query")).hasStackTraceContaining("consumer connections");
        publish(ns, config(ns, CRM.replace(", password: fixture", ""), "{}"), Map.of(), QUERY);
        assertThatThrownBy(() -> invoke(ns, "query")).hasStackTraceContaining("password");
        publish(ns, settings, first, QUERY);
        assertThatThrownBy(removed::invoke).hasStackTraceContaining("consumer connections");
        assertThat(Driver.attempts.get()).isEqualTo(4);
        start(POLICY + "max-result-bytes=256");
        if (foreign) publish("default", config("default", null, "{}"), Map.of());
        publish(ns, settings, first, QUERY);
        check(first, () -> invoke(ns, "query"), "512");
    }

    private void check(Map<String, String> variables, Runnable invoke, String buffer) {
        var jdbc = new Jdbc();
        invoke.run();
        jdbc.completed();
        assertThat(jdbc.url).isEqualTo("jdbc:postgresql://db.example.org:5432/crm");
        assertThat(jdbc.properties).containsEntry("password", variables.get("PASS"))
                .containsEntry("user", "demo").containsEntry("sslmode", "verify-full")
                .containsEntry("loomspan.postgresql.ca", variables.get("CA")).containsEntry("maxResultBuffer", buffer);
    }

    @Test
    void sharedLeafOwnsCapacity() throws Exception {
        start(POLICY + "max-concurrent-operations=3", POLICY + "max-concurrent-operations-per-application=1",
                POLICY + "acquisition-timeout=500ms");
        for (String ns : List.of("default", "billing", "support")) {
            var docs = ns.equals("support") ? new SkillDocument[]{QUERY, parent("{name: billing:query}")}
                    : new SkillDocument[]{QUERY};
            publish(ns, config(ns, CRM.replace("demo", ns), "{}"), Map.of(), docs);
        }
        model.enqueue(tool("billing:query", "{}"));
        model.enqueue(done());
        var held = new Jdbc();
        held.hold = "execute";
        var parent = CompletableFuture.supplyAsync(() -> invoke("support", "parent"));
        try {
            assertThat(held.entered.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(held.properties.getProperty("user")).isEqualTo("billing");
            publish("billing", config("billing", CRM, "{}"), Map.of(), QUERY);
            assertThatThrownBy(() -> invoke("billing", "query")).hasStackTraceContaining("acquisition timeout");
            assertThat(Driver.attempts.get()).isOne();
            for (String ns : List.of("support", "default")) {
                var jdbc = new Jdbc();
                invoke(ns, "query");
                assertThat(jdbc.properties.getProperty("user")).isEqualTo(ns);
                jdbc.completed();
            }
        } finally {
            held.release.countDown();
        }
        assertThat(parent.get(10, TimeUnit.SECONDS)).isEqualTo("DONE");
        held.completed();
        var recovered = new Jdbc();
        invoke("billing", "query");
        recovered.completed();
    }
}
