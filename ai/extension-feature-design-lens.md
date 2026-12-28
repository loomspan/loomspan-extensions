# Loomspan Extensions Feature Design Lens

Build independently installable capabilities through Loomspan's existing execution
model. Keep business policy in applications. Apply the relevant rules to the
affected pack. Explain material tradeoffs and challenge assumptions with evidence.
Changing the executor model requires an explicit design decision.

## Use by stage

Use the current command's scope and output format. Carry decisions forward
without copying this lens into artifacts or adding work for skipped stages.

| Stage | Focus |
| --- | --- |
| Ticket writing and review | Name the pack, consumer problem, observable outcome, scope exclusions and deliberate constraints. Settle product choices the code cannot answer, including failure behavior and intentional breaks. Give each requirement an observable acceptance criterion. Leave open implementation choices to planning. |
| Triage | Check affected contracts, consumers and operational risks against the proposed scope. |
| Research | Trace the current path from registration through invocation, result or failure. Cite owners, consumers, tests and gaps in evidence. Keep observations separate from design decisions. |
| Planning | Compare the simplest complete options, including no pack change. Justify new mechanisms, dependencies and compatibility decisions. |
| Test planning | Map acceptance criteria and risks to observable checks. Identify what requires an installed consumer, local fixture or live system. |
| Architecture review | Check both plans for misplaced responsibilities, duplicated mechanisms, accidental public contracts and unnecessary coupling. Respect explicitly accepted tradeoffs within their scope. |
| Implementation | Use supported APIs, update affected consumers together and verify the result. On lighter routes, perform the necessary investigation and checks here. |
| Code review | Trace each requirement to evidence. Report concrete regressions, unsupported claims and verification gaps. Distinguish defects from preferences and intentional changes. |

## Responsibility and ownership

| Owner | Responsibility |
| --- | --- |
| Framework | Composition, namespace resolution, authorization, invocation lifecycle, limits, result conversion and diagnostic infrastructure |
| Extension | Registration, capability-specific settings, validation, integration, result representation and failure reporting |
| Underlying system | Native operations, constraints, processing semantics and authoritative responses |
| Application | Callable YAML skills, business inputs, interpretation, thresholds, routing and escalation |

First consider existing Framework facilities, skill declarations, examples and
application logic. Choose an existing pack or a new one by capability and release
needs. Raise missing generic execution capabilities with Framework maintainers.
Keep provider-specific rules in their pack. A single example cannot establish a
shared abstraction. Require evidence of common semantics, ownership and release
needs before coupling packs. Flag material duplication or dead code with evidence
and keep unrelated cleanup outside the change.

## Contract ownership and compatibility

Classify affected surfaces per pack. Identify the owner, consumers, evidence of
support and proposed treatment for each. Assess pack releases, Framework versions
and external protocols independently.

| Surface | Check |
| --- | --- |
| Framework dependency contract | Supported API, invocation version, discovery and lifecycle |
| Extension consumer contract | Coordinates, registration, executor identity, public signatures and deliberate customization points |
| Configuration and skill-author contract | Keys, ownership, precedence, defaults, validation timing, manifests and accepted inputs |
| Result and failure contract | Representation, fidelity, correction, retries and side effects |
| External integration contract | Protocol, operations, authentication, SDK behavior and limits |
| Diagnostic contract | Meaning, accuracy, ordering, visibility, content and bounds |
| Internal implementation | Helpers, transport details, construction and auto-configuration without a consumer commitment |

Use documentation, explicit decisions, release commitments and verified usage.
Java visibility, Spring beans, conditional registration and tests alone establish
no support promise. Assess documented settings even when signatures stay unchanged.
Check for leaked internal types and unintended extension points.

For intentional breaks, record the rationale, consumer impact and release
implications. Update affected callers, fixtures, tests, examples and docs together.
Remove obsolete internal paths. Before adding a shim, identify the protected
consumer and why an atomic update is insufficient. Give temporary shims a removal
condition.

## Executor contract

- Every executable capability must use a reference-only `@SkillExecutor` method
  on a Spring bean. Installation registers behavior. Applications declare callable
  YAML skills.
- Under v1 accept exactly one `ai.loomspan.api.extensions.v1.SkillExecutorInvocation`.
  Use its input, configuration, deadline, cancellation and diagnostic facilities.
- Do not depend on Framework internals, undocumented bean overrides, parallel
  invocation paths or custom result-conversion protocols.
- Verify the targeted build against the sibling [Framework policy](../../loomspan-framework/AGENTS.md)
  and [executor declaration](../../loomspan-framework/agent-skills/loomspan-docs/references/java-api/java-skills.md#reference-only-executor-declaration).

### Results

Choose a supported return value by the text the consumer needs. Framework owns
[Java result conversion](../../loomspan-framework/agent-skills/loomspan-docs/references/java-api/java-skills.md#inputs-results-and-lifecycle).

| Return value | Framework text |
| --- | --- |
| Java `null` or `void` | Empty string |
| Non-null `String` | Exact text without added quotes |
| Direct `SkillResource` | Exact unquoted resource reference |
| Other non-null value | JSON via the application's Jackson mapper |

Preserve meaningful distinctions between absence, null, refusal, empty results
and failure. Decisions returns complete JSON text to preserve JSON `null` and
quoted strings. Choose each pack's representation independently. Justify
normalization by consumer benefit and document any loss or unsupported forms.

### Failures

Report only the executor's own outcome. Leave planning, broader objective
assessment and continuation to Framework and the caller.

| Outcome | Action |
| --- | --- |
| Success | Return a supported value, including valid negative answers or empty results. |
| Caller-correctable failure | Throw `RecoverableSkillException` only when the caller controls the remedy. Give an exact, nonblank, actionable message and preserve the cause when available. |
| Terminal failure | Propagate an appropriate exception with its cause. Examples include invalid operator credentials and exhausted attempts without a caller remedy. |

A caller may correct its argument but cannot repair a fixed application transform.
Reject invalid requests before side effects where possible. Never disguise failure
as successful data or rely on diagnostic severity to fail execution.

Preserve [Framework failure semantics](../../loomspan-framework/agent-skills/loomspan-docs/references/java-api/java-skills.md#designated-java-failures).
Ordinary wrappers can make recoverable exceptions terminal. Standard tool calling
can expose the exact message for correction. Direct calls throw and explicit
steps terminate without a correction loop. Recovery never implies automatic replay.

## Resource initialization and scalability

Design for engines with many installed extensions and few active ones.
Consider the cumulative cost of dependencies, startup work, memory, threads
and retained resources across the installed packs.

- Keep discovery, registration and configuration lightweight. Prefer immutable
  operator settings bound at startup for engine-wide policy.
- Defer expensive clients, SDK initialization, pools and background workers
  until execution needs them. Justify eager allocation with a demonstrated
  operational or consumer benefit. Installation, validation, publication and
  restoration must never initiate application-directed external connections.
- Prefer Spring lifecycle facilities and existing library capabilities over
  custom initialization, scheduling or cleanup. Preserve thread safety,
  configuration isolation, deadlines and cancellation during first use.
- Reclaim expensive idle resources where practical. Release generation-owned
  resources after retained work finishes and close remaining resources at
  shutdown.

### Design review questions

- What does an installed extension allocate if no skill ever invokes it?
- What remains allocated after its last invocation?
- How would those costs accumulate across 100 installed extensions?
- Which lifecycle responsibilities can Spring, Framework or a provider
  library already handle?

## Production boundaries

- Separate declared business inputs, trusted configuration and runtime metadata.
  Identify who controls credentials, destinations and precedence. Reject ambiguous
  or invalid settings. Allow only documented fallback on defined conditions.
  Avoid ambient lookups and implicit merging.
- Preserve authorization and tenant isolation. Keep captured invocation data
  immutable by default, including nested values. Keep settings stable across
  retries while observing live deadlines, cancellation and interruption.
  Isolate concurrent callers and define ownership and shutdown of shared resources.
- For external work, bound resource waits, I/O, backoff and physical attempts,
  including client retries. Separate transport retry eligibility from caller
  correction. Check redirects, credential forwarding, idempotency, duplicate
  effects and billing. Local timeout leaves remote completion uncertain.
- Keep credentials in their intended channels. Exclude authentication headers
  from routine evidence at collection. Preserve prompts, inputs, outputs, tool
  arguments and evidence without sensitivity classification, masking or redaction.
  Control access explicitly. Mark truncation and keep diagnostic limits and
  capture failures from altering business results or original failures.
- Record facts at their source. Never infer decisions from trace order or timing.
  Keep provider usage separate from Framework accounting. Missing usage is unknown.

## Independent delivery and evidence

Each pack owns its artifact, version, dependencies, implementation, fixtures,
tests, examples, docs and releases. The root POM only aggregates builds. Check
transitive dependencies, startup behavior and maintenance cost. Avoid unrelated
services, credentials and installation requirements.

For integration changes, verify discovery and invocation from an independent
application using the installed JAR, documented YAML and supported Framework APIs.
Exercise relevant success, failure and lifecycle paths. Descriptor validation and
source-level tests alone cannot establish packaged behavior.

Use deterministic fixtures for repeatable checks. Distinguish optional Console
and live checks. Fixtures cannot establish account access, availability, quality,
latency or cost. A tested combination establishes no broader support range.

Document current installation, settings, defaults, validation timing, invocation,
results, troubleshooting and limitations in a runnable example and pack docs.
Distinguish unpublished builds from releases. Include release and migration
guidance when needed. Keep ticket history and delivery sequencing out of consumer docs.
