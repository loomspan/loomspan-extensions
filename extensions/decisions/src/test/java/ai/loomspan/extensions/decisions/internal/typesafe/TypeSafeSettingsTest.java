package ai.loomspan.extensions.decisions.internal.typesafe;

import static org.assertj.core.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TypeSafeSettingsTest {
    @Test void consumerKeyIsRequired() {
        var owner = Map.<String,Object>of("api_key", "owner");
        for (var consumer : List.of(Map.<String,Object>of(), Map.<String,Object>of("api_keey", "billing")))
            assertThatThrownBy(() -> TypeSafeSettings.capture(owner, consumer)).hasMessageContaining("consumerExecutorConfig.api_key");
    }

    @Test void unusedConsumerFieldsAreIgnored() {
        var consumer = new HashMap<String,Object>();
        consumer.put("api_key", " billing ${LITERAL} ");
        consumer.put("unknown", true);
        for (Object url : Arrays.asList(null, "", 42, List.of(), "not a URL", "http://localhost/other")) {
            consumer.put("base_url", url);
            var captured = TypeSafeSettings.capture(Map.of("base_url", "http://localhost/owner"), consumer);
            assertThat(captured.apiKey()).isEqualTo(" billing ${LITERAL} ");
            assertThat(captured.endpoint().getPath()).isEqualTo("/owner/v1/systemone");
        }
        for (Object unusedKey : Arrays.asList(null, 42, "", "bad\r\nheader")) {
            var owner = new HashMap<String,Object>(); owner.put("api_key", unusedKey);
            assertThat(TypeSafeSettings.capture(owner, consumer).apiKey()).isEqualTo(" billing ${LITERAL} ");
        }
    }

    @Test void executorSettingsPreservePrefixAndConsumerCredentials() {
        var consumer = Map.<String,Object>of("api_key", " key ${LITERAL} ");
        var settings = TypeSafeSettings.capture(Map.of("base_url", "http://localhost:82/api%20x///"), consumer);
        assertThat(settings.apiKey()).isEqualTo(" key ${LITERAL} ");
        assertThat(settings.endpoint().toString()).isEqualTo("http://localhost:82/api%20x/v1/systemone");
        assertThat(TypeSafeSettings.capture(Map.of(), consumer).endpoint().toString()).isEqualTo("https://api.typesafe.ai/v1/systemone");
        assertThatThrownBy(() -> TypeSafeSettings.capture(Map.of("extra", true), consumer)).hasMessageContaining("executorConfig.extra");
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {" ", "\t", "bad\r\nheader", "bad\u0000header", "bad\u007f", "bad\u0080"})
    void invalidPresentKeyFails(String value) {
        var consumer = new HashMap<String,Object>(); consumer.put("api_key", value);
        assertThatThrownBy(() -> TypeSafeSettings.capture(Map.of("api_key", "owner"), consumer))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("consumerExecutorConfig.api_key");
    }

    @ParameterizedTest @NullAndEmptySource
    @ValueSource(strings = {" ", "http://", "ftp://localhost", "//localhost", "http://user@localhost", "http://localhost?a=b",
            "http://localhost/#x", "http://localhost:65536", "http://localhost:-2", "http://localhost:", " http://localhost",
            "http://localhost/ ", "http://invalid_host"})
    void invalidPresentUrlFails(String value) {
        var settings = new HashMap<String,Object>(); settings.put("base_url", value);
        assertThatThrownBy(() -> TypeSafeSettings.capture(settings, Map.of("api_key", "valid")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("executorConfig.base_url");
    }

    @Test void nonStringsFailAtSelectedPath() {
        assertThatThrownBy(() -> TypeSafeSettings.capture(Map.of("api_key", "owner"), Map.of("api_key", 42)))
                .hasMessageContaining("consumerExecutorConfig.api_key");
        assertThatThrownBy(() -> TypeSafeSettings.capture(Map.of("base_url", 42), Map.of("api_key", "valid")))
                .hasMessageContaining("executorConfig.base_url");
    }

    @Test void capturedValueDoesNotTrackLaterMapChanges() {
        var owner = new HashMap<String,Object>(); owner.put("base_url", "http://localhost/old");
        var consumer = new HashMap<String,Object>(); consumer.put("api_key", "old");
        var old = TypeSafeSettings.capture(owner, consumer);
        consumer.put("api_key", "new"); owner.put("base_url", "http://localhost/new");
        assertThat(old.apiKey()).isEqualTo("old");
        assertThat(old.endpoint().getPath()).isEqualTo("/old/v1/systemone");
        assertThat(TypeSafeSettings.capture(owner, consumer).apiKey()).isEqualTo("new");
    }
}
