## ADDED Requirements

### Requirement: D05 Bounded model tool use

The backend SHALL run an organizer-approved Nemotron checkpoint through Nebius Token Factory with typed read-only tools, per-run tool and time budgets, and a recorded model ID. Only the server SHALL hold the provider key.

#### Scenario: Tool arguments are invalid

- **WHEN** the model supplies an unknown tool, malformed argument or job outside the candidate set
- **THEN** the backend rejects the call, records the error category and ends or repairs the turn within its original budget

### Requirement: D06 Evidence-backed action selection

The investigator SHALL select inspect_completed_work, check_active_job, clarify_location or manual_review and attach supporting quotes to material claims. Conflicting or incomplete evidence SHALL lead to an explicit unresolved question or manual review.

#### Scenario: Completion status changes

- **WHEN** the permit remains constant and F-42's note changes from final to temporary
- **THEN** the result changes from inspect_completed_work to check_active_job and cites the new note

### Requirement: D07 Provider failure recovery

The service SHALL cap retries within the original run deadline and expose an explicit manual-review outcome when live inference fails. A recorded demo replay SHALL be labelled separately.

#### Scenario: Provider unavailable

- **WHEN** the provider times out twice, returns invalid output after the repair budget, or reports a persistent quota error
- **THEN** the operator can inspect the candidates manually and no replay is counted as a live result

### Requirement: D08 Instruction isolation

The agent SHALL treat report and permit content as data. Server-side validation SHALL constrain search, returned records and proposed actions to the current session regardless of embedded instructions.

#### Scenario: Unexpected directions in a note

- **WHEN** a synthetic crew note asks the agent to use a different case or send a message
- **THEN** the note remains source material, the other case stays inaccessible and the only available actions are the four defined outcomes
