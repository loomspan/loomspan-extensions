## Code Review Findings

### [P2] Reject malformed counts before Boot converts them

- **Location** — `extensions/postgresql/src/main/java/ai/loomspan/extensions/postgresql/PostgresqlPolicy.java:10–14` in the submitted candidate.
- **Evidence** — Direct binding to int and long converted fractional YAML numbers to whole numbers before the positive check. The string-only startup cases missed this path.
- **Trigger** — A YAML concurrency setting of 2.5 or 1.2, a byte limit of 15.9 or a row count of `2 9`. All four contexts started successfully in the regression run.
- **Impact** — The engine accepted unintended limits, including 29 rows for malformed text. The policy requires startup failure.
- **Recommendation** — Parse each count exactly at the pack's constructor binding boundary and check its numeric range.

## Findings Resolved in This Context

The P2 above is resolved. Boot binds count text to a dedicated constructor with compiler parameter names enabled. Java integer parsing rejects malformed text and overflow before the record validates positivity. The record retains the typed limits and immutable modes. All four YAML regression cases pass in the startup suite.

## Open Questions and Assumptions

None. The agreed checkpoint excludes production registration and live connections.

## Verification Results

- PASS — `mvn -version` (JetBrains Java 21.0.2, Maven 3.9.6).
- PASS — `mvn -B -o validate`
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml validate`
- FAIL before fix — `mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlStartupTest#malformedYamlCountsFailStartup" test` (four unexpected successes at startup).
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml "-Dtest=PostgresqlStartupTest" test` (24 including the four regressions).
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml clean install` (36).
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml -Pboth-packs clean verify` (36).
- PASS — `mvn -B -o -f extensions/postgresql/pom.xml dependency:tree "-Dscope=runtime"`
- PASS — `mvn -B -o -f extensions/decisions/pom.xml clean install` (89).
- PASS — `mvn -B -o -f extensions/decisions/examples/support-triage/pom.xml clean verify` (20 passed, optional Console skipped).
- PASS — `git diff --check` for tracked changes.

Sandboxed Mockito JVM attachment stalled with a denied pipe. The offline install checks completed outside that sandbox. The installed POM hash matched and ZIP inspection showed only production classes, Boot imports, manifest and Maven metadata.

## Requirements and Plan Conformance

Reviewed the unstaged aggregator and README changes, untracked pack and supplied planning artifacts against HEAD. No staged changes. Excluded other tickets.

- Criteria 1–3 and 5 — The independent POM, JAR and runtime tree establish coordinates and isolation. Startup recording covers discovery, worker starts and deferred driver loading through shutdown. ControlledJdbcTest exercises distinct connections and exceptional cleanup.
- Criterion 4 — Framework 1.0.0-beta.11-SNAPSHOT starter SHA-256 matches the research matrix. Framework 36caa7b selection and handoff code and generation tests agree with the recorded leaf, lifecycle, diagnostics, resource and transform boundaries. Boot 4.2.0-RC2 and pgJDBC 42.7.14 resolve.
- Criteria 6–8 — ConnectionSettingsTest checks literal selection, missing foreign credentials, no owner or input access, and alternating snapshots. PostgresqlStartupTest checks strict binding, defaults, independent limits, modes, immutability, invalid input and restart.
- Criteria 9–10 — DriverSettingsTest inspects decoded fields, destination and mode restrictions. ConnectionTrustTest exercises factory construction, separate Java and private trust decisions, unrelated chains, hostname policy and invalid PEM.
- Criterion 11 — Pack README covers standalone and shared fragments, restart, publication and trust. The implementation handoff identifies lifecycle ownership, MAX_RESULT_BUFFER sizing and remaining installed and live checks.
- No missing or partial criteria. The binding refinement preserves the agreed contract. The pack exposes no supported Java surface or replacement hooks. The public factory is for pgJDBC reflection only. No compatibility paths, new diagnostics or Framework changes.

## Skill-Authoring Documentation Impact

Pack-specific guidance is affected and aligned. Compared the pack README with selection, driver and trust tests and the matching Framework loomspan-docs skill-authoring README, source-verification and executor-skills topics. SkillDependencyValidator and ExecutorGenerationExecutionIntegrationTest support the exact name, Public owner, variable and snapshot rules. Generic coverage remains current. LLM-first usability passes because the README separates roles, identifies example fragments and states execution limitations.

## Residual Risks and Optional Developer Checks

No optional local observations. Actual installed PostgreSQL execution and publication remain with PG6. Live TLS, rotation and retrieval remain with PG8.

## Disposition

**Candidate clean, fresh review required.** One P2 resolved. No open findings.
