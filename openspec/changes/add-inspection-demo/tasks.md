# Implementation tasks

Each ID maps to a requirement and an acceptance scenario. Mark an item complete only when its verification evidence is attached to the implementation PR. Dependencies are task IDs.

## 1. case-records

- [ ] 1.1 **D01 — Reproducible reference records.** Implement fixture loader, snapshot version and session reset. Exercise two simultaneous sessions. Dependencies: none. [Acceptance](specs/case-records/spec.md#requirement-d01-reproducible-reference-records)
- [ ] 1.2 **D02 — Report intake.** Implement intake validation and German/English sample reports. Test blank text, invalid coordinates and a street without a map pin. Dependencies: D01. [Acceptance](specs/case-records/spec.md#requirement-d02-report-intake)
- [ ] 1.3 **D03 — Candidate retrieval.** Implement address-range, date and distance search. Test opposite pavements, boundary dates and empty searches. Dependencies: D01. [Acceptance](specs/case-records/spec.md#requirement-d03-candidate-retrieval)
- [ ] 1.4 **D04 — Versioned evidence lookup.** Implement get_record and narrow DTOs. Test out-of-scope IDs and missing notes. Dependencies: D03. [Acceptance](specs/case-records/spec.md#requirement-d04-versioned-evidence-lookup)

## 2. investigation

- [ ] 2.1 **D05 — Bounded model tool use.** Implement the OpenAI-compatible adapter and bounded agent loop. Confirm one real tool call, record the checkpoint and capture token usage. Dependencies: D03, D04. [Acceptance](specs/investigation/spec.md#requirement-d05-bounded-model-tool-use)
- [ ] 2.2 **D06 — Evidence-backed action selection.** Implement the decision schema, prompt and exact citation checks, including scope, version and quote membership. Reject unsupported quotes and preserve contradictory evidence. Dependencies: D05. [Acceptance](specs/investigation/spec.md#requirement-d06-evidence-backed-action-selection)
- [ ] 2.3 **D07 — Provider failure recovery.** Handle timeouts, 429 with backoff, nonretryable errors and malformed output. Exercise each failure with a stub provider. Dependencies: D05. [Acceptance](specs/investigation/spec.md#requirement-d07-provider-failure-recovery)
- [ ] 2.4 **D08 — Instruction isolation.** Separate instructions from records and test a misleading note, an invented record ID and an unsupported action. Dependencies: D04, D06. [Acceptance](specs/investigation/spec.md#requirement-d08-instruction-isolation)

## 3. inspector-workflow

- [ ] 3.1 **D09 — Inspector evidence screen.** Build the single-screen UI with accessible controls and a scenario switcher. Browser-test all three demo paths. Dependencies: D02, D06, D07. [Acceptance](specs/inspector-workflow/spec.md#requirement-d09-inspector-evidence-screen)
- [ ] 3.2 **D10 — Human approval and audit.** Implement transactional approval, revision check and session-scoped queue. Test double click, concurrent approval, stale evidence and restart. Dependencies: D01, D06, D09. [Acceptance](specs/inspector-workflow/spec.md#requirement-d10-human-approval-and-audit)

## 4. evaluation

- [ ] 4.1 **D11 — Frozen benchmark and comparators.** Create distinct development and holdout cases, comparator and offline scoring command. Check identical case IDs and absence of answer leakage. Dependencies: D01, D05. [Acceptance](specs/evaluation/spec.md#requirement-d11-frozen-benchmark-and-comparators)
- [ ] 4.2 **D12 — Honest scorecard.** Implement scoring and publish counts with numerator and denominator, p50/p95 latency, tokens and priced failed calls. Review wrong cases and write the bounty explanation. Dependencies: D06, D07, D11. [Acceptance](specs/evaluation/spec.md#requirement-d12-honest-scorecard)

## 5. demo-release

- [ ] 5.1 **D13 — Portable application and tests.** Scaffold Java 21/Spring Boot with Maven Wrapper and a static UI, implement Firestore storage/emulator and test entry points. Package one image. Dependencies: none. [Acceptance](specs/demo-release/spec.md#requirement-d13-portable-application-and-tests)
- [ ] 5.2 **D14 — Private deployment and secrets.** Run the deployment guide in a dedicated project, test anonymous denial and authenticated approval across a revision change, and record the deployed digest. Dependencies: D10, D13. [Acceptance](specs/demo-release/spec.md#requirement-d14-private-deployment-and-secrets)
- [ ] 5.3 **D15 — Release recovery and monitoring.** Exercise candidate smoke and rollback. Capture a latency/cost summary and a redacted trace for both success and failure. Dependencies: D07, D12, D14. [Acceptance](specs/demo-release/spec.md#requirement-d15-release-recovery-and-monitoring)
