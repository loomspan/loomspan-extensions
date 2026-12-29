package ai.loomspan.examples.customers;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.postgresql.Driver;
import org.postgresql.util.PGobject;
import tools.jackson.databind.ObjectMapper;

class CustomersTest extends Consumer {
    @Test
    void customerFlow() {
        start("spring.config.additional-location=file:./crm.yaml", "loomspan.skills.locations=classpath:/skills/**/*.yaml",
                "CRM_HOST=db.example.org", "CRM_DATABASE=crm", "CRM_USER=demo", "CRM_PASSWORD=fixture");
        assertThatThrownBy(() -> skills.invoke("default", "create-customer", Map.of())).hasStackTraceContaining("customer");
        assertThat(Driver.attempts.get()).isZero();

        var insert = new Jdbc("id:int4", new Object[]{103L});
        assertThat(JSON.readTree(CustomersApplication.create(skills))).isEqualTo(JSON.readTree("{\"customerId\":103}"));
        assertThat(insert.url).isEqualTo("jdbc:postgresql://db.example.org:5432/crm");
        assertThat(insert.properties).containsEntry("user", "demo").containsEntry("password", "fixture");
        assertThat(insert.sql.strip()).isEqualToNormalizingNewlines("""
                INSERT INTO customers (name, state, attributes)
                VALUES (?, ?, ?)
                RETURNING id""");
        assertThat(insert.binds).hasSize(3).startsWith("Ada", "CA");
        var jsonb = (PGobject) insert.binds.get(2);
        assertThat(jsonb.getType()).isEqualTo("jsonb");
        assertThat(jsonb.getValue()).isEqualTo("{\"plan\":\"starter\"}");
        insert.completed();

        String columns = "id:int4 name:text annual_revenue:numeric attributes:jsonb";
        var find = new Jdbc(columns, new Object[]{102L, "Bo", BigDecimal.TEN, "{\"nested\":[1]}"},
                new Object[]{103L, "Ada", BigDecimal.ZERO, jsonb.getValue()});
        assertThat(JSON.readTree(CustomersApplication.find(skills))).isEqualTo(JSON.readTree("""
                [{"id":102,"name":"Bo","annual_revenue":10,"attributes":{"nested":[1]}},
                 {"id":103,"name":"Ada","annual_revenue":0,"attributes":{"plan":"starter"}}]
                """));
        assertThat(find.sql.strip()).isEqualToNormalizingNewlines("""
                SELECT id, name, annual_revenue, attributes
                FROM customers
                WHERE state = ?
                  AND annual_revenue >= ?
                  AND active = true
                ORDER BY annual_revenue DESC""");
        assertThat(find.binds).containsExactly("CA", 0);
        find.completed();
        var empty = new Jdbc(columns);
        assertThat(CustomersApplication.find(skills)).isEqualTo("[]");
        empty.completed();
        assertThat(Driver.attempts.get()).isEqualTo(3);
    }

    static class Pretty {
        @org.springframework.context.annotation.Bean
        ObjectMapper mapper() {
            return JSON.rebuild().enable(tools.jackson.databind.SerializationFeature.INDENT_OUTPUT).build();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void exactHandoff(boolean pretty) throws Exception {
        String amount = "123456789012345678901234.12345678901234567890";
        String rows = "{\"rows\":[{\"amount\":" + amount + ",\"attributes\":{\"nested\":{\"name\":\"Å\"}}}]}";
        int size = rows.getBytes(StandardCharsets.UTF_8).length;
        for (int limit : new int[]{size, size - 1}) {
            boot(pretty ? Pretty.class : CustomersApplication.class, POLICY + "max-result-bytes=" + limit);
            var mapper = context.getBeanProvider(ObjectMapper.class).getIfAvailable(ObjectMapper::new);
            assertThat(mapper.writeValueAsString(Map.of("nested", 1)).contains("\n")).isEqualTo(pretty);
            publish(QUERY, leaf("select-name", "SELECT amount, attributes FROM customers", """
                    output_transform:
                      language: jslt
                      expression: '{"name": .rows[0].attributes.nested.name}'
                    output_schema:
                      type: object
                      properties: {name: {type: string}}
                      required: [name]
                    """));
            for (var skill : List.of("query", "select-name")) {
                var jdbc = new Jdbc("amount:numeric attributes:jsonb",
                        new Object[]{new BigDecimal(amount), "{\"nested\":{\"name\":\"Å\"}}"});
                if (size == limit) {
                    var text = invoke("default", skill);
                    assertThat(raw()).isEqualTo(rows);
                    if (skill.equals("query")) assertThat(text).isEqualTo(rows);
                    else assertThat(JSON.readTree(text)).isEqualTo(JSON.readTree("{\"name\":\"Å\"}"));
                } else {
                    assertThatThrownBy(() -> invoke("default", skill)).hasStackTraceContaining("max-result-bytes");
                }
                jdbc.completed();
            }
            var update = new Jdbc();
            assertThat(query()).isEqualTo("{\"affectedRows\":0}");
            update.completed();
        }
    }
}
