# PR 2.5 — PostgreSQL: Integrate the executor and verify the installed consumer

## Outcome

An independent application installs the PostgreSQL JAR and declares customer
skills using ordinary YAML. The example proves execution through the complete
pack and produces an identifiable candidate for live qualification.

## Requirements

- Register the reference-only PostgreSQL executor once through normal Boot
  discovery. Use a Spring bean method annotated `@SkillExecutor(name = "postgresql")`
  with exactly one v1 `SkillExecutorInvocation`. Integrate PR 2.1–2.4
  configuration, SQL, connection, result and resource paths. Framework owns
  authorization, schema validation, transforms and session lifetime.
- Implement [failure semantics](../future/data-extension.md#error-handling-and-retries)
  and run JDBC work within [PR 2.3's operation lifecycle](postgresql-pr-2.3-connection-lifecycle.md#accepted-architectural-complexity).
  Use its timeout, cancellation and cleanup coordination throughout.
  Never automatically retry SQL. A write can commit before failure becomes
  observable and downstream processing cannot undo a commit. Use the existing
  Framework failure and diagnostic APIs without adding Framework exceptions,
  recovery paths or database-specific Framework behavior.
- Deliver the independent `extensions/postgresql/examples/customers` application
  using the [customer skills](../future/data-extension.md#example-postgresql-skills).
  Keep it runnable against PostgreSQL. Exercise the installed JAR locally
  with real Framework execution and controlled JDBC only in tests.
- Complete [level 1 qualification](../phases/postgresql-implementation-roadmap.md#level-1--extensions),
  consumer documentation and the handoff for live testing.

## Accepted Architectural Complexity

- **Accepted** — This installed consumer owns the [Framework integration checks](postgresql-pr-2.1-pack-configuration-and-tls.md#accepted-architectural-complexity)
  for the production executor. Verify observable PostgreSQL outcomes through
  real Framework execution. Resolve dependency mismatches before qualification.

## Acceptance criteria

- [ ] Run the roadmap's clean root validation, pack installation and
  independent consumer verification. Confirm the application resolves the
  installed JAR without pack source or internal imports. Boot discovers the
  executor once and exposes no callable skill until declared.
- [ ] Run Decisions alone and alongside PostgreSQL. Verify the packaged
  configuration loads the separate policy prefix without placeholder entries
  or an unintended DataSource. Startup, validation, publication and restoration
  make zero application database connection attempts. Include shutdown
  after publication without invocation. No pack workers start.
- [ ] Invoke the declared create and find skills. Verify a fresh connection
  per call, prepared values, expected JDBC operations and complete business
  results, including empty results. Exercise direct inputs, JSLT transforms,
  output transforms and schemas.
- [ ] Verify [PR 2.4's JSON handoff](../future/data-extension.md#result-serialization)
  with and without application mapper customization such as pretty printing.
  For identical JDBC values, verify unchanged unquoted JSON text, numeric
  precision and byte-limit outcomes before transforms. Verify JSLT can
  select nested values from the result and the output passes its schema.
- [ ] Exercise application settings through the installed executor locally
  and across namespaces. Resolve `postgresql` by name even with no owner
  entry. A missing consumer entry or credentials permits publication but
  fails invocation before JDBC, even with owner credentials available.
  Check Framework-resolved variables and driver settings for retained work
  first connecting after password or CA rotation or connection removal.
  Fresh work follows the latest successful publication. Include failed,
  identical and separate owner publications, including before first use.
  Policy changes only after engine restart.
- [ ] Invoke a shared PostgreSQL leaf from a foreign parent. Charge the
  executing leaf application's allowance across republication. Verify the
  parent and Java executor namespaces retain their own allowances.
- [ ] Two skills round-trip binary content in one session through the installed
  pack. Exercise direct handles, output-only transforms and renamed or
  duplicated input references. Invalid, expired and foreign-session
  references fail before SQL. Verify independent session limits and
  combined JSON and resource accounting. An output transform that reduces
  the result cannot bypass a row or byte limit.
- [ ] Invalid input or configuration fails before its prohibited effect.
  For PR 2.2's `WHERE id = ?` case, simulate a JDBC syntax error through the
  installed executor. Database failures preserve causes and useful diagnostics through
  `invocation.diagnostics().error(...)`, including available SQLSTATE.
  Propagate failure even if diagnostics fail. A simulated ambiguous write or
  downstream transform failure causes no replay or compensating rollback.
- [ ] Through the installed executor, distinguish an identifiable driver
  buffer failure from extension overflow. Include a write with `RETURNING`.
  Verify actionable diagnostics, no partial success, cleanup, capacity
  recovery and no replay. Hand off PR 2.4's sizing rule and the roadmap's
  PG5 live checks for verification against the same candidate.
- [ ] With controlled waits in acquisition, execution and retrieval, test
  cancellation and each earlier deadline independently. Distinguish the
  operator's acquisition and query timeouts from Framework deadlines.
  Observe stream, result set, statement and connection cleanup and verify
  subsequent work can use the recovered capacity. A caller timeout alone
  cannot establish cleanup.
- [ ] Close every local deferral and rerun affected checks on the final
  candidate. Record prerequisites, commands, resolved versions, counts,
  skips, limitations, installed JAR digest and matching POM location.
  Hand off the [mandatory live scenarios](../phases/postgresql-implementation-roadmap.md#level-2--standalone-live-postgresql-in-loomspan-cloud-test-suite)
  with the dependency versions and digest check for matching Windows and
  WSL artifacts. Keep V1 pending until the same candidate passes setup,
  every live scenario and teardown. Requalify after corrections.
- [ ] Pack and example guides explain installation, schema prerequisites,
  the customer flow and the tested combination. Show operator settings under
  `loomspan-extensions.postgresql` and application connections under
  `loomspan.executor-config`. Cover TLS, restart, publication, SQL,
  types, limits, [independent driver rejection](../future/data-extension.md#jdbc-retrieval-limits),
  diagnostics, committed writes, connection lifetime and
  resource expiry. Distinguish local evidence from live behavior and avoid
  unverified provider claims.

## Context

GitHub PR 2, ticket 5 of 5. Covers [PG6](../phases/postgresql-implementation-roadmap.md#pg6--executor-failures-and-independent-consumer)
and the Extensions portion of [PG8](../phases/postgresql-implementation-roadmap.md#pg8--release-qualification).
Integrate [PR 2.3 operation handling](postgresql-pr-2.3-connection-lifecycle.md) and
[PR 2.4 results and resources](postgresql-pr-2.4-results-and-binary-resources.md)
with the earlier configuration and binding work. Review all checkpoint
handoffs. Artifact publication, Cloud deployment, suite implementation and
Supabase verification remain separate.

Use deterministic Extensions checks with test-only JDBC doubles. No database,
Docker, Cloud installation or external credentials are needed for local
acceptance. The separate Cloud Test Suite owns [live verification](../future/data-extension.md#release-and-provider-verification)
of the same candidate before V1 release. Keep changes in this repository.

## Execution profile

- **Recommended:** Full 6-Step Pipeline
- **Confidence:** high
- **Rationale:** Executor registration, external effects, cancellation and independent installation require end-to-end evidence.
- **Reassessment triggers:** Any unresolved earlier contract, physical cleanup failure or incompatible Framework artifact changes the integration scope.

## Pipeline notes

- Read the linked design sections as settled requirements and the roadmap
  as the verification plan. Choose implementation details within those bounds.
  Revisit a decision only if new evidence exposes a material conflict. Record
  the evidence and affected guarantee, then continue independent work.
- Stay on the PR 2 branch. Local commits need no sync. Under the
  [checkpoint rules](../phases/postgresql-implementation-roadmap.md#local-checkpoints),
  temporary breakage of dependent builds or tests is allowed. Keep checks
  enabled. Record affected checks, exact failures, causes, follow-up owners
  and required reruns. PR 2.5 must close every local deferral before sign-off.
- Prefer clean pre-release breaking changes within scope. Update affected
  callers, tests, fixtures and examples directly. Omit shims, aliases and
  migration paths. Document current behavior without design history or
  ticket sequencing.
