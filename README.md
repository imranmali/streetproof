# StreetProof

StreetProof helps a municipal road inspector investigate a pavement defect reported after utility works. Given a resident's description and nearby work orders, the proposed agent finds the records that fit, quotes the evidence, and drafts the next inspection step for a human to approve.

**Project stage:** Hackathon concept. This repository contains the product brief, demo scenario, and evaluation plan. The agent and municipal integrations are planned work.

## Implementation and business plan

- [Implementation sequence, tests and improvement priorities](docs/implementation-plan.md)
- [Cloud Run deployment and rollback runbook](docs/deployment.md)
- [Business model, pilot pricing and buyer economics](docs/business-model.md)
- [Hackathon OpenSpec and task checklist](openspec/changes/add-inspection-demo/tasks.md)
- [District pilot OpenSpec and task checklist](openspec/changes/add-district-pilot/tasks.md)

## Why start in Berlin?

Berlin already accepts road-damage reports through Ordnungsamt-Online. The harder question comes after intake. In a Berlin parliamentary response, Mitte described how missing notices can make it difficult to associate damage with telecom works. Pankow pointed out that a rough surface may be temporary while work is in progress. Those two cases require different follow-up. [Berlin reporting portal](https://www.berlin.de/ordnungsamt-online/hinweise/) · [Districts’ responses, written question 19/26104](https://pardok.parlament-berlin.de/starweb/adis/citat/VT/19/SchrAnfr/S19-26104.pdf)

## First customer

A district road-maintenance team or an inspection contractor serving multiple municipalities. The inspector reviews the evidence and approves each referral. The buyer would pay to reduce time spent finding the right job and correcting referrals. A pilot should measure those savings against the team's existing process.

## The hackathon demo

The following records are fictional. A resident reports that the pavement outside number 18 has sunk on the bakery side of the street.

| Record | What the inspector can verify |
| --- | --- |
| W-17, water works | The map pin is closest. The permit covers the opposite footpath. |
| F-42, fibre works | The permit covers the bakery-side footpath at numbers 16–20. The crew recorded that the final surface was installed. |

1. The agent retrieves nearby jobs and reads both permits and crew notes. It proposes an inspection linked to F-42 and quotes the location and completion records. An inspector decides whether to send the request.
2. Change the F-42 crew note to “Temporary surface. Final work scheduled Friday.” The agent should recommend checking the active job with the works supervisor and show the changed evidence.
3. Remove the side-of-street details from the report and leave both works records plausible. The agent should ask which entrance or side is affected before proposing a referral.

The model's job is to reconcile the resident's wording with the records. Distance, date filtering, and record lookup belong in deterministic tools. A permit match supports an inspection request. Responsibility for the damage remains an inspector's finding.

## One-day scope

Build a single inspector screen with a report, candidate jobs, cited excerpts, and a draft action. Use an event-approved NVIDIA Nemotron checkpoint served through Nebius Token Factory to choose which records to inspect and propose the next step. Use seeded local records for the demo and keep approved actions in a local queue. [Nebius Nemotron model catalog](https://nebius.com/services/token-factory/models/nvidia-nemotron-models-inference)

## How to evaluate it

Prepare 20 held-out, human-labelled reports, including opposite-side works, temporary surfaces, missing notices, and genuinely ambiguous locations. Record the expected next action, acceptable supporting record IDs, and whether referral is justified before running the comparison.

| Run | Purpose |
| --- | --- |
| Nearest job matching the street name | Establish how far a simple location rule gets. |
| Nemotron with record lookup tools | Measure how well the agent distinguishes plausible jobs and cites evidence. |
| A second approved model with identical tools and instructions | Isolate the effect of model choice. |

Report correct actions out of 20, unsupported referrals, correct clarification requests, median end-to-end latency, and inference cost per correct action. Publish the actual counts and examples of failures after running the benchmark.

## Beyond the hackathon

Ask two district teams and one inspection contractor to review anonymized historic cases. Measure case volume, handling time, and access to permit and completion records before committing to an integration. A later tree-maintenance pilot could use the same workflow to connect a resident's report to a tree inventory record and an assigned maintenance visit.
