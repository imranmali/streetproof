## ADDED Requirements

### Requirement: E01 Confirm scope and rates

The calculator SHALL require district, repair type, positive measured quantity and compatible units, crew size, productivity ranges, setup, labour, materials, equipment, fixed fees and contingency from an applicable, dated rate card and confirmed scope. An explicitly entered zero fee is valid. Missing or invalid inputs SHALL produce a named reason.

#### Scenario: Unknown area or obsolete rates

- **WHEN** an inspector has only a photo, a zero productivity value, incompatible units or an expired rate card
- **THEN** the service identifies the blocking fields and withholds numerical totals until corrected.

### Requirement: E02 Calculate bounded effort and cost

The service SHALL calculate low and high crew-hours, person-hours and net EUR cost deterministically from the saved inputs, disclose the tax basis and assumptions, and preserve a line-item breakdown.

#### Scenario: Eight-square-metre patch

- **WHEN** the inspector runs the synthetic 8 m² case defined in design.md
- **THEN** the result is 3–5 crew-hours, 6–10 person-hours and €605.00–€825.00 excluding VAT, with labour, materials, equipment, fixed fees and contingency traceable.

### Requirement: E03 Review and version estimates

Only an authorized inspector SHALL approve a version for publication. Approval SHALL check current scope and rate-card versions. A subsequent scope or rate change SHALL mark the prior public estimate as awaiting review and create a new draft. Historical inputs SHALL remain reproducible.

#### Scenario: Two reviewers and a scope change

- **WHEN** a reviewer attempts to publish an old draft after the measured area changes
- **THEN** publication is rejected as stale and the public page identifies the prior range as awaiting review without exposing the new draft.

### Requirement: E04 Record actual effort and cost

The service SHALL keep actual person-hours and final cost separately from estimates, including scope, source, currency and tax basis. Counts SHALL be per distinct repair case even when several petitions reference it.

#### Scenario: Multiple petitions for one repair

- **WHEN** two petitions link to one completed case and an authorized inspector records its final invoice and effort
- **THEN** the district aggregate counts the repair once, preserves the original estimate and compares only records with comparable scope and tax basis.
