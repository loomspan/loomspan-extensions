# Customers with Loomspan PostgreSQL

[CustomersApplication](src/main/java/ai/loomspan/examples/customers/CustomersApplication.java)
runs two YAML skills through `SkillTemplate`. A run **inserts one customer**
and then queries active California customers. Use a dedicated test database.
No model service is required.

## Verify locally without a database

Use Java 21 and Maven 3.9+. Follow the [pack prerequisites](../../README.md#install-and-verify)
to install the pinned JSLT and Framework artifacts first. From the Extensions root run

```shell
mvn -B -f extensions/postgresql/pom.xml clean install
mvn -B -f extensions/postgresql/examples/customers/pom.xml clean verify
```

The example builds independently against the installed
`ai.loomspan.extensions:loomspan-postgresql:0.1.0-SNAPSHOT`. The local checks
use Framework 1.0.0-beta.11-SNAPSHOT, Boot 4.2.0-RC2, JSLT
0.1.15-jackson3-cf30e6d, Jackson 3.1.8 and pgJDBC 42.7.14.
[Tests](src/test/java/ai/loomspan/examples/customers) use a test-only JDBC
driver and a loopback model for multi-skill sessions. They verify application
behavior with controlled JDBC results. Live server behavior remains unverified.

## Run against PostgreSQL

In a fresh schema on the application's search path, create this table separately.

```sql
CREATE TABLE customers (
    id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL,
    state text NOT NULL,
    attributes jsonb NOT NULL,
    active boolean NOT NULL DEFAULT true,
    annual_revenue numeric NOT NULL DEFAULT 0
);
```

Use a role with schema access and INSERT and SELECT privileges on this table.
[crm.yaml](crm.yaml) defines the `crm` connection under
`loomspan.executor-config.default.postgresql.connections`. Supply
`CRM_HOST`, `CRM_DATABASE`, `CRM_USER` and `CRM_PASSWORD` in the process
environment. Use the server hostname alone. The default port is 5432 and
`verify-full` requires a matching hostname and trusted certificate.
For a private CA, add `ssl_ca_certificate: { $var: CRM_CA }` beside
`password` and provide the PEM text. See [transport security](../../README.md#transport-security)
and [engine policy](../../README.md#engine-operators) for the trust and restart rules.

Run from the example directory with the runtime classpath.

```shell
cd extensions/postgresql/examples/customers
mvn -B compile exec:java "-Dexec.args=--spring.config.additional-location=file:./crm.yaml"
```

[create-customer](src/main/resources/skills/create-customer.yaml) extracts
the name, nested address state and attributes via JSLT. The insert binds
`Ada`, `CA` and a JSONB object. It projects the generated ID from
`.rows[0].id` and checks the published object against the output schema.

[find-customers](src/main/resources/skills/find-customers.yaml) binds
`state` and `minimumRevenue` directly to `CA` and zero. It returns
`.rows` in descending revenue order, including `[]` when no rows match.
On a fresh table with the first generated ID of 1, expect the following values.

```json
{"customerId":1}
[{"id":1,"name":"Ada","annual_revenue":0,"attributes":{"plan":"starter"}}]
```

Each call uses a separate autocommit connection. A later failure cannot
undo a committed insert. Check actual database effects before rerunning.
For SQLSTATE, independent driver and output limits, and session-scoped
binary references, see the [pack guide](../../README.md#diagnosing-failures).
