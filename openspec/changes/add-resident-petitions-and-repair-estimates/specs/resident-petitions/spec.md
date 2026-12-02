## ADDED Requirements

### Requirement: R01 Submit and discover a petition

The service SHALL let a resident search published requests by district and location, view nearby matches, and submit a title, description and location for moderation. New submissions SHALL be private pending review.

#### Scenario: Existing request on the same footpath

- **WHEN** a resident enters a location near a published request
- **THEN** the service offers the existing petition for support and lets the resident continue with a distinct issue without publishing their submission automatically.

### Requirement: R02 Support and withdraw

A verified resident account SHALL be able to support an open petition once and withdraw its own support. Anonymous visitors SHALL be able to view published requests. The public count SHALL cover active verified supporters without exposing identities.

#### Scenario: Retried or simultaneous support

- **WHEN** two concurrent support requests from the same account succeed and the resident subsequently withdraws twice
- **THEN** the count first increases by one and then returns to its initial value without going negative.

#### Scenario: Closed petition

- **WHEN** a resident tries to add support to a closed or redirected petition
- **THEN** the write is refused and the page shows the current status or canonical petition link.

### Requirement: R03 Moderation and district handoff

Only an authorized district moderator SHALL publish, redirect or decline a petition with a recorded reason. Publication SHALL associate the petition with a single case in that district. A human SHALL decide inspection priority independently of support totals.

#### Scenario: Duplicate with existing supporters

- **WHEN** a moderator redirects a duplicate petition to an open canonical request
- **THEN** the old URL explains the redirect, the canonical count stays unchanged, and residents can choose to support the canonical request.

### Requirement: R04 Public progress and privacy

The public page SHALL show approved issue text, generalized location, support count, status, last update, and any approved estimate summary. Private evidence and contact details SHALL remain inaccessible through the public interface.

#### Scenario: Public update is delayed or replayed

- **WHEN** an older published status arrives after a newer inspected status
- **THEN** the page keeps the newer version and shows its timestamp; internal notes, signer identities and private case IDs remain absent.

#### Scenario: Referral and repair have separate evidence

- **WHEN** an inspector approves a referral but no authorized operator has recorded completion
- **THEN** the public page may show referred and cannot show repaired.
