## ADDED Requirements

### Requirement: D01 Reproducible reference records

The system SHALL load a versioned synthetic fixture set with stable IDs, record versions, street side, address range, timestamps and source text. Each inspector session SHALL use an isolated copy of the demo variants.

#### Scenario: Reset a rehearsal

- **WHEN** the presenter resets their session after changing F-42
- **THEN** the original W-17 and F-42 records reappear and a second session retains its state

### Requirement: D02 Report intake

The system SHALL accept a text report and a street or map location, retain the original wording, and validate input before starting an investigation.

#### Scenario: Missing location

- **WHEN** a report has a description but neither a usable street nor coordinates
- **THEN** intake asks for a location and makes zero model calls

### Requirement: D03 Candidate retrieval

The search tool SHALL return bounded candidates from the same district, filtered by street or geography and an explicit time window. Each result SHALL include the reason for its inclusion and its source version.

#### Scenario: Two jobs on the same block

- **WHEN** the pin is closer to W-17 across the street and F-42 covers the bakery frontage
- **THEN** both candidates reach the investigator in stable order with distances or street matches; closest alone cannot authorize referral

### Requirement: D04 Versioned evidence lookup

The record tool SHALL return only candidate records within the investigation scope, with source ID, version and verbatim text. A missing record SHALL be represented explicitly.

#### Scenario: Missing completion note

- **WHEN** a referenced job exists but its completion note is absent
- **THEN** the lookup returns the permit and marks the note missing, allowing the inspector to see the gap
