package ai.loomspan.decisions.internal.typesafe;

import static org.assertj.core.api.Assertions.*;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TypeSafeSettingsTest {
    @Test void consumerKeySelectionAndEndpointOwnership() {
        var owner = new HashMap<String,Object>(); owner.put("base_url", "http://localhost/gateway");
        var consumer = new HashMap<String,Object>(); consumer.put("api_key", " billing ");
        var captured = TypeSafeSettings.capture(owner, consumer);
        assertThat(captured.apiKey()).isEqualTo(" billing ");
        assertThat(captured.endpoint().getPath()).isEqualTo("/gateway/v1/systemone");
        owner.put("api_key", null);
        assertThat(TypeSafeSettings.capture(owner, consumer).apiKey()).isEqualTo(" billing ");
        owner.put("api_key", "owner");
        for (Object invalid : java.util.Arrays.asList(null, "", " ", 3, "bad\r\nheader", "bad\u007f")) {
            consumer.put("api_key", invalid);
            assertThatThrownBy(() -> TypeSafeSettings.capture(owner, consumer)).hasMessageContaining("consumerExecutorConfig.api_key");
        }
        for (Object url : java.util.Arrays.asList(null, "", "http://localhost/gateway")) {
            consumer.clear(); consumer.put("base_url", url);
            assertThatThrownBy(() -> TypeSafeSettings.capture(owner, consumer)).hasMessageContaining("consumerExecutorConfig.base_url");
        }
        assertThatThrownBy(() -> TypeSafeSettings.capture(Map.of("api_key", "valid", "extra", true), Map.of()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("executorConfig.extra");
        assertThatThrownBy(() -> TypeSafeSettings.capture(owner, Map.of("unknown", true))).hasMessageContaining("consumerExecutorConfig.unknown");
        consumer.clear();
        assertThat(TypeSafeSettings.capture(owner, consumer).apiKey()).isEqualTo("owner");
        consumer.put("api_key", "new"); owner.put("base_url", "http://localhost/new");
        assertThat(captured.apiKey()).isEqualTo(" billing ");
        assertThat(captured.endpoint().getPath()).isEqualTo("/gateway/v1/systemone");
    }

    @Test void executorSettingsPreservePrefixAndVerbatimCredentials() {
        var settings = TypeSafeSettings.capture(Map.of("api_key", " key ${LITERAL} ", "base_url", "http://localhost:82/api%20x///"), Map.of());
        assertThat(settings.apiKey()).isEqualTo(" key ${LITERAL} ");
        assertThat(settings.endpoint().toString()).isEqualTo("http://localhost:82/api%20x/v1/systemone");
        assertThat(TypeSafeSettings.capture(Map.of("api_key", "x"), Map.of()).endpoint().toString())
                .isEqualTo("https://api.typesafe.ai/v1/systemone");
        assertThatThrownBy(() -> TypeSafeSettings.capture(Map.of(), Map.of())).hasMessageContaining("executorConfig.api_key");
    }

    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {" ", "\t", "bad\r\nheader", "bad\u0000header"})
    void invalidPresentKeyFails(String value) {
        var settings = new HashMap<String,Object>();
        settings.put("api_key", value);
        assertThatThrownBy(() -> TypeSafeSettings.capture(settings, Map.of()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("executorConfig.api_key");
    }

    @ParameterizedTest @NullAndEmptySource
    @ValueSource(strings = {" ", "http://", "ftp://localhost", "//localhost", "http://user@localhost", "http://localhost?a=b",
            "http://localhost/#x", "http://localhost:65536", "http://localhost:-2", "http://localhost:", " http://localhost",
            "http://localhost/ ", "http://invalid_host"})
    void invalidPresentUrlFails(String value) {
        var settings = new HashMap<String,Object>();
        settings.put("api_key", "valid");
        settings.put("base_url", value);
        assertThatThrownBy(() -> TypeSafeSettings.capture(settings, Map.of()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("executorConfig.base_url");
    }

    @Test void nonStringsFailAtExecutorPath() {
        for (String name : new String[]{"api_key", "base_url"}) {
            var values = new HashMap<String,Object>();
            values.put("api_key", "valid");
            values.put(name, 42);
            assertThatThrownBy(() -> TypeSafeSettings.capture(values, Map.of())).hasMessageContaining("executorConfig." + name);
        }
    }

    @Test void capturedValueDoesNotTrackLaterMapChanges() {
        var values = new HashMap<String,Object>();
        values.put("api_key", "old");
        values.put("base_url", "http://localhost/old");
        var old = TypeSafeSettings.capture(values, Map.of());
        values.put("api_key", "new");
        values.put("base_url", "http://localhost/new");
        assertThat(old.apiKey()).isEqualTo("old");
        assertThat(old.endpoint().getPath()).isEqualTo("/old/v1/systemone");
        assertThat(TypeSafeSettings.capture(values, Map.of()).apiKey()).isEqualTo("new");
    }
}
