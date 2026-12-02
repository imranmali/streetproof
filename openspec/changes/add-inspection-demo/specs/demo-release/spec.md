## ADDED Requirements

### Requirement: D13 Portable application and tests

The application SHALL build from a clean checkout into a Linux container, listen on PORT, and expose readiness and liveness endpoints. Offline tests SHALL run without a model credential.

#### Scenario: Fresh checkout

- **WHEN** CI builds the image and exercises the three fixture scenarios using the emulator and model stub
- **THEN** smoke, integration and end-to-end tests pass and the report identifies which checks used a stub

### Requirement: D14 Private deployment and secrets

The deployed demo SHALL require an authenticated invoker, use a dedicated runtime identity and read a pinned provider secret version. Session data SHALL survive instance replacement.

#### Scenario: New instance serves an approved case

- **WHEN** an authorized presenter reconnects after instance replacement and an anonymous caller requests the same URL
- **THEN** the presenter recovers the queue receipt and anonymous invocation is denied

### Requirement: D15 Release recovery and monitoring

The release SHALL record revision, image digest, fixture and model versions, emit redacted metrics, and support routing traffic back to a known healthy revision.

#### Scenario: Candidate fails smoke

- **WHEN** a candidate cannot complete a model call or an approval check
- **THEN** the previous healthy revision keeps or regains traffic and existing queue receipts remain readable
