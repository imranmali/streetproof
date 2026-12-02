# Implementation tasks

IDs link each implementation task to a requirement. Existing D/P/R/E IDs refer to the demo, pilot and resident/estimate specifications. Implement local synthetic slices first; partner approvals gate live data and deliveries.

## 1. backend-contracts

- [ ] 1.1 **B01** Implement service credentials and permission matrix; integration-test every unauthorized role and cross-tenant read/write. Dependencies: D13, P02, P04. [Acceptance](specs/backend-contracts/spec.md#requirement-b01-service-boundaries-and-identity)
- [ ] 1.2 **B02** Publish shared DTOs, error table and idempotency storage; test timeout retries and altered payloads. Dependencies: D02, D10. [Acceptance](specs/backend-contracts/spec.md#requirement-b02-api-validation-and-retries)
- [ ] 1.3 **B03** Implement Firestore repositories and fixture reset; test that public and provider payloads omit originals and private coordinates. Dependencies: D01, D02, D04. [Acceptance](specs/backend-contracts/spec.md#requirement-b03-report-and-source-records)
- [ ] 1.4 **B04** Implement typed search and source lookup tools; test dates, side of street and scope. Dependencies: D03, D04. [Acceptance](specs/backend-contracts/spec.md#requirement-b04-candidate-search-and-evidence)
- [ ] 1.5 **B05** Implement provider adapter, job lease and feedback schema; test invalid citations, unknown tools, timeouts and repeat requests. Dependencies: D05–D08. [Acceptance](specs/backend-contracts/spec.md#requirement-b05-investigation-and-missing-evidence)
- [ ] 1.6 **B06** Implement approval, outbox leases, reconciliation and status transitions; test restart, stale versions and repeated approval. Dependencies: D10, P05. [Acceptance](specs/backend-contracts/spec.md#requirement-b06-approval-delivery-and-repair-status)
- [ ] 1.7 **B07** Implement dry run, snapshot publish and retention jobs; test duplicate imports and privacy-safe deletion reconciliation. Dependencies: P03, P04. [Acceptance](specs/backend-contracts/spec.md#requirement-b07-district-imports-and-retention)
- [ ] 1.8 **B08** Implement feedback and field outcome records, opt-in retrieval and a holdout comparison; maintain an off switch. Dependencies: P07, D12. [Acceptance](specs/backend-contracts/spec.md#requirement-b08-verified-outcome-memory)
- [ ] 1.9 **B09** Implement create/moderate/redirect, support/withdraw, pagination and projection jobs; test concurrency and replay. Dependencies: R01–R04. [Acceptance](specs/backend-contracts/spec.md#requirement-b09-resident-petition-commands)
- [ ] 1.10 **B10** Implement rate cards, immutable estimate revisions, 8 m² fixture, publication and matched actuals tests. Dependencies: E01–E04. [Acceptance](specs/backend-contracts/spec.md#requirement-b10-estimate-calculation-and-review)
- [ ] 1.11 **B11** Add emulator, contract, load and cloud smoke gates; rehearse restore, outbox reconciliation and rollback. Dependencies: D11–D15, P06. [Acceptance](specs/backend-contracts/spec.md#requirement-b11-observability-and-release)

## 2. frontend-workflows

- [ ] 2.1 **F01** Implement responsive shell, route guards and shared API client; test role and session transitions. Dependencies: B01, B02. [Acceptance](specs/frontend-workflows/spec.md#requirement-f01-navigation-and-access-states)
- [ ] 2.2 **F02** Build report form, timeline, source explorer and scenario switcher; E2E the decision changes. Dependencies: B03–B05, D09. [Acceptance](specs/frontend-workflows/spec.md#requirement-f02-report-and-investigation-workspace)
- [ ] 2.3 **F03** Build inspector queue, receipt, reassessment and field outcome views; test keyboard and two-tab flows. Dependencies: B06, B08. [Acceptance](specs/frontend-workflows/spec.md#requirement-f03-inspector-review-and-actuals)
- [ ] 2.4 **F04** Build list, detail, submission, moderation and authentication states; test pending and redirected cases. Dependencies: B09. [Acceptance](specs/frontend-workflows/spec.md#requirement-f04-public-petitions-and-moderation)
- [ ] 2.5 **F05** Build calculator form, review, comparison and public summary; E2E publication and scope changes. Dependencies: B10. [Acceptance](specs/frontend-workflows/spec.md#requirement-f05-estimate-review-and-display)
- [ ] 2.6 **F06** Add localization, responsive, keyboard and automated accessibility checks; exercise provider degradation and mobile E2E. Dependencies: F01–F05, B11. [Acceptance](specs/frontend-workflows/spec.md#requirement-f06-accessibility-language-and-test-gates)
