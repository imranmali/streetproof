# From idea to a measured district pilot

**Current state:** concept README and proposed OpenSpec changes. All product work below is open. The times and gates are planning assumptions. Record measured results in each implementation PR.

## Build sequence

The task IDs below link requirements, code changes and test evidence. [Demo tasks](../openspec/changes/add-inspection-demo/tasks.md) · [Pilot tasks](../openspec/changes/add-district-pilot/tasks.md) · [Deployment runbook](deployment.md)

| Milestone | Order and owner | Deliverable and exit test |
| --- | --- | --- |
| First 45 minutes | Backend: begin D13. Domain lead: D01–D02. Presenter/evaluator: start labelling D11. | Confirm live access to an approved Nemotron model and comparator, freeze sample schemas and two reference permits. Capture a manual outcome before running a model. |
| 45–120 minutes | Backend: D03–D05. UI owner: sketch D09 against the fixed response contract. | Given a report, a real model call retrieves both jobs and the API returns versioned records. Stub output is labelled. |
| Hours 2–4 | D06–D10, with D13 completed for the release. | The three baked-in scenarios produce inspection, active-job check, and clarification. A double approval produces one queue receipt. |
| Hours 4–5 | Evaluator: D11–D12. Operator: D14 once the container and approval path pass. | Run all 20 cases against each of the three methods. Present counts, latency and inference cost. Record the deployed image digest and private smoke. |
| Final hour | D15, demonstration rehearsal and submission. | Show the live two-permit decision, let a judge change the note, then show the benchmark and one failure. Submit the Nemotron explanation with measured results. |
| Pilot discovery, about one week | P01, then P02/P04 design with the partner. | Confirm data access, minimum sample, buyer and allowed uses. Stop here if a pilot cannot answer the buying question. |
| Pilot build, about two to four weeks | P02–P04, then P06. P05 only after partner approval of live delivery. | One tenant imports an export; unauthorized and stale requests fail; backup/restore and duplicate delivery tests pass. |
| Four-week shadow pilot | P07, then opt-in P05 for a controlled live trial. | Buyer reviews matched-case handling time, unsupported referrals, overrides, monthly volume and full operating cost. |

For a solo build, implement D13/D01/D03 first, wire D05/D06 to one screen, and rehearse the changed-note case. Spend remaining time on the held-out comparison and failure handling. Replay is a labelled fallback. Report whichever milestones were actually completed.

## Verification and release policy

- **Per PR:** unit tests on typed schemas, date/coordinate bounds, candidate ranking, citation matching and state transitions; integration tests with Firestore emulator and scripted provider responses. Use 429, timeout, incomplete tool output, missing documents, duplicated requests and two competing approvals.
- **Before a demo release:** browser E2E for the original, changed and ambiguous cases; authenticated/private-host smoke; one real provider-backed tool interaction; 20-case benchmark outside the prompt-tuning set. Build the same image digest for smoke and release.
- **Before a live pilot:** capacity rehearsal with 20 concurrent simulated inspectors over 15 minutes, measuring p95 latency, queued work, retries and errors. Run a smaller capped sample against the real provider. Proposed gates: zero lost/duplicate approvals, zero cross-tenant reads and zero external sends in shadow mode. Agree latency, budget, RPO and RTO with the buyer, then restore and measure.
- **Spec lifecycle:** work on one independently reviewable slice per PR. Link task IDs and observable evidence. Leave unchecked work open. Archive a change only after the implemented product passes its required scenarios. Validate from the repository root:

```bash
npx --yes --package=@fission-ai/openspec@2.2.0 openspec validate --all --strict --no-interactive
```

## Measuring model advantage

Freeze five cases each for completed work, active work, ambiguous location and missing/conflicting records. Include German and English reports. Score the same exact case IDs for the deterministic baseline and both approved models. A correct referral requires correct action, correct job and relevant source evidence. Label legitimate clarifications separately to expose a model that abstains on everything. For the nearest-street baseline, use deterministic distance tie-breaking by stable job ID and manual review when no candidate matches.

Measure request-to-result latency for all runs under comparable concurrency and record cold starts separately. Sum provider token charges, including retries and errors, then divide by correct decisions. Show raw counts and per-case disagreements. Treat 20 results as a hackathon sample. A useful target is more correctly resolved cases than the rule with zero unsupported referrals on the 20. Report a loss or tie honestly. For the bounty, name the checkpoint, the tool decisions it made, one changed-note example, and the measured quality/cost trade-off against the second model.

## What to improve first

| Priority | Trigger | Experiment and decision |
| --- | --- | --- |
| 1. Permit coverage and freshness | Many manual reviews come from missing or obsolete completion notes. | Audit 50 real cases with the partner. Add one completion feed and measure the fraction with an attributable job and current note. Stop tuning prompts while source coverage is the bottleneck. |
| 2. Frontage and address matching | Candidate retrieval misses the correct job. | Label true job IDs and compare current recall@5 with geometry/side-of-street matching. Advance only if recovered cases outweigh extra false candidates. |
| 3. Clarification quality | Inspectors often override ambiguous referrals. | Test a single targeted frontage question against immediate manual review. Track resolved cases, unsupported referrals and extra operator time. |
| 4. Inference cost | Retrieval works, but latency or cost per correct case exceeds the buyer's threshold. | Test shorter excerpts, immutable-record caching and a smaller approved model. Compare the same benchmark, include cache invalidation and retain evidence-quality gates. |
| 5. Tree maintenance | A second buyer offers tree IDs, visit schedules and crew records. | Trial one district and one missed-watering workflow. Measure missing-visit detection and mistaken flags; a GPS visit alone cannot establish watering volume. |

**Commercial decision:** as an example, 120 cases/month × 6 minutes saved ÷ 60 × €40/hour = €480/month of gross time value. Subtract review, integration, hosting, model and support costs. Replace every assumption with buyer data. If two reviewed partner samples show insufficient volume or usable records, test a multi-district contractor or pause the product before building additional integrations.
