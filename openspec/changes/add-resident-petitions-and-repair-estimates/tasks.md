# Implementation checklist

| Order | Slice | Dependency |
| --- | --- | --- |
| 1 | Intake, typed repair scope and synthetic rates | Existing report identity D02 |
| 2 | Public support and estimate calculation | R01 and E01 respectively |
| 3 | Moderation, review and public status | Pilot identity P02 and privacy P04 before real residents |
| 4 | Closed-loop reporting | Stable case IDs and actuals from a partner |

## 1. Resident petitions

- [ ] 1.1 **R01** Build mobile/keyboard-accessible public search, detail and create screens and pending moderation storage. Browser-test overlapping locations and unpublished submissions.
- [ ] 1.2 **R02** Implement account verification, rate limits, support/withdraw transactions and count reconciliation. Integration-test concurrent retries, withdrawal, anonymous writes and closed cases.
- [ ] 1.3 **R03** Implement tenant-scoped moderation, duplicate redirects and idempotent case association. Verify a moderator from another district cannot publish or link a case and support alone cannot trigger dispatch.
- [ ] 1.4 **R04** Implement a sanitized, versioned public projection and timeline. Test stale events, private-field exclusion, reviewed estimate visibility and the difference between referred and repaired. Exercise the full resident-to-inspector flow.

[Petition acceptance scenarios](specs/resident-petitions/spec.md)

## 2. Effort and cost

- [ ] 2.1 **E01** Add versioned regional rate cards, measurement sources and input confirmation. Test missing values, unsupported units, zero productivity, expired rates, zero fees and negative inputs.
- [ ] 2.2 **E02** Build the decimal estimator, line-item breakdown and accessible range display. Verify both worked totals, person-hours, crew-hours, deterministic rounding and input sensitivity.
- [ ] 2.3 **E03** Implement estimate drafts, approval, stale-write checks and publication events. E2E-test a resident viewing a reviewed range, then an inspector changing scope and reapproving.
- [ ] 2.4 **E04** Import or enter actuals, preserve estimates, and compare on matched scope and tax basis. Test duplicate invoice events and two petitions for one case. Run the pilot evaluation in design.md.

[Estimate acceptance scenarios](specs/repair-estimates/spec.md)
