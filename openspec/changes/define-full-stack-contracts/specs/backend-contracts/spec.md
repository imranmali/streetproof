## ADDED Requirements

### Requirement: B01 Service boundaries and identity

Use separate public projection and private inspector services. The private service SHALL derive demo session or verified tenant and role from server-side context; resident identity SHALL only authorize that resident's writes.

#### Scenario: Service boundaries and identity acceptance

- **WHEN** a resident or an inspector from another district requests a private case
- **THEN** the service returns a non-disclosing error and records only redacted metadata.

### Requirement: B02 API validation and retries

All write routes SHALL validate typed requests and reject conflicting idempotency key reuse. Pagination SHALL use bounded, query-scoped cursors. Errors SHALL carry a stable code and request ID.

#### Scenario: API validation and retries acceptance

- **WHEN** a retried request reuses an existing key with a different normalized payload
- **THEN** it returns 409 and the original write remains intact.

### Requirement: B03 Report and source records

The backend SHALL store reports with original and redacted text, versioned permit and crew records, case status and source provenance. Fixture overrides SHALL remain session-scoped.

#### Scenario: Report and source records acceptance

- **WHEN** two presenters open the same seeded case and one changes the note
- **THEN** only that session receives a new source revision.

### Requirement: B04 Candidate search and evidence

Search SHALL bound results by district, relevant time and location and return at most five stable candidates. Evidence lookup SHALL verify candidate scope, field, record version and allowed excerpt.

#### Scenario: Candidate search and evidence acceptance

- **WHEN** the nearest job lies across the street and a second permit matches the reported frontage
- **THEN** both records are available with provenance and the distance alone cannot authorize a referral.

### Requirement: B05 Investigation and missing evidence

The service SHALL persist a bounded Nemotron run and validate each citation and available action. Unresolved cases SHALL identify a missing fact, potential source and how the fact affects the next action. Live faults SHALL surface manual review.

#### Scenario: Investigation and missing evidence acceptance

- **WHEN** the same permit has a temporary note, a completed note, or no usable note
- **THEN** the three runs respectively request an active-job check, a completed-work inspection, or clarification/manual review without a contractor referral.

### Requirement: B06 Approval, delivery and repair status

Approval SHALL compare current source revisions and atomically write one receipt and audit event. Demo and shadow modes SHALL keep external dispatch disabled. Live delivery SHALL reconcile ambiguous partner outcomes before retry. Repair completion SHALL require distinct field evidence.

#### Scenario: Approval, delivery and repair status acceptance

- **WHEN** a partner accepts a ticket and the acknowledgement is lost
- **THEN** delivery reconciles the external reference or goes to manual reconciliation; the case cannot be marked repaired from the acknowledgement.

### Requirement: B07 District imports and retention

Partner imports SHALL validate manifest, CRS, timestamps and record identities before atomic publication. Failed records SHALL stay quarantined. Retention and deletion SHALL cover identifiers, public projections and backup expiry.

#### Scenario: District imports and retention acceptance

- **WHEN** an invalid file arrives during a successful investigation
- **THEN** the run keeps its source snapshot and the published pointer stays unchanged until a valid import is approved.

### Requirement: B08 Verified outcome memory

Prior outcomes SHALL be eligible for tenant-scoped retrieval only after verification and partner permission. Historical examples SHALL be labelled separately from current evidence and cannot authorize a referral.

#### Scenario: Verified outcome memory acceptance

- **WHEN** a prior inspector approved a visit but the field result has not arrived
- **THEN** the case remains ineligible for memory and cannot be cited as current evidence.

### Requirement: B09 Resident petition commands

The service SHALL separate drafts from public petitions, require moderation, and update support with one active record per verified resident and canonical petition. It SHALL scope duplicate redirects and projections by district.

#### Scenario: Resident petition commands acceptance

- **WHEN** support removal and duplicate event delivery happen concurrently
- **THEN** counts reconcile with active support rows and public payloads contain no signer or private-case IDs.

### Requirement: B10 Estimate calculation and review

The calculator SHALL use confirmed units and versioned rates, decimal arithmetic and explicit tax basis. Approval SHALL reject stale revisions; actuals SHALL remain separate and deduplicate by repair and source reference.

#### Scenario: Estimate calculation and review acceptance

- **WHEN** a rate card changes after draft generation and a duplicate invoice arrives
- **THEN** the draft cannot publish until recalculated and the invoice counts once.

### Requirement: B11 Observability and release

The service SHALL expose liveness and readiness, provide privacy-preserving metrics and record deployed digest and fixture versions. Restore and rollback SHALL preserve prior approval receipts and compatible stored formats.

#### Scenario: Observability and release acceptance

- **WHEN** provider throttling and a rollback occur under a pilot load rehearsal
- **THEN** operators observe backlog, latency and error categories and confirm old receipts remain accessible.
