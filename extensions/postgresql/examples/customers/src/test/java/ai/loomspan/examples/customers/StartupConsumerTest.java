package ai.loomspan.examples.customers;

import static org.assertj.core.api.Assertions.*;

import ai.loomspan.api.*;
import java.nio.file.Path;
import java.util.*;
import javax.sql.DataSource;
import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordingFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.postgresql.Driver;

class StartupConsumerTest extends Consumer {
    @Test
    void installedAndUnused(@TempDir Path dir) throws Exception {
        var events = dir.resolve("starts.jfr");
        try (var recording = new Recording()) {
            recording.enable("jdk.ThreadStart").withStackTrace();
            recording.enable("jdk.VirtualThreadStart").withStackTrace();
            recording.start();
            String previous = null;
            var config = config("default", CRM, "{}");
            for (int i = 0; i < 2; i++) {
                start(POLICY + "max-rows=3");
                assertThat(context.getBeansOfType(DataSource.class)).isEmpty();
                var executors = Arrays.stream(context.getBeanDefinitionNames())
                        .map(context::getType).filter(Objects::nonNull)
                        .flatMap(type -> Arrays.stream(type.getMethods()))
                        .filter(m -> m.isAnnotationPresent(SkillExecutor.class))
                        .filter(m -> m.getAnnotation(SkillExecutor.class).name().equals("postgresql")).toList();
                assertThat(executors).singleElement().satisfies(m -> assertThat(m.getDeclaringClass()
                        .getProtectionDomain().getCodeSource().getLocation().toString())
                        .endsWith("/loomspan-postgresql/0.1.0-SNAPSHOT/loomspan-postgresql-0.1.0-SNAPSHOT.jar"));
                assertThat(reload.snapshot("default").skills()).isEmpty();
                assertThatThrownBy(() -> invoke("default", "postgresql")).isInstanceOf(SkillException.class);
                assertThat(reload.validate("default", List.of(QUERY), config).valid()).isTrue();
                publish("default", config, Map.of(), QUERY);
                var catalog = reload.snapshot("default");
                assertThat(catalog.skill("query")).isPresent();
                assertThat(catalog.generationId()).isNotEqualTo(previous);
                previous = catalog.generationId();
                context.close();
                assertThat(Driver.attempts.get()).isZero();
            }
            recording.stop();
            recording.dump(events);
        }
        try (var file = new RecordingFile(events)) {
            while (file.hasMoreEvents()) {
                var event = file.readEvent();
                if (event.getEventType().getName().equals("jdk.VirtualThreadStart")) {
                    // The JVM records this event before the worker enters pack code.
                    assertThat(event.getThread().getJavaName()).isNotIn("postgresql-operation", "postgresql-stop");
                } else if (event.getStackTrace() != null) {
                    assertThat(event.getStackTrace().getFrames()).noneMatch(frame ->
                            frame.getMethod().getType().getName().startsWith("ai.loomspan.extensions.postgresql."));
                }
            }
        }
    }
}
