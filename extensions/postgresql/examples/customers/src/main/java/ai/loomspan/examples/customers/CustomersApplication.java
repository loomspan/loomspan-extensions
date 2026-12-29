package ai.loomspan.examples.customers;

import ai.loomspan.api.SkillTemplate;
import java.util.Map;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;

@SpringBootConfiguration
@EnableAutoConfiguration
public class CustomersApplication {
    public static void main(String[] args) {
        try (var context = new SpringApplicationBuilder(CustomersApplication.class)
                .web(WebApplicationType.NONE).run(args)) {
            var skills = context.getBean(SkillTemplate.class);
            System.out.println(create(skills));
            System.out.println(find(skills));
        }
    }

    static String create(SkillTemplate skills) {
        return skills.invoke("default", "create-customer", Map.of("customer", Map.of(
                "name", "Ada", "address", Map.of("state", "CA"),
                "attributes", Map.of("plan", "starter")))).text();
    }

    static String find(SkillTemplate skills) {
        return skills.invoke("default", "find-customers", Map.of("state", "CA", "minimumRevenue", 0)).text();
    }
}
