## ADDED Requirements

### Requirement: F01 Navigation and access states

The frontend SHALL provide public petition pages and a separately authenticated inspector workspace, preserve intended navigation on sign-in, and show explicit loading, empty, expired-session and error states.

#### Scenario: Navigation and access states acceptance

- **WHEN** an expired inspector session returns to a protected deep link
- **THEN** the workspace requests sign-in, leaks no case data and resumes the intended route after authorization.

### Requirement: F02 Report and investigation workspace

The inspector UI SHALL show the original permitted report, candidate jobs, ranked evidence, record versions, conflicting facts, and the next proposed action. It SHALL identify live, replay and degraded states.

#### Scenario: Report and investigation workspace acceptance

- **WHEN** a judge changes the F-42 note or removes the frontage description
- **THEN** the screen shows the changed evidence and next action, or one concrete clarification question.

### Requirement: F03 Inspector review and actuals

The UI SHALL support review, approval, clarification and authorized confirmed field outcomes with distinct workflow labels. It SHALL prevent duplicate actions while pending and recover from stale state without discarding the case context.

#### Scenario: Inspector review and actuals acceptance

- **WHEN** the inspector double-clicks approval and a second tab submits stale evidence
- **THEN** one receipt is displayed and the stale tab prompts refresh or reinvestigation.

### Requirement: F04 Public petitions and moderation

The public UI SHALL support nearby search, pending submission, verified support/withdrawal and a status timeline. A moderator workspace SHALL preview public fields before publish, decline or redirect.

#### Scenario: Public petitions and moderation acceptance

- **WHEN** a resident on a phone opens a redirected petition and supports the canonical request
- **THEN** the UI explains the redirect and confirms the update once without exposing identity or private case references.

### Requirement: F05 Estimate review and display

The inspector UI SHALL display typed measurements, local rates, cost and effort breakdown, estimate version and actuals. The resident UI SHALL show only the approved range, scope, date and tax basis, including stale or withheld status.

#### Scenario: Estimate review and display acceptance

- **WHEN** required rates are missing or an approved range becomes stale
- **THEN** the inspector sees blocking fields and the resident sees the approved status without draft numbers.

### Requirement: F06 Accessibility, language and test gates

The frontend SHALL support German and English, keyboard operation, labelled fields, visible focus, announced status and errors, and a text alternative to map navigation. The same scenarios SHALL pass at mobile and desktop widths.

#### Scenario: Accessibility, language and test gates acceptance

- **WHEN** a keyboard-only German-speaking resident submits a report and corrects an invalid field
- **THEN** focus moves to the error and the resident can complete the flow without a map or pointer.
