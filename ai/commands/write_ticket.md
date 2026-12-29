---
description: Write or revise an extension ticket with observable acceptance criteria and an optional PR number
---

# Writing a Loomspan Extensions Ticket

Capture the decisions a fresh agent cannot safely rediscover. Leave source
investigation, open implementation choices, test design and verification
commands to the pipeline unless a specific constraint was agreed.

## Handoff and ownership

Use the full conversation, including corrections. For revisions, read the
existing ticket first. Preserve unrelated content, execution notes and
accepted decisions. Apply requested changes consistently across requirements
and acceptance criteria.

Distinguish requirements from suggestions. Keep rationale and rejected
alternatives when losing them could reopen or weaken a decision. For example,
explain a no-retry requirement if interrupted operations can still incur charges.
Never silently override agreed intent or ask the developer to repeat it.

Name the owner in the title or outcome. Identify affected packs and required
coordination. External prerequisites do not authorize edits in other repositories.

Use the [extension index](../../README.md#choose-an-extension) to find the
affected pack's documentation. For roadmap-derived work, read the relevant
source and follow its handoff requirements. Link the owning decisions and capture the ticket's
scope, dependencies, sequence and acceptance obligations without copying
the canonical contracts. If a required source is unavailable, identify the
missing decisions and pause only tickets that depend on them.

## Design Lens Check

Before drafting or revising, read the [extension design lens](../extension-feature-design-lens.md).
Check the proposed outcome and requirements against the lens using available
evidence. Keep the check silent unless pushback is warranted. Never add a
lens report, score or approval step.

Raise only concrete concerns that could materially change whether to proceed,
what to require or which boundaries to preserve. Agreement on a solution alone
does not establish that its costs were considered. Revisit knowingly accepted
tradeoffs only when new evidence materially changes the assessment.

When pushback is warranted, pause before writing. In chat, lead with
**I recommend reconsidering…**, name the relevant principle, explain the
practical consequence and recommend an alternative, including leaving the
pack unchanged when appropriate. Ask one focused question and wait for the
decision.

Resolve binding repository conflicts before proceeding. Changing the
`@SkillExecutor` integration model requires an explicit architectural decision.
Capture the decision and necessary rationale in ordinary ticket text.

## Resolve material questions

If missing product intent could change behavior, scope, compatibility,
security, correctness, sequencing or acceptance, ask one focused question and
wait before writing. Leave discoverable details to the pipeline. When the goal
is clear but an external capability is unverified, record the assumption,
what must be verified and any agreed fallback or stop condition. Never invent
provider support or a substitute outcome.

## Ticket requirements

Describe only behavior material to this change. Consider installation and
registration, configuration ownership and precedence, accepted inputs, result
fidelity, failure classification, retries, side effects, billing and lifecycle.
Specify what must remain unchanged and any deliberate exclusions. Include
required evidence such as an installed consumer exercising a declared skill
when it matters to the outcome.

Give each requirement an observable acceptance criterion. Include the relevant
boundary or failure case. For example, if a blank API key must fail locally,
require a configuration error and zero outbound requests.
Avoid task lists, vague assurances and sections for unrelated concerns.

Leave `Accepted Architectural Complexity` absent on new tickets. Preserve
existing agreements without expanding them. Record acceptance only through
[manual review](review_ticket.md) at the developer's request.

## Output and numbering

Write to `ai/thoughts/tickets/`. Use the pack directory name or the agreed
name of a new pack in lowercase kebab case. Use `extensions` when no single
pack owns the work.

| Association | Filename | Example title |
| --- | --- | --- |
| With a PR number | `<extension-name>-pr-<number>-<short-kebab-case-slug>.md` | `# PR 12 — Decisions: Configure request timeouts` |
| Without a PR number | `<extension-name>-<short-kebab-case-slug>.md` | `# Decisions: Configure request timeouts` |

Use only a PR number explicitly associated with this ticket. Otherwise omit
the PR segment from both filename and title without asking, querying GitHub
or allocating a number. A proposal does not imply an existing PR. Preserve
the path and identifier on revision unless asked to change them. Check for
collisions before creating or renaming. Never overwrite another ticket.

## Execution profile

Use the [shared execution profiles](shared/automation-protocol.md#execution-profiles)
for eligibility and display labels. Recommend a profile for the entire change
using known intent and risk. If evidence is insufficient, recommend Full with
low confidence. Leave checkout validation and route selection to the pipeline.
The recommendation cannot waive required verification or review.

## Pipeline notes

Use `Pipeline notes` for deliberate exceptions likely to look accidental.
Explicitly identify intentional compatibility breaks. For example, “Removing
the legacy executor setting is intentional. Update affected examples, fixtures,
tests and documentation together. Do not add a fallback alias.”

Apply notes only to the stated scope. Resolve broader impacts separately.
Notes never waive correctness, security or verification.

## Ticket template

Use the appropriate title above. Omit unused Context and Pipeline notes
sections. Replace all placeholders.

```markdown
# <Title>

## Outcome

<Consumer problem, desired result and why it matters.>

## Requirements

- <Required behavior, constraints, material rationale and exclusions.>

## Acceptance criteria

- [ ] <Observable result and relevant boundary conditions.>

## Context

<Optional sources, dependencies, sequencing, assumptions and nonbinding suggestions.>

## Execution profile

- **Recommended:** <Profile display label>
- **Confidence:** <high | medium | low>
- **Rationale:** <Known intent and risk supporting this recommendation>
- **Reassessment triggers:** <Discoveries that would change the recommendation, or none>

## Pipeline notes

- <Optional intentional exception and its precise scope.>
```

## Readiness check

Before saving, verify that a fresh agent can recover all agreed intent,
boundaries and dependencies without the chat. Every requirement must map to
an observable criterion. If materially different outcomes could pass, resolve
the ambiguity. Check the filename, title, advisory profile and any exceptions.

Save only the ticket. Report its exact path, PR number if present, recommended
profile and readiness. Start the pipeline only when explicitly requested.
