---
description: Independently compare the proposed extension architecture with the ticket before implementation
---

# Architectural integrity review

Work in a fresh context after implementation and test planning. Read the
[shared protocol](shared/automation-protocol.md), ticket, research and both
plans. If a required input cannot be located, report the missing input rather
than certifying the plan. This step is read-only. Do not implement, edit the
plans, record acceptance or create a review file.

Read the [extension design lens](../extension-feature-design-lens.md) in this
context. Apply its architecture review guidance to both plans, including any
new dependency between packs or reliance on unsupported Framework behavior.

Apply the plan review method in [review_ticket.md](review_ticket.md) and the
[extension review rules](../extension-ticket-review-rules.md). Include production obligations
introduced by the testing plan. Use the Step Report below in place of the
manual chat format. Keep plan authorship and review independent.

1. Establish the outcome, existing owners and any accepted responsibilities,
   boundaries and limitations. Check concrete decisions against current source
   and tests. A plan's claim that it reuses an owner needs evidence.
2. Compare each material plan decision with the ticket. Trace cumulative
   obligations across phases, including costs to unrelated consumers and packs.
   Apply [Architectural drift](shared/automation-protocol.md#architectural-drift).
   If the plan leaves a material ownership choice unresolved, identify the
   choice. Do not speculate about an unchosen implementation.
3. Return the standard Step Report with `ARTIFACTS: none` and a brief
   comparison in `SUMMARY` citing the relevant clause, plan section and owner.
   Include an architectural result only on completion.

| ARCHITECTURE_RESULT | STATUS | Condition |
| --- | --- | --- |
| `within-agreement` | `complete` | The proposed responsibilities fit the agreement. |
| `reduced` | `complete` | The plans remove accepted coordination without adding unapproved obligations or changing the outcome. |
| `no-agreement` | `complete` | No agreement exists and the extension review finds no material unresolved architectural concern. |

For material drift, use the standard `STATUS: needs-developer` report.
Group related issues into one focused decision. Recommend revising the plans,
accepting the specific expansion or changing the requirement. Name Steps 2+3
in `NEXT` to record the decision and update the affected plans.
Do not reopen accepted costs because the reviewer would have chosen differently.
Use ordinary protocol handling for missing inputs, unrelated blockers or failure.
