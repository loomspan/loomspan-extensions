---
date: 2026-12-27T17:45:48-08:00
researcher: Codex (GPT-6)
git_commit: 4ac268d4799787c715d5179e1facb90e8a32615a
branch: codex/scaffold-extensions
repository: loomspan-extensions
topic: "Decisions Maven and Java namespace migration"
tags: [research, codebase, decisions, typesafe, maven, spring-boot]
status: complete
last_updated: 2026-12-27
last_updated_by: Codex (GPT-6)
---

# Research: Decisions Maven and Java namespace migration

**Date** 2026-12-27T17:45:48-08:00
**Researcher** Codex (GPT-6), no thoughts identity returned
**Git commit** 4ac268d4799787c715d5179e1facb90e8a32615a
**Branch** codex/scaffold-extensions
**Repository** loomspan-extensions

## Research question

Where does the [ticket](../tickets/decisions-namespace-migration.md) change installation and discovery, and what establishes the independent runtime contract?

## Summary

The unpublished JAR, Boot import and Java sources use the provisional identity. The ticket replaces the pack group and package prefix with `ai.loomspan.extensions` without aliases. The executor's name and owner come from a Java annotation. They are independent of both Maven and package names. Two sibling builds consume the old dependency. Sidecar also excludes the current auto-configuration by class name.

## Detailed findings

Paths below use pack root `extensions/decisions` and example root `examples/support-triage` within it. Pack Java paths are relative to `src/{main,test}/java/ai/loomspan/decisions`, example Java paths to `src/{main,test}/java/ai/loomspan/examples/triage`.

### Packaging and installation

- Repository `pom.xml:6-16` aggregates the pack only. Pack `pom.xml:6-19,33-38` independently defines `ai.loomspan:loomspan-decisions:0.1.0-SNAPSHOT`, Java 21, Boot 4.2.0-RC2 and the `ai.loomspan` starter at 1.0.0-beta.11-SNAPSHOT. Example `pom.xml:4-15` defines `ai.loomspan.examples:support-triage`, directly depends on Decisions and names its own application main class.
- Pack `README.md:4-12`, `docs/executor.md:3` and example `README.md:4` identify the current artifact. Pack `docs/tested-builds.md:3-33` documents shared local Maven storage, pinned JSLT 0.1.15-jackson3-cf30e6d, starter installation and separate pack, example and stub runs.
- Example `TypeSafeConsumerTest.java:13-24,198-205` checks the first `META-INF/maven/ai.loomspan/loomspan-decisions/pom.properties` resource for JAR protocol and scans main/test import lines for forbidden Framework and Decisions prefixes. The resource assertion does not enumerate competing artifacts or inspect property values. The ticket separately requires installed metadata, class entries, registration and classpath evidence.

### Java exposure and discovery

- Seven main and seven test files use `autoconfigure` or `internal.typesafe`. The sole line of `src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` names `ai.loomspan.decisions.autoconfigure.DecisionsAutoConfiguration`. Its class at lines 8–20 has an implicit public constructor and two package-private bean factories for the executor and shared transport with a close callback. No conditional replacement hook is declared.
- Public final `internal/typesafe/TypeSafeExecutor.java:8-18` takes a transport and exposes `execute(SkillExecutorInvocation)`. Public final `TypeSafeTransport.java:37-49,69,305-310` implements AutoCloseable with public no-arg construction, send and close. Other helpers are package-local. Pack `README.md:4-9` excludes those implementation types and beans from the application customization contract. No pack-defined SPI or supported consumer imports surfaced.
- `autoconfigure/DecisionsAutoConfigurationTest.java:14-38` checks the imports resource, explicitly configures a context, exercises transport shutdown and filters pack imports by exact prefix before checking the Framework allowlist. Transport test classes also use static imports of TransportTestSupport.
- Framework `src/main/java/ai/loomspan/api/SkillExecutor.java:22-24` supplies namespace default. Its `internal/core/SkillMethodBeanPostProcessor.java:189-204` enforces the exact v1 parameter and rejects duplicate executor identities. Source metadata includes the reflected method signature, so the class name can appear there. Framework AGENTS.md limits supported integration to its allowlisted API. The pack uses SkillExecutor and v1 invocation and diagnostics.

### Architecture documentation

The executor annotation selects `typesafe` for both name and config. `TypeSafeRequest.java:27` prepares native input. `TypeSafeSettings.java:8-31` takes the owner URL and required consumer key. `TypeSafeTransport.java:69-157,215-249,305-310` captures settings before retry, sends bearer-authenticated bytes, distinguishes retryable failures from successful-response decode failures, observes cancellation and deadlines, emits diagnostics and closes owned resources. The executor serializes the complete result as JSON text. Provider JSON fixtures in `src/test/resources/typesafe` and application YAML carry no pack package or Maven identity. No Console REST/SSE, acquisition, problem or NDJSON contract change is specified.

## Code references

- Example `TriageApplication.java:18-64` enables normal Boot discovery, starts a loopback stub with no arguments, publishes `src/main/resources/triage.yaml` with local settings and invokes it as a support caller. That manifest and `assess.yaml:3` reference `typesafe`.
- `ConsumerHarness.java:34-46,65-74` boots the application with test probes. `TypeSafeConsumerTest.java:13-24,58-110,171-196` covers empty callable inventory, rejected direct executor calls, declared local execution, equivalent transformed/native requests, complete results, malformed responses, retry bytes and canonical evidence.
- `PublicationConsumerTest.java:16-96,100-141` exercises foreign leaves, parent, credential rotation, missing/invalid key rejection before HTTP and retained retries. `LifecycleConsumerTest.java:33-145` covers interruption, deadlines and shutdown. The observed thread label `loomspan-decisions-deadline` is independent of the group.

## External handoff and documentation alignment

Read-only sibling search of local Loomspan checkouts found these active references. External edits and verification remain separate from ticket acceptance.

- `loomspan-sidecar/pom.xml:51-53` and `docs/setup.md:20` use the old dependency. `src/main/resources/application.yml:80-85` excludes the old class when the typesafe profile is inactive. `src/test/java/ai/loomspan/sidecar/http/HttpFrameworkFixture.java:15` also excludes it by name. A dependency-only update would leave these exclusions pointing at a different class.
- `loomspan-sidecar-test-suite/apps/java/pom.xml:13`, `docs/runtime.md:127` and `docs/typesafe-ai.md:35` use the old coordinates.
- Framework checkout `9f815254fd882b7c82dd2ff0c1e8d61a4b0a3708` and bundled loomspan-docs match the declared beta.11 snapshot version. Its `README.md:458` and `agent-skills/loomspan-docs/references/skill-authoring/typesafe-skills.md:17` describe the current dependency. Classification **aligned** at the research revision, with **documentation drift** in these coordinates once migrated. The routed TypeSafe topic lines 20–40 and 73–130 agree with reference-only registration, local and foreign settings and result tests. The author-facing effect is dependency installation. Existing executor selectors, transforms and leaf behavior are independent of the Java prefix.

## Historical context

Archived Framework roadmap at `ef6526fe`, Phase 5, records provisional publication coordinates and independent versions. [Extension independence](../future/data-extension.md#extension-independence) records the official naming decision. Both this modified future document and the untracked ticket predate research.

## Related research

No earlier local research artifact was present. The archived Framework roadmap identifies its companion `decisions-executor-pack-research.md` for historical extraction evidence.

## Open questions

None requiring a scope decision. This source inventory makes no claim about remote consumers or executed build results.
