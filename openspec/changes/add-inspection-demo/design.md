# Demo architecture

## Context

The initial repository contains a concept README. This design is a contract for future PRs. The intended stack is Java 21, Spring Boot, Maven Wrapper, a static HTML/JS inspector screen and one container. This keeps one process and one deployment within reach of a small Berlin hackathon team.

## Decisions

| Component | Implementation contract |
| --- | --- |
| Intake | `POST /api/reports` takes text, street or coordinates and an optional district within the seeded area. The server assigns a case ID, session and record version. Empty input returns 400. |
| Investigation | `POST /api/reports/{id}/investigations` snapshots source versions and returns a draft or a manual-review result. A client-supplied idempotency key scoped to session + case prevents duplicate runs. A timed-out client can retrieve the persisted run by ID or retry with the same key. |
| Read-only tools | `find_jobs(street, point, from, to)` returns at most five candidates. The server supplies session and district. `get_record(id, version)` accepts only one of those candidates. Search uses normalized street, date and distance. Preserve side-of-street and odd/even ranges for comparison. |
| Agent contract | JSON fields: action enum, nullable jobId, citations [{recordId, version, field, quote}], short rationale and optional clarification. Quote bytes must match the allowed source field in the snapshot. Referral requires a valid permit/location citation and job-status evidence. Unresolvable conflict or an absent note requires clarification or manual review. |
| Budget | At most four tool calls, one repair turn and one transient retry, all inside a 25-second deadline. Enforce limits in code. Bound input sizes and output tokens. Record model and prompt versions plus SDK usage. Propagate an explicit degraded status if the run fails. |
| Human review | `GET /api/reports/{id}` returns the draft and source excerpts. `POST /api/reports/{id}/approvals` takes decision ID, expected versions and an idempotency key. Wrong session returns 404, stale state returns 409, and a repeat of a successful operation returns the original receipt. Clarification/manual review cannot enqueue a contractor referral. |
| State | Immutable synthetic seed files ship with the image. Session overrides, reports, runs, approvals, local queue and audit events use Firestore. Use the emulator locally. Cloud Run memory and disk may disappear between requests. An approval transaction checks current source versions and writes the receipt, queue item and event together. |
| Session boundary | In demo mode a server-generated, opaque, HttpOnly, SameSite cookie scopes the fixture variant and queue. Use Secure on HTTPS, same-origin state changes and expiration. Cloud Run IAM controls which presenters can reach the whole service. A session label is never a pilot user identity. |
| Health and logs | `/health/live` verifies the process. `/health/ready` checks configuration and storage availability. Keep both free of chargeable inference calls. Log correlation ID, action, latency, provider status and token counts. Keep prompt content, contacts, coordinates and keys out of logs. |

### Example contract for a completed repair

```json
{
  "action": "inspect_completed_work",
  "jobId": "F-42",
  "citations": [
    {"recordId":"F-42","version":1,"field":"permit","quote":"bakery-side footpath, 16–20"},
    {"recordId":"F-42","version":1,"field":"crewNote","quote":"final surface installed"}
  ],
  "rationale":"The permit covers the reported frontage and the crew recorded completion.",
  "clarification":null
}
```

Seed those exact strings for this example. A valid quote can still be irrelevant. Human-labelled action and citation relevance are scored separately from exact matching.

## Risks and tests

Use JUnit for coordinate bounds, temporal filters, action and quote validation. Use a provider test double and Firestore emulator for integration. Use Playwright for the three judge scenarios, double-click approval and degraded mode. Perform one live two-tool investigation separately and label it as live. Resolve model access and tool compatibility with the event organizer before tuning prompts. Confirm the tool feedback survives malformed model output and retries within the deadline.

If build time runs short, prioritize the two permits, real Nebius call, evidence screen and fair benchmark. Rehearse locally and describe cloud verification as pending if it has not run. [Nebius API cookbook](https://dev.nebius.com/cookbook/claude-code-token-factory-relay)
