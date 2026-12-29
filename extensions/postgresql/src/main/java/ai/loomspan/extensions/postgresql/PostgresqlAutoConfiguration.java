package ai.loomspan.extensions.postgresql;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@AutoConfiguration
@EnableConfigurationProperties(PostgresqlPolicy.class)
class PostgresqlAutoConfiguration {}
