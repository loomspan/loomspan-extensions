# Loomspan Extensions Architectural Review Rules

Use the [extension design lens](extension-feature-design-lens.md) to establish
ownership and supported contracts. Judge whether the consumer benefit warrants
the recurring cost, even when a change stays inside one pack. Follow the invoking
command's scope and output format.

## Identify the decision

- **Ticket** — Assess the outcome and constraints it requires. If several
  implementations fit, count only obligations the requirements impose. Identify
  consequential unknowns without assuming a particular implementation.
- **Plan** — Separate inherited requirements from concrete design choices.
  Include production obligations introduced by the test plan. Check both against
  the ticket and any accepted architectural boundaries.
- **Series** — Assess each proposal, then trace cumulative effects. Count a
  recurring obligation once and name the contributing decisions.

Compare against the current checkout. Cite the source, manifest, POM, test or
observed behavior that establishes the difference. Separate existing debt,
demonstrated defects, plausible risks and missing evidence. Group related
symptoms. Report only material findings.

## Eight review questions

Follow a representative execution, an unaffected consumer and a plausible
future change where relevant. Use the questions that could change the assessment.

| ID | Question |
| --- | --- |
| EXT-1 | Who owns the decision today? Does it belong in this pack, another pack, Framework, the underlying system or the application? |
| EXT-2 | Does the pack use supported `@SkillExecutor` invocation, result and failure contracts? Which decisions would a second path duplicate or bypass? |
| EXT-3 | What does normalization gain or lose? Can callers distinguish missing data, nulls, refusals, valid negative answers and execution failures where meaningful? |
| EXT-4 | Which concepts, configuration, transitive dependencies or startup requirements reach consumers, including those who never use the feature? |
| EXT-5 | Who selects credentials and destinations? What protects isolation and deadlines during concurrent calls, retries, cancellation and shutdown? Could effects or charges repeat? |
| EXT-6 | Can each pack still install, test and release independently? Do shared components have demonstrated common semantics, ownership and release needs? |
| EXT-7 | Can callers and maintainers distinguish plausible causes from the result, exception and available evidence? What can the caller actually correct? |
| EXT-8 | What must the next unrelated change understand, coordinate or preserve? Which obligations disappear? |

Distinguish acting on an authoritative decision from reproducing it. Closing
local I/O on Framework cancellation follows one authority. Mirroring mission
ancestry to decide cancellation creates another. Likewise, a transport retry
and caller correction address different problems. Trace who controls each.

## Measure recurring cost before benefit

Compare the same execution and future change with and without the proposal.
Identify who bears each new obligation. Credit savings separately. Exclude
one-time implementation effort, line counts, test volume and feature importance.

| Dimension | Recurring obligation |
| --- | --- |
| Change | Paths, tests, fixtures or docs that must change together |
| Coordination | State, ordering, versions or releases that owners must synchronize |
| Debugging | Causes, attempts or records needed to explain an outcome |
| Adoption | What consumers must install, configure, understand or operate |
| Compatibility | Signatures, settings, dependencies, formats and behavior future releases must preserve |

Rate the largest demonstrated burden. A single pack or setting can impose high cost.

| Architectural cost | Evidence |
| --- | --- |
| Reduced | An existing obligation disappears without an equivalent replacement. |
| Contained | Existing responsibilities cover the change without new recurring work. |
| Low | A narrow new obligation has one clear owner and limited impact. |
| Moderate | Material ongoing operational, compatibility or coordination work has clear authority. |
| High | Substantial coupling, competing authorities or hard-to-reverse commitments constrain future changes. |
| Unknown | A missing fact prevents a defensible rating. Name it. |

## Test the benefit

Compare the best simpler alternatives, including reuse, a narrow change to the
existing owner, local handling, fewer supported cases or no change. Include the
cost of widening an existing owner. Trace a concrete risk of the proposed
addition when evidence supports one.

Recommend added complexity only when a specific consumer need warrants the
burden and simpler options fall short in a consequential way. Require stronger
evidence as more unrelated consumers or releases are affected. Favor simplicity
when the case is tied. A narrower scope may leave a problem unsolved. Preserve
correctness, authorization, isolation and content fidelity for all supported cases.

## Score the case for omission

Name what would be left out. Score each distinct decision once. The percentage
expresses judgment about omission, independent of cost, incident likelihood or
defect severity.

| Estimate | Evidence |
| --- | --- |
| 0% | Evidence shows no added recurring burden and no concrete reason to omit the change. |
| 25% | Demonstrated consumer benefit justifies the added burden. |
| 50% | The tradeoff is genuinely close. Recommend the simpler option. |
| 75% | Recurring obligations outweigh the incremental benefit. |
| 100% | Demonstrated duplication or unnecessary machinery serves no distinct responsibility. Cite the existing owner or equivalent behavior. |
| Unknown | Evidence cannot support a score. State what would settle it. |

Never average ratings or scores. When summarizing a ticket, identify which
decision drives the highest cost and which drives the strongest case for
omission if they differ. Keep material unknowns visible.

Ratings and scores are advisory. They cannot select a profile, block implementation, change
a ticket or establish acceptance. Respect explicitly accepted tradeoffs within
their scope. Apply the [architectural drift protocol](commands/shared/automation-protocol.md#architectural-drift)
to changes in responsibilities, boundaries or limitations, even at the same rating.

## Disclose limitations

Flag any change to agreed behavior as a **product decision**. If a recommendation
narrows support or leaves a problem unsolved, state when it applies and what
callers will observe. Label it **Proposed limitation** until the developer
explicitly agrees, then **Accepted limitation**. A disclosure creates no defect,
backlog item or promise of a fix.

## Calibration examples

- **Mandatory shared transport — High, 75%.** Suppose extraction forces
  coordinated releases before a second pack demonstrates matching needs.
  Keep the transport local. **Proposed limitation** — A second pack may
  initially need similar transport code.
- **Deadline enforcement — Moderate, 25%.** Suppose a progressing response
  outlasts the execution deadline despite socket inactivity limits. A local
  watchdog adds cleanup and concurrency work. Keep it if it enforces the
  Framework deadline and no simpler client facility bounds the entire attempt.
