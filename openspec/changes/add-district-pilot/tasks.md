# Implementation tasks

Each ID maps to a requirement and an acceptance scenario. Mark an item complete only when its verification evidence is attached to the implementation PR. Dependencies are task IDs.

## 1. district-operations

- [ ] 1.1 **P01 — Pilot baseline and viability.** Interview two districts and one contractor, time manual work on historic cases and sign off on a small shadow trial. Dependencies: D12. [Acceptance](specs/district-operations/spec.md#requirement-p01-pilot-baseline-and-viability)
- [ ] 1.2 **P02 — Tenant and role boundaries.** Add verified OIDC/IAP identity and membership mapping, tenant-scoped queries, role checks, and negative integration and E2E tests. Dependencies: P01, D10. [Acceptance](specs/district-operations/spec.md#requirement-p02-tenant-and-role-boundaries)
- [ ] 1.3 **P03 — Municipal data ingestion.** Start with one CSV or GeoJSON export and field mapping. Add dry run, schema error report, source timestamp and explicit publish step. Dependencies: P01, P02, D04. [Acceptance](specs/district-operations/spec.md#requirement-p03-municipal-data-ingestion)
- [ ] 1.4 **P04 — Privacy and retention.** Document controller/provider roles, access terms, model processing region and retention with the partner. Test redaction and deletion through backups/expiry policy. Dependencies: P01, P02. [Acceptance](specs/district-operations/spec.md#requirement-p04-privacy-and-retention)
- [ ] 1.5 **P05 — Reliable partner handoff.** Implement one partner sandbox adapter after shadow approval. Test retry, duplicate delivery, credential expiry and dead-letter recovery. Dependencies: P02, P03, P04, D10. [Acceptance](specs/district-operations/spec.md#requirement-p05-reliable-partner-handoff)
- [ ] 1.6 **P06 — Operational recovery and capacity.** Load-test with a provider stub plus a capped live sample, exercise backups and restore, configure alerts, budget and incident ownership. Dependencies: P02, P03, D15. [Acceptance](specs/district-operations/spec.md#requirement-p06-operational-recovery-and-capacity)
- [ ] 1.7 **P07 — Measured pilot improvement.** Run the paired pilot and calculate time saved, weighted referral error and total cost. Publish the decision and rank the next improvements. Dependencies: P01, P03, P04, P06, D12. [Acceptance](specs/district-operations/spec.md#requirement-p07-measured-pilot-improvement)
