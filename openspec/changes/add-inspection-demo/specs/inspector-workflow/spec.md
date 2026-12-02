## ADDED Requirements

### Requirement: D09 Inspector evidence screen

The inspector SHALL see original report, candidates, quoted evidence, uncertainty, proposed action and live/replay status. The screen SHALL support the initial, changed-note and ambiguous scenarios without code changes.

#### Scenario: Ambiguous frontage

- **WHEN** the report loses its side-of-street detail and two permits plausibly match
- **THEN** the screen asks a concrete location question, names no responsible contractor and keeps both candidate records visible

### Requirement: D10 Human approval and audit

The service SHALL enqueue only a human-approved inspection action and record an audit event atomically. Repeated approval SHALL return the existing receipt. A stale draft SHALL require reinvestigation. Demo queue entries SHALL stay inside the demo.

#### Scenario: Concurrent approvals

- **WHEN** two requests approve the same current decision and a third submits an older record version
- **THEN** there is exactly one queue item and approval audit event for that decision and the stale request receives a conflict
