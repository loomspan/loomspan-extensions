# Loomspan Extensions

Independently versioned executor packs for Loomspan Framework.

The Decisions module provides a reference-only TypeSafe executor, shared transport
and a runnable packaged-artifact support-triage example. It has not been published.
Start with [Loomspan Decisions](extensions/decisions/README.md).

[Loomspan PostgreSQL](extensions/postgresql/README.md) registers a reference-only
executor for prepared statements on named connections. The independent
[customers application](extensions/postgresql/examples/customers/README.md)
shows how to declare and invoke two YAML skills. The pack is unpublished.

## Local development

The starting build uses Java 21 and Maven 3.9 or later, matching the Framework's
current Java baseline. Validate all module descriptors from this directory:

```shell
mvn validate
mvn -f extensions/decisions/pom.xml verify
mvn -f extensions/postgresql/pom.xml verify
```

The root POM aggregates local builds. Each extension owns its own POM and version
and can be built directly. The pack README records its tested local Framework,
Boot and client dependencies and explains local dependency installation.

## Planning source

For PostgreSQL, use the [data extension design](ai/thoughts/future/data-extension.md)
for product decisions and the [implementation roadmap](ai/thoughts/phases/postgresql-implementation-roadmap.md)
for ticket order and acceptance evidence.

For the Decisions extraction, the authoritative roadmap and its companion
documents are archived in the sibling `loomspan-framework` repository. Read
the roadmap from the last revision before its removal with
`git -C ../loomspan-framework show ef6526fe:ai/thoughts/phases/executor-packs-and-typesafe-extraction-roadmap.md`.
Keep the extraction contracts in Framework.

## Layout

| Location | Purpose |
| --- | --- |
| `pom.xml` | Local reactor build |
| `extensions/decisions/pom.xml` | Independently versioned pack |
| `extensions/decisions/src/main/` | Pack implementation and resources |
| `extensions/decisions/src/test/` | Pack tests and deterministic provider fixtures |
| `extensions/decisions/examples/support-triage/` | Runnable consumer and installed-JAR verification |
| `extensions/postgresql/` | PostgreSQL pack, configuration guide and controlled JDBC checks |
| `extensions/postgresql/examples/customers/` | Runnable application and installed-JAR verification |

The pack README is the initial documentation index. Additional documentation and
tooling directories can be added as implemented behavior needs them.
