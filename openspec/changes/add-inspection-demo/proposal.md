# StreetProof inspection demo

## Why

An inspector seeing a sunken footpath may find two utility permits on the same block. Choosing the nearest work site can send the complaint to the wrong team. The hackathon should demonstrate whether reading frontage and completion records improves that decision.

## What Changes

Build a single private inspector application with seeded records, a bounded live Nemotron investigation, human approval, a session-scoped queue and a reproducible comparison. The presenter can change one field and show how it changes the inspection decision. The complete hackathon release includes a verified cloud deployment and an honest scorecard.

## Capabilities

### New Capabilities

- `case-records` — versioned records, report intake, candidate retrieval and source lookup.
- `investigation` — live tool calls, evidence validation, bounded failures and instruction isolation.
- `inspector-workflow` — a review screen and durable, idempotent approvals.
- `evaluation` — held-out cases, fair comparators and cost/quality reporting.
- `demo-release` — a portable container, private deployment and recovery.

## Impact

Adds a Java service, browser interface, synthetic fixture dataset, model adapter, Firestore persistence and evaluation tooling. It sends synthetic data to a metered model endpoint. The approval queue stays inside the demo. See [architecture](design.md), [implementation tasks](tasks.md) and the [release runbook](../../../docs/deployment.md).
