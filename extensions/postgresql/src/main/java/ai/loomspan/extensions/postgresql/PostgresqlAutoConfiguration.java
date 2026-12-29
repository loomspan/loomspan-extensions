package ai.loomspan.extensions.postgresql;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@EnableConfigurationProperties(PostgresqlPolicy.class)
class PostgresqlAutoConfiguration {
    @Bean
    PostgresqlExecutor postgresqlExecutor(PostgresqlConnections connections, PostgresqlPolicy policy) {
        return new PostgresqlExecutor(connections, policy);
    }

    @Bean(destroyMethod = "close")
    PostgresqlConnections postgresqlConnections(PostgresqlPolicy policy) {
        return new PostgresqlConnections(policy, System::nanoTime,
                (url, properties) -> new org.postgresql.Driver().connect(url, properties));
    }
}
