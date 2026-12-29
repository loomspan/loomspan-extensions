# Loomspan Extensions

Loomspan Extensions provides independently installable executor packs for
[Loomspan Framework](https://github.com/loomspan/loomspan-framework). Each pack
adds an executor that your application can reference from a YAML skill. Your
application defines the skill name, inputs and access rules.

## Choose an extension

| Extension guide | YAML executor | What it does | Runnable example |
| --- | --- | --- | --- |
| [Decisions](extensions/decisions/README.md) | `typesafe` | Evaluate TypeSafe Choice, Noul and Score questions and return the provider's JSON response. | [Support triage](extensions/decisions/examples/support-triage/README.md) |
| [PostgreSQL](extensions/postgresql/README.md) | `postgresql` | Run one prepared SQL statement on a named connection and return rows or an affected-row count. | [Customers](extensions/postgresql/examples/customers/README.md) |

Both packs are unpublished Maven snapshots. Follow the extension guide for
its dependency coordinates, configuration, limits and tested versions.
Install only the packs your engine needs. Spring Boot discovers their executors
automatically. A skill becomes callable when your application declares it.

For example, the [customer lookup skill](extensions/postgresql/examples/customers/src/main/resources/skills/find-customers.yaml)
declares `executor: postgresql`, selects the `crm` connection and binds its inputs
to named SQL parameters. The application calls `find-customers`.

## Build and verify locally

Use Java 21 and Maven 3.9 or later. Follow the
[Framework JSLT build guide](https://github.com/loomspan/loomspan-framework/blob/main/docs/building-jslt.md)
and install the Framework starter from the Framework checkout with
`./mvnw -B install` (`./mvnw.cmd -B install` on Windows). Use the same local
Maven repository for Framework, the packs and the examples.

From this repository's root, build and install both packs, then verify the
independent applications against the installed JARs.

```shell
mvn -B clean install
mvn -B -f extensions/decisions/examples/support-triage/pom.xml clean verify
mvn -B -f extensions/postgresql/examples/customers/pom.xml clean verify
```

The [root POM](pom.xml) aggregates the two packs. Each pack owns its version
and dependencies. The examples build separately so they exercise the same
packaged artifacts an application uses.

Local tests use HTTP fixtures and a test JDBC driver. They require no provider
credentials or database server. The [Customers guide](extensions/postgresql/examples/customers/README.md#run-against-postgresql)
also explains how to run the application against a real PostgreSQL database.
