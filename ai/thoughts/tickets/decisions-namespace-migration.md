# Decisions: Migrate Maven and Java namespaces

## Outcome

Developers install the unpublished Decisions pack as
`ai.loomspan.extensions:loomspan-decisions:0.1.0-SNAPSHOT`. The pack demonstrates
the official extension naming convention before PostgreSQL implementation begins.
Existing TypeSafe YAML skills continue to work unchanged.

## Requirements

- Change only the Decisions Maven group from `ai.loomspan` to
  `ai.loomspan.extensions`. Retain the artifact ID, independent version, module
  directory, Framework dependencies, root aggregator and example application identity.
- Move the pack's production and test Java packages from `ai.loomspan.decisions`
  to `ai.loomspan.extensions.decisions`. Keep Spring Boot discovery, packaged
  metadata, tests, fixtures, the independent support-triage consumer and current
  installation documentation consistent with the new identity.
- Preserve the reference-only `default:typesafe` registration, v1 invocation,
  configuration ownership, provider requests, result fidelity, failures, retries
  and lifecycle. Keep the consumer independent of pack implementation classes.

## Acceptance criteria

- [ ] A clean standalone install produces the new coordinates and matching
  embedded Maven metadata. The JAR contains the relocated classes and valid
  Boot auto-configuration import, with no old Decisions classes or registrations.
  The module still builds independently of the aggregator.
- [ ] The support-triage dependency resolves the new installed JAR without
  the old artifact on its classpath. Its packaged-artifact check verifies the
  new metadata path and its import guard covers the relocated implementation.
- [ ] Normal Boot startup discovers the executor once. The existing declared
  triage skill runs against the local stub with unchanged YAML, native request
  and complete result. Installation alone exposes no callable TypeSafe skill.
- [ ] Pack and consumer tests pass with deterministic fixtures, including
  same-namespace execution, foreign consumer credentials, missing consumer
  credentials failing before HTTP, retry behavior and shutdown.
- [ ] Active build files, sources, resources, fixtures and installation guidance
  in this repository use the new identity wherever they reference Decisions.
  The documented demo runs from the installed artifact. Record any external
  consumers and documentation needing coordinated updates in the handoff.

## Context

This is a follow-up owned by `loomspan-extensions/extensions/decisions`.
See [extension independence](../future/data-extension.md#extension-independence)
and [installed build verification](../../../extensions/decisions/docs/tested-builds.md).
Use the documented local Framework starter and pinned JSLT prerequisite.
From the Extensions root, verify with local stubs and test credentials only.

```powershell
mvn -B validate
mvn -B -f extensions/decisions/pom.xml clean install
mvn -B -f extensions/decisions/examples/support-triage/pom.xml clean verify
mvn -B -f extensions/decisions/examples/support-triage/pom.xml -DskipTests compile exec:java
```

Coordinate the old dependency examples in Framework's `README.md` and
`agent-skills/loomspan-docs/references/skill-authoring/typesafe-skills.md`
with Framework maintainers. External edits and PostgreSQL implementation
are outside this ticket. Acceptance is repository-local. External follow-up
is separate from local verification. Live provider evaluation and
`loomspan-sidecar-test-suite` are separate work and never gate this migration.

## Execution profile

- **Recommended:** Full 6-Step Pipeline
- **Confidence:** high
- **Rationale:** The intentional dependency break affects installed consumers
  and Spring Boot discovery across separately built artifacts.
- **Reassessment triggers:** Reassess scope if published consumers, supported
  Java imports or additional external integrations surface.

## Pipeline notes

- Replacing the old Decisions coordinates and package prefix is intentional.
  Do not publish a relocation POM, preserve aliases or add compatibility classes.
  Keep the Framework API namespace and the example's own Java package intact.
- The archived Framework extraction roadmap at `ef6526fe`,
  `ai/thoughts/phases/executor-packs-and-typesafe-extraction-roadmap.md`,
  treated the initial coordinates as provisional. Its policy below applies
  only within this ticket's scope. No Framework, Console or MCP changes are authorized.

> Breaking-change policy: This is pre-release development. Destructive changes to
> the scoped Java APIs, configuration, traces, MCP contracts, and Loomspan Console
> are authorized and preferred. Remove the replaced native TypeSafe implementation
> and obsolete contracts; do not add compatibility shims, legacy adapters, dual
> paths, migration support, or historical readers. Update all affected consumers,
> tests, fixtures, and documentation to the new design. Coordinate current
> Framework/Console contracts without incrementing consoleCompatibilityVersion. Implement only
> the explicitly listed generic SkillExecutor enhancements; do not add TypeSafe-
> specific Framework behavior. Preserve the existing executor/YAML skill namespace
> relationship. Versioned invocation packages start with the new v1 only; no legacy
> invocation support is required.
