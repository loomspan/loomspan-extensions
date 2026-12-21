---
description: Assess the recurring cost and consumer value of proposed extension changes
---

# Review a ticket or implementation plan for extension architectural integrity

Run manually after drafting a ticket or implementation plan.

```text
Run ai/commands/review_ticket.md on <ticket path>
Run ai/commands/review_ticket.md on PR <first ID> through <last ID>.
Run ai/commands/review_ticket.md on the implementation plan for PR <ID>.
Run ai/commands/review_ticket.md on <plan path>
```

The review itself is read-only. Return the assessment in chat. Do not start
implementation, launch the pipeline, select a profile or issue a verdict.

Read the [extension design lens](../extension-feature-design-lens.md) before
review. For tickets, check ownership, scope and whether the acceptance criteria
distinguish materially different outcomes. For plans, apply its architecture
review guidance to the proposed implementation.

## Compare reruns with the recorded agreement

Score the current proposal on its own merits. Then compare each assessment
with the owning ticket's `Accepted Architectural Complexity` section, even
in a fresh context. When an earlier review is available, also distinguish
what changed since that review from what still needs recording. Never infer
a previous score from a rerun request.

- In **Summary**, identify material changes in either direction. Show old
  and new cost ratings when known and explain which responsibility changed.
  If the ticket already reflects the new assessment, say so and skip the
  update question.
- Respect decisions settled in the ticket and plans within scope. A different
  rating or architectural preference alone never warrants reopening them.
  If the proposal changes agreed responsibilities, boundaries or limitations,
  explain the difference and ask whether to update the affected tickets.
  Include ownership changes even when the rating stays the same. If a known
  rerun has no recorded agreement, offer to record the current one.
- Ask once for the series, naming only affected tickets. For a plan review,
  compare commitments at the same scope. Never replace a ticket-wide rating
  with a score for one plan decision. Omission percentages remain advisory.
  A percentage change alone requires no ticket update.

## Record acceptance only on request

An explicit yes to the proposed update authorizes that separate editing
action. The developer can also request recording after discussion. Change
only the approved fields in the named tickets. If the developer declines
or does not answer, leave the tickets unchanged. A review, a profile
selection or a pipeline invocation alone never records acceptance.

Add or update one optional section in each selected ticket. Record only
what the developer accepted, including any qualifications. A high case for
omission does not tell you whether the developer chose omission or retention.
If that distinction matters and is unclear, ask before recording it.

```markdown
## Accepted Architectural Complexity

- **Architectural cost** — <agreed rating, if discussed>
- **Accepted** — <specific responsibilities, affected paths and owners>
- **Architectural boundaries** — <decisions that stay with existing owners and limits on new machinery>
- **Accepted limitation** — <trigger and observable consequence for each accepted limitation>
```

Keep it short. Omit empty fields. Preserve unrelated text and decisions.
For a series, put each commitment with its owning ticket and reference it
where needed. Never copy a blanket score or the whole review into each ticket.
If an accepted limitation changes a requirement, reconcile the affected
criteria only with explicit scope authorization. Flag unresolved conflicts.
Report the updated paths and decisions. No separate acceptance file is needed.

## Scope and evidence

1. Review the request against the current checkout. Accept a path, PR number,
   list or inclusive range. Default to tickets under `ai/thoughts/tickets/`.
   Only review plans when given a plan path or asked to do so. Resolve plan
   IDs under `ai/thoughts/plans/`, excluding testing companions.
2. Read the [extension review rules](../extension-ticket-review-rules.md),
   repository guidance, the tickets and their linked design decisions.
   Identify the pack, consumer outcome and requirements that could add
   recurring obligations. Treat open implementation choices as conditional risks.
3. Locate existing owners in the pack, supported Framework contracts and
   consuming application. Cite relevant source, tests, manifests or POMs.
   Use Unknown where evidence is missing.

## When reviewing a plan

Where the ticket has an agreement, compare against its specific commitments
using [Architectural drift](shared/automation-protocol.md#architectural-drift).
Highlight material differences in the existing summary and table. Manual
reviews remain advisory. The full pipeline uses a separate Step 4 handoff.

Read the plan and its linked or matching ticket. Use the ticket to establish
the outcome and the plan to identify concrete design choices. Distinguish
obligations imposed by the ticket from those introduced by the plan. Focus
on decisions that change ownership, coordination or execution paths. Score
each distinct decision once, even when it spans phases. Keep any later
implementation notes separate from the proposed design.

Use the same rules and two-section response below. In **Individual assessments**,
use one row per material design decision, identified by plan section or phase
and ticket ID. Keep contained work together. Do not append a ticket review.

## Assess each decision

Apply the relevant [EXT-1 through EXT-8 questions](../extension-ticket-review-rules.md#eight-review-questions).
Measure recurring architectural cost before weighing consumer benefit, even
within one pack. Compare the simplest viable alternatives, score the case
for omission and disclose any limitation. Flag a change to agreed behavior
as a product decision. Preserve correctness within the supported scope.

## Reviewing a series

Read all requested tickets or plans before scoring. Assess each individually, then follow one
execution across the series. Look for responsibilities that accumulate or
split across tickets. Treat tickets under review as proposals, even when later
tickets depend on them. Count each recurring obligation once and identify the
tickets that contribute to it.

## Initial response

Complete the full analysis. Return only these two sections in chat.

1. **Summary** — Summarize the main change for the pack and its consumers. Highlight
   the cumulative effect and the most important trade-off worth discussing.
2. **Individual assessments** — Give one table row per reviewed ticket or
   plan decision with its ID, architectural cost, strongest
   percentage supporting omission and the specific reason. Never average
   percentages. Use Unknown when evidence is missing. Keep each reason brief
   and label any limitation in the row as proposed or accepted.

When an update question is warranted, end **Summary** with it. Stop after
the table. Leave detailed findings for discussion.

## Detailed findings only on request

Use this format only when the developer asks for more detail. Cover just
the tickets or findings they ask about.
Lead with what consumers and maintainers would inherit. Order findings by recurring cost.
Group symptoms of one dependency. Use this compact format, omitting empty
sections. A contained change needs only a brief explanation with evidence.

```markdown
## <ticket> — Extension architectural integrity
**Scope and evidence** — <current tickets, affected packs, owners and consumers>
**Largest architectural cost** — <rating and recurring obligation>

### <proposed machinery> · <cost rating> · <rule IDs>
- **Existing owner → proposed change** — <paths, added or removed obligations and source references>
- **Risk created by the addition** — <concrete regression, debugging or future-change scenario and scope>
- **Simplest scope** — <what can be omitted and which guarantees remain>
- **Case for the addition** — <specific evidence that earns the cost, or what is missing>
- **Recommendation** — <percentage supporting omission, judgment and any product decision>
- **Proposed limitation** — <trigger and observable consequence of the recommendation>
- **Accepted limitation** — <trigger and observable consequence explicitly accepted by the developer>

**Unknowns** — <missing evidence and what would settle it>
```

Disclose limitations even in short reviews. Keep proposals separate from
explicitly accepted tradeoffs and unknowns. Omit inapplicable lines.

Percentages express the strength of the case for leaving machinery out.
Use Unknown for missing evidence. No score selects a profile, changes a
ticket or blocks implementation.

