# Define StreetProof frontend and backend contracts

## Why

StreetProof has capability proposals for the demo, district pilot, petitions and estimates. The implementation needs agreed trust boundaries, data ownership, request contracts and complete user journeys before backend and frontend work can proceed independently.

## What Changes

Specify shared request and state semantics, backend jobs and persistence, inspector and resident experiences, and end-to-end release gates. Include evidence-based reasoning and a later opt-in verified memory path.

## Capabilities

### New Capabilities

- `backend-contracts` — service boundaries, data, requests, worker behavior, public projection and release.
- `frontend-workflows` — inspector and resident journeys, accessibility and client verification.

## Impact

Build on the three existing changes. Use this contract when implementing them. Keep operational dependencies in the [task checklist](tasks.md) and interface details in the [design](design.md). This change adds specification artifacts.
