# Decisions namespace migration implementation plan

## Overview and desired end state

Install the unpublished pack from `extensions/decisions` as
`ai.loomspan.extensions:loomspan-decisions:0.1.0-SNAPSHOT`. Move pack Java
code to `ai.loomspan.extensions.decisions`. The independent Boot example
must execute its existing triage YAML from that JAR. Deliver both phases together.

## Current state analysis

Paths below are pack-relative. The [ticket](../tickets/decisions-namespace-migration.md)
adopts the official group for the provisional coordinates in the archived
Framework roadmap at `ef6526fe`, Phase 5. See the [research](../research/2026-12-27-decisions-namespace-migration.md).
Leaving the pack unchanged fails the installation requirement. Changing only
`pom.xml:6` leaves the Java classes and Boot registration under the old name.
The existing consumer check (`TypeSafeConsumerTest.java:13-24`) finds one
resource without checking its contents or competing dependencies.

## Contract and Compatibility Impact

| Surface | Ownership and evidence | Treatment |
| --- | --- | --- |
| Extension consumer contract | Pack coordinates in README:11 and example pom.xml:8. Boot discovers DecisionsAutoConfiguration.java:8-20. | Intentionally replace group and registration class name. Preserve one reference-only default:typesafe executor and shared transport shutdown. Consumers must replace their dependency and any class-name exclusions. |
| Framework dependency contract | Pack pom.xml:33-38, TypeSafeExecutor.java:8-18 and Framework SkillMethodBeanPostProcessor.java:189-204 | Retain starter, annotation, exact v1 invocation, diagnostics and duplicate rejection. |
| Internal implementation | README:4-9 excludes bean customization. Public wiring, executor and transport names move. | Preserve visibility, constructors, method shapes and factories apart from relocated type references. No new API, SPI or override point. |
| Configuration and skill-author contract | Application owns callable leaves. TypeSafeSettings.java:8-31 selects owner URL and consumer key. | Preserve manifests, defaults, authorization, captured settings and pre-send validation. |
| External integration, result and failure | TypeSafeRequest.java:27, TypeSafeTransport.java:69-157 and executor return | Preserve wire bytes, authentication, complete JSON text, failure propagation, retries and cancellation. |
| Diagnostics | Framework records reflected method source. TypeSafeConsumerTest.java:171-196 checks canonical evidence. | Allow relocated method name. Preserve content, ordering, limits and failure visibility. No Java-to-Go coordination required. |

**No shim.** Pipeline notes explicitly authorize replacement. No relocation
POM, aliases, old classes, publication or version bump. Leave root aggregation,
example identity, dependencies other than the pack reference, runtime logic,
fixtures and YAML untouched. Exclude PostgreSQL, cross-repository edits,
Console and MCP work. Preserve the pre-existing future document and ticket.

## Skill-Authoring Documentation Impact

**Affected** for installation only. The matching beta.11 snapshot
`loomspan-docs` skill routes to `references/skill-authoring/typesafe-skills.md:17-40`.
The dependency is aligned before migration and becomes **documentation drift**
in Framework until its maintainers update it. Reference-only behavior stays
aligned with TypeSafeExecutor and the installed consumer tests. Keep the exact
unpublished dependency beside installation instructions. Routing, topic scope
and confidence stay unchanged, so no coverage table update is needed.

## Phase 1 — Relocate the independent pack

1. Run the [test plan](2026-12-27-decisions-namespace-migration-testing.md)
   consumer metadata check first, before changing either POM.
2. Change only the project group in `pom.xml`. Move all seven production and
   seven test sources from `src/{main,test}/java/ai/loomspan/decisions` under
   `ai/loomspan/extensions/decisions`, preserving subpackages. Update package
   declarations, imports and static imports. In `DecisionsAutoConfigurationTest.java:37`
   exempt only the relocated pack prefix from the existing Framework import check.
3. Replace the sole line of `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
   with `ai.loomspan.extensions.decisions.autoconfigure.DecisionsAutoConfiguration`.
   Let Maven generate the descriptor from the project coordinates.

### Automated verification

- [x] Root validation and standalone clean install pass with all pack tests.
- [x] Inspect the installed JAR as specified in the test plan for exact metadata, classes and registration.

## Phase 2 — Switch the independent consumer and guidance

1. In `examples/support-triage/pom.xml:8` change only the Decisions dependency
   group. Complete the metadata check in `TypeSafeConsumerTest` and change its
   source import guard at lines 198-205 to cover the relocated pack. Keep
   Framework exclusions and both source roots. Use no implementation imports.
2. Replace the dependency in `README.md:11`, `docs/executor.md:3` and
   `examples/support-triage/README.md:4`. Keep the documented local workflow.
3. Include the external handoff below in the completion report.

### Automated verification

- [x] Standalone consumer clean verify and no-argument demo run against the installed JAR.
- [x] Active identity scan and scope checks in the test plan pass.

## Testing strategy and migration

Use existing pack and installed consumer suites for behavior, plus focused
metadata assertions and a one-time archive inspection. No new dependencies,
production probes, runtime overhead or data conversion. For rollback restore
both builds, Java packages, Boot import and documentation together and clean
install the corresponding pack. Leave unrelated Maven cache entries alone.

## External handoff only

These updates belong to their respective maintainers and do not gate local acceptance.

- Framework `README.md:458` and `agent-skills/loomspan-docs/references/skill-authoring/typesafe-skills.md:17` need the new group.
- Sidecar `pom.xml:51-53` and `docs/setup.md:20` need the group. Update both
  exclusions in `src/main/resources/application.yml:85` and
  `src/test/java/ai/loomspan/sidecar/http/HttpFrameworkFixture.java:15`
  to the Phase 1 class name with the dependency to preserve profile and fixture isolation.
- `loomspan-sidecar-test-suite` needs the group in `apps/java/pom.xml:13`,
  `docs/runtime.md:127` and `docs/typesafe-ai.md:35`. Its execution and live
  provider evaluation remain separate work.
