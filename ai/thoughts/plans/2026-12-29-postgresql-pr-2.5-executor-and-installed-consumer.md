# PostgreSQL executor and installed customer application

## Outcome and current state

Deliver [the ticket](../tickets/postgresql-pr-2.5-executor-and-installed-consumer.md)
through the [installed application checks](2026-12-29-postgresql-pr-2.5-executor-and-installed-consumer-testing.md).
Paths below are relative to `extensions/postgresql` unless indicated.
[Research](../research/2026-12-29-postgresql-pr-2.5-executor-and-installed-consumer.md) and the current
`PostgresqlAutoConfiguration.java:7–14` show one policy and manager but no
executor. Existing code already resolves settings, opens, prepares, binds,
executes and serializes. The missing production work is one declaration,
its delegation and failure reporting. A source-only test cannot establish
that Boot loads the installed artifact or that real session resources work.

## Contract and Compatibility Impact

| Surface | Owner, evidence and treatment |
| --- | --- |
| Framework dependency | Keep beta.11-SNAPSHOT supported API only. SkillExecutor:9–23 and JavaSkillInvoker:21–39 establish discovery and exact String conversion. Framework retains authorization, validation, publication, transforms, resource lifetime and cancellation. |
| Extension consumer and internal implementation | Preserve coordinates and independent build. Add reference-only `default:postgresql` via a package-private bean. No new supported Java type, constructor, override hook or shared module. |
| Configuration and skill authors | Preserve the independent startup prefix and leaf-only selection in ConnectionSettings:34–77. Application owns YAML and credentials including foreign leaves. Update sample, guides, startup tests and root index together. |
| Result, failure and diagnostics | Return PostgresqlResults:32–54 text verbatim. Preserve terminal causes and report database evidence through v1. Existing trace consumer protocols remain unchanged. |
| External integration | Preserve the single autocommit operation and pgJDBC settings. Server effects and retrieval sizing require separate live qualification. |

Pipeline notes aligned. No supported removals or Java/Go coordination.
Exclude release publication, live execution, Cloud changes, provider guidance,
Framework edits and changes to Decisions.

## Phase 1 — Boot registration and failures

In `src/main/java/ai/loomspan/extensions/postgresql`, register a single
`PostgresqlExecutor` through PostgresqlAutoConfiguration. Inject the existing
manager and same immutable policy. Use this method body inside the error boundary.

```java
@SkillExecutor(name = "postgresql")
public String execute(SkillExecutorInvocation call) throws Exception {
    return connections.run(call, (db, statement, checkpoint) ->
        new PostgresqlResults(policy, call.resources(), checkpoint).execute(statement));
}
```

PostgresqlConnections:58–79,134–181 owns admission through physical cleanup.
Keep the result instance invocation-local on its worker. No additional timer,
parser, resource registry, transaction, retry or result conversion. Preserve
interrupt status. Catch operation exceptions at the caller before diagnostics
close. Report the actual failure message through `call.diagnostics().error`,
including available SQLSTATE and database detail from wrapped or chained SQL
exceptions. Guard against cyclic chains. Keep credentials and driver properties
out of constructed details. Preserve original messages and rethrow the same
exception even if diagnostic construction or recording fails.

For identifiable pgJDBC communication failures with the specific
`maxResultBuffer` overflow detail, distinguish driver rejection and suggest
selecting fewer rows or smaller values. Preserve other failures including
extension row, byte and session limits individually. SQLSTATE alone cannot
identify driver overflow per [driver evidence](../research/2026-12-29-postgresql-pr-2.4-results-and-binary-resources.md).
Avoid loading driver types on startup. Adjust PostgresqlStartupTest:46–83 to
expect the lightweight executor while retaining the driver, trust, settings,
thread, DataSource and shutdown checks.

- [x] Focused registration and diagnostic tests and clean pack install pass.

## Phase 2 — Independent application and installed checks

Build `examples/customers/pom.xml` outside the reactor on Java 21 with the
same Boot BOM, installed pack coordinates, Surefire and exec plugin as in
`../decisions/examples/support-triage/pom.xml:4–16`. Use a non-web Boot
main, ordinary main-resource YAML and `SkillTemplate`. Document a fresh
customers table with generated integer id, name/state text, JSONB attributes,
active default true and numeric annual_revenue default zero. Run the
[customer flow](../future/data-extension.md#example-postgresql-skills)
with a nested insert and direct matching state and zero minimum revenue.
Keep `customerId` and `minimumRevenue`. Use `create-customer` and
`find-customers` as the portable names. Use a required external configuration
or Framework variables for crm credentials. Never auto-provision a database.
Make tests exercise the same application flow and YAML.

Isolate JDBC doubles to the example test classpath. Use a test-only
`org.postgresql.Driver` with the public constructor and connect signature
that the installed pack calls. Forward to a scoped thread-safe JDBC fixture.
Fail on unplanned calls and assert the test class origin before startup.
This reaches virtual workers where thread-local construction mocks and
DriverManager registration cannot intercept direct construction. Keep actual
pgJDBC on runtime classpath and verify the test class is absent from the
example JAR. No production hook. Use a test-only loopback model fixture for
parent calls, as in Framework ExecutorResourceIntegrationTest:17–116.

- [x] Clean installed consumer verification covers the testing matrix.
- [x] Both production artifacts and runtime dependency trees exclude test fixtures.

## Skill-Authoring Documentation Impact and Phase 3 — Qualification

**Affected** in the pack README and `examples/customers/README.md`.
Correct the repository README status and link the example. Route installation,
DDL, variables, exact commands and results to the example. Keep policy,
TLS, publication, SQL and type rules, costs of fresh connections, budgets,
resource expiry, diagnosis and committed effects together in the pack guide.
Explain driver rejection independent of final output, possible buffering and
absence of a heap guarantee. Ground claims in the component tests and installed
cases below. Record only tested versions and distinguish local evidence from live.

Framework beta.11 loomspan-docs `skill-authoring/executor-skills.md` and
`java-api/java-skills.md` are **aligned** with JavaSkillInvoker and
ExecutorResourceIntegrationTest. No generic topic or coverage table change.
**Documentation drift** in the design's two camelCase declaration names
conflicts with Framework SkillIdentity:26–44. Align those two sketch names
with the executable example while retaining JSON fields and SQL. A transformed
array needs no output schema. Use the object schema on create.

- [x] Rerun [level 1](../phases/postgresql-implementation-roadmap.md#level-1--extensions)
  including Decisions, close every local deferral and record matching artifact
  evidence and level 2 handoff in the testing plan. V1 remains pending.
