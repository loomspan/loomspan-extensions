# Loomspan Extensions Automation Protocol

## Execution Modes

Default to standalone mode and follow the command's interactive instructions.
Pipeline mode requires an explicit step assignment from the
[orchestrator](../0_run_pipeline.md). Direct is a pipeline route. Each selected
stage starts fresh except Steps 2 and 3, which share one planning context.

## Execution Profiles

Only the orchestrator selects or changes the route. It supplies the profile to
each stage. Ticket recommendations, past runs and missing artifacts never
authorize a route. Use values in commands and structured `PROFILE` fields,
and display labels in developer-facing prose.

| Value | Display label | Steps |
| --- | --- | --- |
| `full` | Full 6-Step Pipeline | 1–6 |
| `fast-track` | Fast-Track 2-Step Pipeline — Implementation & Review | 5, 6 |
| `direct` | Direct Implementation — No Independent Review | 5 |

Exclude triage and repeated reviews from step counts. Recommend from known
intent and risk when writing tickets. At triage and reassessment, evaluate
the whole ticket-scoped change, including existing work still awaiting
verification or review. Apply the first matching rule.

| Profile | Eligibility |
| --- | --- |
| Full | Material discovery or design remains, materially different approaches are viable, or a Full trigger applies. |
| Direct | The entire edit follows mechanically from settled requirements and evidence. It is local and low risk, narrow checks suffice, no material compatibility, security, lifecycle, data, deployment or cross-component implications exist, and independent review is optional. |
| Fast-track | Direction is settled, scope is bounded, and targeted investigation, implementation, verification and independent review suffice. |

**Full triggers** include material changes to these areas.

- Supported APIs, executor registration, input, result or failure contracts.
- Consumer settings, defaults, precedence, credentials, destinations or authorization.
- Lifecycle, cancellation, deadlines, concurrency, retries, side effects or billing.
- External protocols, persistent or serialized formats, migrations or security boundaries.
- Shared infrastructure, pack dependencies that couple releases or broad production behavior.

Judge materiality by observable behavior, scope, protected boundaries and
required assurance. Diff size, terminology and testing or documenting existing
behavior alone do not establish a trigger. If no route clearly qualifies,
recommend Full. Confidence cannot override eligibility or a developer's
choice of a more rigorous route.

### Reassessment during execution

Reassess on new evidence, including during Step 6 and before fixes. If a light
route becomes insufficient, stop affected work, preserve the checkout and
return `needs-developer` even when the fix is clear. Recommend Fast-track only
when Direct no longer qualifies and Fast-track does. Otherwise recommend Full.

Wait for the orchestrator's updated invocation. Never launch skipped stages
yourself. After an upgrade, account for completed work and verify it under the
new route. A developer answer alone does not resume a superseded route.

## Architectural drift

Honor explicit ticket decisions and choices settled in reviewed plans within
scope. The optional `Accepted Architectural Complexity` section records specific
decisions. Its absence never blocks work or weakens agreed boundaries.

| Stage | Authority |
| --- | --- |
| Ticket writing | Capture intent and challenge material concerns before commitment. |
| Research | Establish facts and identify uncertainty. |
| Implementation planning | Resolve open choices within agreed requirements. |
| Test planning | Specify how to verify the agreed behavior. |
| Architectural integrity | Check both plans against the ticket, including production obligations introduced by tests. |
| Implementation | Execute the agreed design and resolve routine details. |
| Code review | Independently verify correctness and conformance. Fix actionable defects within scope when authorized. |

A plan cannot authorize its own expansion. Compare owners, consumers,
coordination and limitations using the [extension review rules](../../extension-ticket-review-rules.md).
**Material drift** means crossing an agreed boundary, changing an accepted
limitation or adding a significant recurring obligation beyond the agreed
scope. Examples include coupling pack releases, requiring startup settings
or duplicating Framework cancellation decisions. Steps 5 and 6 check actual
changes and proposed fixes on every route, even within one pack.

Preferences and score changes alone never warrant reopening, blocking,
escalating or editing. Accepted limitations require no remediation. Proceed
with routine refinements and reductions that preserve agreed behavior and
boundaries. Fix demonstrated defects within the agreed design when authorized.

For material drift or a defect or binding conflict requiring a different
design, stop affected work and preserve the checkout. Present the agreed
boundary, evidence, impact and smallest viable alternative. Distinguish proposed
limitations from accepted ones. Obtain a decision before changing the agreement.
Include any necessary upgrade in the question. Profile approval alone cannot
expand scope. Follow prior explicit instructions to remove drift without
asking again.

## Autonomy and developer escalation

Investigate failures, consult governing artifacts and try reasonable recovery
within scope. Resolve routine details autonomously. Preserve unrelated changes
and continue safe independent work.

Beyond profile and drift decisions, ask only when evidence cannot resolve a
material choice about behavior, scope, compatibility, security, correctness
or verification. Ask directly in standalone mode. In pipeline mode return
`needs-developer` with one focused question, evidence and a recommendation
with rationale. Combine related decisions and identify the responsible step
in `NEXT`. Never repeat a resolved question without material new evidence.

The governing artifact's owner records the answer before handoff. Record
approved architectural changes in the ticket using the
[agreement format](../review_ticket.md#record-acceptance-only-on-request).
Update criteria only within authorized scope. On Full, route design changes
to Steps 2+3, then repeat independent Step 4 before implementation. Reconcile
revised plans with existing work, reopen affected items, identify obsolete
work and update verification. Preserve unaffected work. Light routes use
ticket-led Step 5 unless upgraded.

## Pipeline Notes

Apply intentional exceptions only within their stated scope. Record covered
decisions and ask about broader impacts. Neither notes nor profiles waive
correctness, security, compatibility analysis, coherent updates, documentation,
verification or required review.

## Artifact naming and handoff

These paths take precedence over stage examples. For new ticket-derived
artifacts, use the ticket filename without `.md` as `<stem>`. Preserve any
PR segment and never invent one. Both `decisions-request-timeouts` and
`decisions-pr-12-request-timeouts` are valid.

| Artifact | Path under `ai/thoughts/` |
| --- | --- |
| Research | `research/YYYY-MM-DD-<stem>.md` |
| Implementation plan | `plans/YYYY-MM-DD-<stem>.md` |
| Test plan | `plans/YYYY-MM-DD-<stem>-testing.md` |
| Review | `reviews/YYYY-MM-DD-<stem>-review-N.md` |

Use the creation date. Preserve paths on revision and pass exact paths forward.
Check for collisions and protect unrelated files. The orchestrator assigns
review numbers from 1, increasing for each fresh cycle even after upgrades.
Step 0 and Step 4 are read-only. Step 4 produces no file.

Before handoff, escalation or relaunch, persist material decisions, developer
answers and scope attribution in the governing artifact. Read-only stages
forward decisions to the authorized owner. The orchestrator records accepted
profile changes separately from the advisory ticket profile during execution.

When plans are intentionally absent, use concise `Execution notes` in the ticket.
Identify unrelated changes to preserve. Keep transient checklists internal.
Skip substitute artifacts, unchanged notes and routine review receipts.
Never leave unique technical context only in chat or reports.

Review documents are audit records. Pass requirements and governing decisions
to fresh reviewers. Exclude prior findings, conclusions and claimed verification
from their handoffs, including execution notes. Reviewers independently
reconstruct and verify the current change.

## Verification and external execution

Follow the ticket and each affected pack's documented checks. Verify installed
artifact consumption for integration changes. Descriptor validation and source
tests alone cannot establish packaged behavior.

Prefer deterministic local tests. Synthetic fixtures cannot prove live
availability, quality, latency or cost. Run live checks only when required,
authorized and suitably provisioned. Credentials alone grant no permission
to transmit data, incur charges or trigger external effects.

Map each acceptance criterion to evidence. Required checks block completion
until satisfied or explicitly changed by an authorized decision. Carry optional
observations forward separately. They never gate completion.

| Route | Completion evidence |
| --- | --- |
| Direct | Step 5 verification. Report **No independent review; reduced assurance** and zero reviews. |
| Full or Fast-track | Verification performed by the final fresh Step 6 context returning `clean`. |

## Tests and diagnostic artifacts

Keep PR and ticket identifiers out of production logic, tests, fixtures,
switches and runtime output paths. Keep protocol fixtures, representative
provider responses, deterministic interactions and self-contained regression
tests for supported behavior. Remove temporary probes and dumps from this work.

## Step Report

End each numbered command in either mode with this machine-readable report.
In pipeline mode Steps 2 and 3 return one report named
`2_create_plan + 3_testing_plan` listing both artifacts on completion.

```markdown
## Step Report: <command name>
STATUS: complete | needs-developer | failed
ARTIFACTS:
  - <path written or updated> # or: none
SUMMARY: <at most three concise sentences>
DECISIONS:
  - <material autonomous decision and rationale> # or: none
DEVELOPER QUESTION: none
EVIDENCE: none
RECOMMENDATION: none
ARCHITECTURE_RESULT: within-agreement | reduced | no-agreement # completed Step 4 only
VERIFICATION: # steps 5 and 6 only; otherwise omit
  - PASS — `<exact command>`
  - FAIL — `<exact command>`: <brief reason>
  - NOT RUN — `<command>`: <reason>
OPTIONAL_DEVELOPER_CHECKS: # steps 5 and 6 only; otherwise omit
  - <non-automatable observation, or: none>
REVIEW_RESULT: clean | fixes-applied # completed step 6 only; otherwise omit
NEXT: <single recommended next action>
```

- `complete` requires the step's deliverable, sufficient verification and no
  outstanding developer decision.
- `needs-developer` requires the question, evidence and recommendation fields.
- `failed` means recovery cannot produce the required result and no developer
  choice can resolve it. Explain the blocker in `SUMMARY` and safest action in `NEXT`.
- Use PASS or FAIL only for commands run in this context. For NOT RUN, give
  the reason and residual risk.
- Standalone reviewers may report findings without fixing them. Only edit on
  explicit request. Give the disposition in `SUMMARY` and omit `REVIEW_RESULT`
  when neither value applies.
- Complete the independent review before editing. Report `clean` only with
  sufficient verification, no actionable findings of any priority and no
  implementation-artifact edits. Writing the review document alone is exempt.
- In pipeline mode any Step 6 edit to implementation artifacts, including
  tickets or plans, requires re-review and verification. Once clear, report
  `fixes-applied`. A fresh Step 6 context must verify the result.
