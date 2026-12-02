## ADDED Requirements

### Requirement: P01 Pilot baseline and viability

The pilot SHALL start with an identified economic buyer, agreed case scope, permitted records and a baseline for monthly volume, handling time and referral corrections.

#### Scenario: Buyer review

- **WHEN** a district or multi-district contractor supplies anonymized closed cases
- **THEN** the pilot charter identifies a named budget owner, available sources, case selection method, baseline and stop criteria

### Requirement: P02 Tenant and role boundaries

The service SHALL derive tenant membership and role from verified identity, restrict record access server-side, and distinguish an inspector from a read-only reviewer.

#### Scenario: Cross-district lookup

- **WHEN** a reviewer presents another tenant's case ID or calls the approval route
- **THEN** the server discloses no case data, refuses the write and records a redacted denial

### Requirement: P03 Municipal data ingestion

The importer SHALL stage a read-only partner export, validate CRS, address conventions, stable IDs, timestamps and legal access, then atomically expose a versioned snapshot. Failed records SHALL have a reconciliation report.

#### Scenario: Bad second import

- **WHEN** a new export contains misprojected coordinates or conflicting versions
- **THEN** affected records are quarantined, previous published snapshot remains selectable and rerunning the same export creates no duplicate record

### Requirement: P04 Privacy and retention

The pilot SHALL minimize fields sent to inference, restrict access to originals, apply partner-agreed retention and provide redacted audit evidence for deletion requests.

#### Scenario: Personal contact details in report

- **WHEN** a report includes a telephone number and email address
- **THEN** the inference payload and application logs omit those details and an authorized deletion workflow can remove the original under the agreed schedule

### Requirement: P05 Reliable partner handoff

Approved work SHALL enter a transactional outbox and use a stable external reference. The dispatcher SHALL handle retries, ambiguous remote acceptance, and local/external receipt reconciliation.

#### Scenario: Lost acknowledgement

- **WHEN** the partner accepts a ticket but the HTTP response is lost
- **THEN** the dispatcher checks the external reference before retrying, or requests manual reconciliation if the partner cannot deduplicate

### Requirement: P06 Operational recovery and capacity

The pilot SHALL demonstrate tenant isolation under load, track provider saturation and cost, and document a successful restoration into an isolated environment.

#### Scenario: Burst and restore rehearsal

- **WHEN** twenty simulated inspectors create a mixed load while the provider throttles, followed by a restore exercise
- **THEN** the system bounds inference, loses no approved action, records the backlog, and measures recovery time and data loss against the agreed target

### Requirement: P07 Measured pilot improvement

The pilot SHALL compare assisted and manual investigations on a held-out sample and route inspector corrections into a reviewed development set with source provenance.

#### Scenario: Pilot review

- **WHEN** agreed case volume or time savings cannot justify onboarding and ongoing costs
- **THEN** the decision record says stop, revise, or expand; it includes override reasons and the measured uncertainty
