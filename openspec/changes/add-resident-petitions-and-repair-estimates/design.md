# Design and worked example

## User journeys

A resident searches for a nearby pavement issue before creating a petition. A moderator removes personal details, confirms the district and links a new or existing private case. Other residents see the request, support or withdraw, and revisit a stable status page. A case may have several independently created petitions. A moderator can redirect a duplicate to the canonical page; supporters decide whether to support that page themselves.

An inspector selects a repair type, confirms the measured area, chooses a locally approved rate card, and previews low and high scenarios. The inspector sees effective date, quantities, productivity, equipment, materials, fixed charges, contingency and tax assumptions. A resident sees the approved estimate summary and the last update. Petition volume never multiplies a repair budget.

## Access and consistency

Keep the inspector service private as described in the existing deployment runbook. Deploy a separate public-facing component that reads only an explicitly projected public dataset and accepts a narrow set of authenticated resident commands. Scope private and public credentials to their respective stores. The district publishes sanitized fields through a retryable event keyed by petition ID and version. Ignore duplicate or older events. An opaque public ID provides no access to a private case, raw report, signer identity or unapproved estimate.

Use transactions for one active support per (petition ID, resident account ID). Count the set of active support records; cached counts must reconcile to that set. Keep a record of moderation, estimate approval and public status transitions. Prevent writes to closed or redirected petitions. Expire verification links and rate-limit write attempts. Allow residents to use the page on a phone or keyboard with explicit success/error messages. Keep optional notification opt-in separate from support and support withdrawal.

## Calculation contract

An estimate belongs to a district, case, scope revision and rate-card version. Use decimal arithmetic and explicit units and currency. Compute each scenario separately, then present the two totals as an ordered range. For the initial single sequential crew and one activity:

- Crew-hours = setup crew-hours + measured quantity ÷ productivity per crew-hour.
- Person-hours = crew-hours × crew size. Duration is crew working time and excludes waiting for permits, curing or scheduling.
- Direct cost = person-hours × hourly labour rate + quantity × unit material rate + equipment hours × equipment rate + fixed fees.
- Net planning total = direct cost × (1 + contingency fraction). Round each scenario total once to cents. Show the rate card's tax basis explicitly; the first release displays net EUR and excludes VAT. A preliminary estimate does not represent a quote or commitment.

### Synthetic acceptance fixture

Assume 8 m², two workers, one setup crew-hour, labour €40/person-hour, materials €25/m², equipment €20/crew-hour, fixed fees €50, contingency 10%. All prices below are synthetic.

| Scenario | Productivity | Crew-hours | Person-hours | Labour | Material | Equipment | Fees | Net incl. contingency |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Low cost | 4 m²/crew-hour | 3 | 6 | €240 | €200 | €60 | €50 | €605 |
| High cost | 2 m²/crew-hour | 5 | 10 | €400 | €200 | €100 | €50 | €825 |

Resident summary: **6–10 person-hours, 3–5 working hours for a two-person crew, €605–€825 excluding VAT**, plus estimate date and scope. When a required measurement or applicable rate is absent, display the missing input and withhold the numeric estimate. If the estimate may be sensitive, the reviewer can withhold it from public view; the petition stays visible.

## Delivery and dependencies

1. Build using synthetic petitions and the fixture above. Add calculator unit tests before connecting a model. An LLM may suggest a repair category or extract draft inputs with citations. Only confirmed, typed quantities and approved rates feed the calculator.
2. Implement support transactions and projections. Integrate authenticated moderator/inspector roles from pilot P02, approved interaction with personal data from P04, and case identifiers from D02/D10. External handoff, if enabled, follows P05.
3. Pilot one district and one repair type. Measure duplicate requests, moderation workload, fraction of cases with sufficient inputs, range coverage on completed jobs and median absolute percentage error for nonzero actuals. Report sample size and exclude unresolved jobs from accuracy denominators. Compare with the inspector's existing estimate on the same cases before adding further trades, tax treatments or multi-crew scheduling.
