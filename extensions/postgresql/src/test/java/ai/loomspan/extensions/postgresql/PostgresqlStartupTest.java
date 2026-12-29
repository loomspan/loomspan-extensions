package ai.loomspan.extensions.postgresql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ai.loomspan.api.SkillExecutor;
import ai.loomspan.api.extensions.v1.SkillExecutorInvocation;
import java.nio.file.Path;
import java.util.Arrays;
import java.time.Duration;
import java.util.Set;
import javax.sql.DataSource;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordingFile;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ByteArrayResource;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PostgresqlStartupTest {
    @EnableAutoConfiguration
    static class App {}

    private static final String PREFIX = "loomspan-extensions.postgresql.";
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(App.class)
            .withPropertyValues("loomspan.skills.locations=classpath:/no-startup-skills/*.yaml");

    @Test
    void strictPolicy() {
        runner.run(context -> assertThat(context).hasNotFailed());
        runner.withPropertyValues(PREFIX + "typo=true").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining(PREFIX + "typo");
        });
        runner.withPropertyValues("loomspan.typo=true").run(context ->
                assertThat(context.getStartupFailure()).hasStackTraceContaining("loomspan.typo"));
    }

    @Test
    void registration() {
        runner.run(context -> {
            var methods = Arrays.stream(context.getBeanDefinitionNames())
                    .map(context::getType).filter(java.util.Objects::nonNull)
                    .flatMap(type -> Arrays.stream(type.getMethods()))
                    .filter(method -> method.isAnnotationPresent(SkillExecutor.class))
                    .filter(method -> method.getAnnotation(SkillExecutor.class).name().equals("postgresql"))
                    .toList();
            assertThat(methods).singleElement().satisfies(method -> {
                assertThat(method.getAnnotation(SkillExecutor.class).namespace()).isEqualTo("default");
                assertThat(method.getParameterTypes()).containsExactly(SkillExecutorInvocation.class);
                assertThat(method.getReturnType()).isEqualTo(String.class);
            });
        });
    }

    @Order(1)
    @Test
    void unusedEngine(@TempDir Path directory) throws Exception {
        Path events = directory.resolve("startup.jfr");
        var retained = new java.util.concurrent.atomic.AtomicReference<PostgresqlConnections>();
        try (var recording = new Recording()) {
            recording.enable("jdk.ClassLoad");
            recording.enable("jdk.ThreadStart").withStackTrace();
            recording.enable("jdk.VirtualThreadStart").withStackTrace();
            recording.start();
            runner.run(context -> {
                assertThat(context).hasSingleBean(PostgresqlPolicy.class).doesNotHaveBean(DataSource.class);
                assertThat(context).hasSingleBean(PostgresqlConnections.class);
                retained.set(context.getBean(PostgresqlConnections.class));
                assertThat(context.containsBean("typeSafeExecutor")).isEqualTo(Boolean.getBoolean("bothPacks"));
                assertThat(context.getBean(PostgresqlPolicy.class)).isEqualTo(
                        new PostgresqlPolicy(20, 5, Duration.ofSeconds(5), Duration.ofSeconds(30),
                                10000, 10485760, Set.of("verify-full")));
            });
            recording.stop();
            recording.dump(events);
        }
        assertThatThrownBy(() -> retained.get().run(new Fixtures.Request("app:leaf").invocation,
                (db, statement, checkpoint) -> null)).hasMessageContaining("closed");
        try (var file = new RecordingFile(events)) {
            while (file.hasMoreEvents()) {
                var event = file.readEvent();
                if (event.getEventType().getName().equals("jdk.ClassLoad")) {
                    assertThat(event.getClass("loadedClass").getName()).doesNotMatch(
                            "org[.]postgresql[.].*|ai[.]loomspan[.]extensions[.]postgresql[.].*(Trust|Factory|Settings)");
                } else if (event.getEventType().getName().equals("jdk.VirtualThreadStart")) {
                    // The JVM records this event before the worker enters pack code.
                    assertThat(event.getThread().getJavaName()).isNotIn("postgresql-operation", "postgresql-stop");
                } else if (event.getStackTrace() != null) {
                    assertThat(event.getStackTrace().getFrames()).noneMatch(frame -> {
                        String name = frame.getMethod().getType().getName();
                        return name.startsWith(getClass().getPackageName() + ".")
                                && !name.startsWith(getClass().getName());
                    });
                }
            }
        }
    }

    @Test
    void restartAppliesOverrides() {
        for (int limit : new int[]{1, 8}) {
            runner.withPropertyValues(PREFIX + "max-concurrent-operations=4",
                    PREFIX + "max-concurrent-operations-per-application=" + limit,
                    PREFIX + "acquisition-timeout=300ms", PREFIX + "query-timeout=2m",
                    PREFIX + "max-rows=70", PREFIX + "max-result-bytes=4000000000",
                    PREFIX + "permitted-ssl-modes=verify-full,disable").run(context -> {
                var policy = context.getBean(PostgresqlPolicy.class);
                assertThat(policy).isEqualTo(new PostgresqlPolicy(4, limit, Duration.ofMillis(300),
                        Duration.ofMinutes(2), 70, 4000000000L, Set.of("disable", "verify-full")));
                assertThatThrownBy(() -> policy.permittedSslModes().clear())
                        .isInstanceOf(UnsupportedOperationException.class);
            });
        }
        runner.withPropertyValues(PREFIX + "permitted-ssl-modes=disable").run(context ->
                assertThat(context.getBean(PostgresqlPolicy.class).permittedSslModes()).containsExactly("disable"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"max-concurrent-operations: 2.5", "max-concurrent-operations-per-application: 1.2",
            "max-rows: 2 9", "max-result-bytes: 15.9"})
    void malformedYamlCountsFailStartup(String setting) throws Exception {
        var source = new YamlPropertySourceLoader().load("policy",
                new ByteArrayResource((PREFIX + setting).getBytes(java.nio.charset.StandardCharsets.UTF_8))).getFirst();
        runner.withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(source))
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining(setting.split(":")[0]);
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"max-concurrent-operations=0", "max-concurrent-operations-per-application=-1",
            "acquisition-timeout=0s", "query-timeout=-1s", "query-timeout=1000000d", "query-timeout=",
            "acquisition-timeout=bad", "max-rows=-3", "max-rows=1.1", "max-rows=", "max-rows=2147483648",
            "max-result-bytes=0", "max-result-bytes=99999999999999999999", "permitted-ssl-modes=",
            "permitted-ssl-modes=prefer", "connections.crm.password=password", "unknown.nested=value"})
    void invalidPolicyFailsStartup(String setting) {
        runner.withPropertyValues(PREFIX + setting).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining(setting.split("=")[0]);
        });
    }
}
