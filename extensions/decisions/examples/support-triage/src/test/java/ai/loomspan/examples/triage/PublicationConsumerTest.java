package ai.loomspan.examples.triage;

import ai.loomspan.api.*;
import java.util.*;
import java.util.concurrent.*;
import okhttp3.mockwebserver.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static ai.loomspan.examples.triage.ConsumerHarness.*;

class PublicationConsumerTest {
    static Callable<String> invoke(ConsumerHarness h, String name) {
        return () -> { authenticate(); try { return h.skills.invoke("default", name, Map.of(), h.views::add).text(); }
            finally { org.springframework.security.core.context.SecurityContextHolder.clearContext(); } };
    }
    @Test void foreignLeavesAndParentUseConsumerKeysWithRetainedPublicationCapture() throws Exception {
        try (var h = new ConsumerHarness(); var decoy = new MockWebServer()) {
            h.publish("default", NamespaceVisibility.PUBLIC, List.of(), Map.of("api_key", "owner-key", "base_url", h.provider.url("/gateway").toString()));
            var one = new SkillDocument("one", nativeLeaf("one").yaml().replace("executor: typesafe", "executor: default:typesafe") + "config: {max_attempts: 2}\ninput_schema: {type: object, properties: {model: {type: string}, state: {type: string}, questions: {type: object, additionalProperties: true}}, required: [model, state, questions], additionalProperties: false}\n");
            var two = new SkillDocument("two", nativeLeaf("two").yaml().replace("executor: typesafe", "executor: default:typesafe"));
            var leaves = List.of(one, two);
            h.publish("billing", NamespaceVisibility.PUBLIC, leaves, Map.of("api_key", "billing-v1", "base_url", decoy.url("/unused").toString(), "extra", true));
            h.publish("other", NamespaceVisibility.PRIVATE, List.of(one), Map.of("api_key", "other-key"));
            String ownerId = h.reloader.snapshot("default").generationId();
            var request = nativeRequest("business", "noul");
            for (String name : List.of("billing:one", "billing:two", "other:one")) {
                h.response("{}"); h.skills.invoke(name.substring(0, name.indexOf(':')), name.substring(name.indexOf(':') + 1), request);
                var sent = h.take();
                assertThat(sent.getPath()).isEqualTo("/gateway/v1/systemone");
                assertThat(sent.getHeader("Authorization")).isEqualTo(name.startsWith("billing") ? "Bearer billing-v1" : "Bearer other-key");
                assertThat(JSON.readTree(sent.getBody().readUtf8())).isEqualTo(JSON.readTree(JSON.writeValueAsString(request)));
            }
            var parent = new SkillDocument("root", """
                    name: root
                    description: Forward native request explicitly to billing
                    model: local
                    planning_mode: true
                    max_steps: 1
                    input_schema: {type: object, additionalProperties: true}
                    allowed_skills:
                      - name: billing:one
                        required: true
                        max_tasks: 1
                        input_bindings:
                          /model: {from: input, path: /model}
                          /state: {from: input, path: /state}
                          /questions: {from: input, path: /questions}
                    output_from: {skill: billing:one}
                    """);
            h.publish("support", NamespaceVisibility.PRIVATE, List.of(parent), Map.of("api_key", "wrong-parent"));
            var task = new LinkedHashMap<String,Object>(CompositionConsumerTest.task("one", List.of())); task.put("capabilityName", "billing:one");
            h.planner.enqueue(text(Map.of("capabilityName", "support:root", "createdAt", "2026-11-20T00:00:00Z", "status", "VALID", "tasks", List.of(task))));
            h.response("{}"); h.skills.invoke("support", "root", request);
            var parentSent = h.take();
            assertThat(parentSent.getHeader("Authorization")).isEqualTo("Bearer billing-v1");
            assertThat(parentSent.getPath()).isEqualTo("/gateway/v1/systemone");
            assertThat(decoy.getRequestCount()).isZero();
            var retained = h.context.getBean(SkillInvocationHandoff.class).handoff("billing", "one", request);
            h.publish("billing", NamespaceVisibility.PUBLIC, leaves, Map.of("api_key", "billing-v2"));
            assertThat(h.reloader.snapshot("default").generationId()).isEqualTo(ownerId);
            h.provider.enqueue(new MockResponse().setResponseCode(503).setHeader("Retry-After", "0")); h.response("{}");
            h.skills.invoke("billing", "one", request);
            var first = h.take(); var retry = h.take();
            assertThat(first.getHeader("Authorization")).isEqualTo("Bearer billing-v2");
            assertThat(retry.getHeader("Authorization")).isEqualTo("Bearer billing-v2");
            assertThat(first.getBody().readUtf8()).isEqualTo(retry.getBody().readUtf8());
            h.publish("default", NamespaceVisibility.PUBLIC, List.of(), Map.of("base_url", h.provider.url("/new-gateway").toString()));
            h.response("{}"); retained.invoke();
            var old = h.take();
            assertThat(old.getHeader("Authorization")).isEqualTo("Bearer billing-v1");
            assertThat(old.getPath()).isEqualTo("/gateway/v1/systemone");
            h.response("{}"); h.skills.invoke("other", "one", request);
            var other = h.take();
            assertThat(other.getHeader("Authorization")).isEqualTo("Bearer other-key");
            assertThat(other.getPath()).isEqualTo("/new-gateway/v1/systemone");
            try (var omitted = h.reloader.prepare("billing", leaves, new ExecutionConfiguration("loomspan: {}"), NamespaceVisibility.PUBLIC)) {
                h.reloader.publish(omitted);
            }
            int before = h.provider.getRequestCount();
            assertThatThrownBy(() -> h.skills.invoke("billing", "one", request)).hasStackTraceContaining("consumerExecutorConfig.api_key");
            assertThat(h.provider.getRequestCount()).isEqualTo(before);
            h.publish("default", NamespaceVisibility.PUBLIC, List.of(nativeLeaf("local")), h.settings());
            for (var invalid : List.of(Map.<String,Object>of(), Map.<String,Object>of("api_keey", "billing"),
                    Map.<String,Object>of("api_key", " "), Map.<String,Object>of("api_key", "bad\r\nheader"), Map.<String,Object>of("api_key", 42))) {
                h.publish("billing", NamespaceVisibility.PUBLIC, leaves, invalid);
                assertThatThrownBy(() -> h.skills.invoke("billing", "one", request)).hasStackTraceContaining("consumerExecutorConfig.api_key");
                assertThat(h.provider.getRequestCount()).isEqualTo(before);
            }
            h.response("{}"); h.skills.invoke("default", "local", request);
            assertThat(h.take().getHeader("Authorization")).isEqualTo("Bearer namespace-test-key");
            h.publish("billing", NamespaceVisibility.PUBLIC, leaves, Map.of("api_key", "billing", "base_url", decoy.url("/unused").toString(), "unknown", true));
            h.response("{}"); h.skills.invoke("billing", "one", request);
            var selected = h.take();
            assertThat(selected.getHeader("Authorization")).isEqualTo("Bearer billing");
            assertThat(selected.getPath()).isEqualTo("/prefix/v1/systemone");
            assertThat(decoy.getRequestCount()).isZero();
        }
    }

    @Test void concurrentDistinctEndpointsAndPublicationKeepCapturedCredentialsAndRetryBodies() throws Exception {
        try (var h = new ConsumerHarness(); var second = new MockWebServer(); var workers = Executors.newVirtualThreadPerTaskExecutor()) {
            second.start();
            var entered = new CountDownLatch(1); var release = new CountDownLatch(1);
            var count = new java.util.concurrent.atomic.AtomicInteger();
            h.provider.setDispatcher(new Dispatcher() {
                @Override public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                    if (count.incrementAndGet() == 1) { entered.countDown(); if (!release.await(10, TimeUnit.SECONDS)) throw new AssertionError("release");
                        return new MockResponse().setResponseCode(503).setHeader("Retry-After", "0").setBody("<html>busy"); }
                    return new MockResponse().setBody("{\"old\":true}");
                }
            });
            h.publish(List.of(transformedLeaf("decision", JSON.writeValueAsString(nativeRequest("old", "noul")))), h.settings());
            String generation = h.reloader.snapshot("default").generationId();
            Object shared = h.context.getBean("typeSafeTransport");
            var retired = new CopyOnWriteArrayList<String>();
            try (var registration = h.reloader.onGenerationRetired(retired::add)) {
                Future<String> old = workers.submit(invoke(h, "decision"));
                try {
                    assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
                    var settings = Map.<String,Object>of("api_key", "new-distinct-key", "base_url", second.url("/new").toString());
                    h.publish(List.of(transformedLeaf("decision", JSON.writeValueAsString(nativeRequest("new", "noul")))), settings);
                    assertThat(h.reloader.snapshot("default").generationId()).isNotEqualTo(generation);
                    second.enqueue(new MockResponse().setBody("{\"new\":true}"));
                    assertThat(workers.submit(invoke(h, "decision")).get(5, TimeUnit.SECONDS)).isEqualTo("{\"new\":true}");
                    assertThat(retired).doesNotContain(generation);
                    assertThat(h.context.getBean("typeSafeTransport")).isSameAs(shared);
                    var selected = second.takeRequest(2, TimeUnit.SECONDS);
                    assertThat(selected.getPath()).isEqualTo("/new/v1/systemone");
                    assertThat(selected.getHeader("Authorization")).isEqualTo("Bearer new-distinct-key");
                    assertThat(JSON.readTree(selected.getBody().readUtf8()).path("state").asText()).isEqualTo("new");
                } finally { release.countDown(); }
                assertThat(old.get(5, TimeUnit.SECONDS)).isEqualTo("{\"old\":true}");
                var first = h.take(); var retry = h.take();
                for (var request : List.of(first, retry)) {
                    assertThat(request.getPath()).isEqualTo("/prefix/v1/systemone");
                    assertThat(request.getHeader("Authorization")).isEqualTo("Bearer namespace-test-key");
                }
                String oldBody = first.getBody().readUtf8();
                assertThat(oldBody).isEqualTo(retry.getBody().readUtf8());
                assertThat(JSON.readTree(oldBody).path("state").asText()).isEqualTo("old");
                assertThat(h.provider.getRequestCount()).isEqualTo(2); assertThat(second.getRequestCount()).isOne();
                assertThat(h.views.stream().map(v -> v.sessionId()).distinct()).hasSize(2);
                for (var view : h.views) assertThat(h.trace(view.sessionId())).isNotEmpty();
            }
        }
    }
}
