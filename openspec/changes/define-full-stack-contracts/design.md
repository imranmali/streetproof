# Architecture and API contract

## Runtime and trust boundaries

Use Java 21 and Spring Boot with Firestore, a Nebius adapter and jobs for investigations, imports and projections. Keep the inspector API private and expose a separate resident service with no access to private inspection collections. Pilot routes use verified identity and a server-owned membership map. Demo routes use an isolated opaque session. Residents may view public pages anonymously and use a verified account for their own writes. Enforce CSRF protection for cookie-backed writes, origin allowlists, payload bounds and server-side authorization. Use synthetic data for local and demo profiles.

## Routes

Paths are relative to the owning service. Preserve the demo routes in the inspection proposal. Paginated GETs return `{items,nextCursor}` and default to 25 items with a maximum of 100. Mutations with a retryable client-side action accept `Idempotency-Key`. Scope keys to actor, route and resource and compare the normalized request hash. A repeat returns the original receipt or current job reference. Versioned mutations also take the expected resource version.

| Route | Request or query | Result or state |
| --- | --- | --- |
| Private GET /api/session | Verified connection | Permissions, locale and operating mode |
| Private GET, POST /api/reports | Filters or text and street/point | Case page or 201 with ID and version |
| Private GET /api/reports/{id} | Case scope | Report, authorized evidence, current draft and status |
| Private POST /api/reports/{id}/investigations | Expected case version | 200 terminal draft or 202 with persisted run ID |
| Private GET /api/reports/{id}/investigations/{runId} | Case scope | Queued, running, completed or manual review |
| Private POST /api/reports/{id}/approvals | Decision ID and expected source revisions | Approval receipt; no write on stale or ineligible decision |
| Private POST /api/reports/{id}/outcomes | Field finding, evidence reference and case version | Recorded verification event, optionally a completed repair |
| Private POST /api/imports; GET /api/imports/{id} | Partner export reference, checksum and mapping; read by ID | Staged version and row-level validation results |
| Private POST /api/imports/{id}/publish | Expected snapshot pointer | Approved version becomes current atomically |
| Private GET /api/moderation/petitions; POST /api/moderation/petitions/{id}/decision | Status filter or publish/decline/redirect, reason and expected version | Sanitized projection event and authorized case association |
| Private GET /api/rate-cards; POST /api/rate-cards | District, effective date or typed rate version | Rate versions; write requires rate-card administrator |
| Private GET, POST /api/reports/{id}/estimates | Read history or confirmed scope, crew inputs and rate-card version | Draft version, range and breakdown, or named blockers |
| Private POST /api/reports/{id}/estimates/{estimateId}/approval | Expected scope and rate-card versions plus publication choice | Reviewed version and public projection event |
| Private POST /api/reports/{id}/actuals | Work and invoice source, hours, amount, unit, currency and tax basis | Idempotent actuals receipt |
| Public GET /api/petitions; GET /api/petitions/{publicId} | District, generalized location, cursor or public ID | Sanitized results, timeline and approved estimate summary |
| Public POST /api/petitions; GET /api/my/petitions | Verified resident, title, description and location; list owned submissions | Pending moderation receipt or own submission statuses |
| Public PUT, DELETE /api/petitions/{publicId}/support | Verified resident and canonical ID | Current own support state and reconciled count |
| GET /health/live; GET /health/ready | Platform probes | Process state and required storage/config readiness; zero model calls |

Use `{code,message,fields,requestId}` errors with 400 malformed input, 401 missing authentication, 403 forbidden action on a resource the actor may know exists, 404 hidden or absent resource, 409 stale/idempotency conflict, 422 invalid domain input, 429 bounded-rate rejection and 503 temporary unavailability. Unknown or invalid cursor returns 400. UI retries safe reads with bounded backoff; for uncertain writes, reuse the original key and payload. Localize by error code and use field paths to focus invalid controls.

## Persistence and processing

| Record | Scope and invariants |
| --- | --- |
| Report, source snapshot, investigation | Tenant/demo session plus case; immutable source versions and candidate excerpts. Investigation stores case revision, model/prompt versions, action, citations, missing evidence and timing. |
| Approval, outbox, audit | Unique receipt per actionable decision. Persist atomically with an outbox event only where delivery is enabled. Worker claims expire, terminal failures need operator review, and deduplication uses stable partner references. Reconcile uncertain external acceptance before resend. |
| Field outcome and feedback | Record inspection finding, source, reviewer, timestamp and evidence. A visit approval does not verify a repair. Verified, permissioned history can help choose questions and cannot replace current evidence. |
| Petition and support | Public ID separate from private case ID. Unique active support by canonical petition and resident. Public document carries only approved text, generalized location, count, status, date and reviewed estimate. Projection applies monotonic source versions. |
| Rate card, scope, estimate and actual | District-scoped immutable rate and confirmed scope revisions. Preserve decimal quantities and totals, units, EUR and tax basis. Approval checks versions transactionally. Deduplicate actuals by tenant, repair and external source reference. |

Use server-generated times and stable IDs. Index list queries by scope, status and updated time with ID tie-breaker. Apply additive document changes with compatibility reads. Rehearse restore and compare approval and outbox totals before restoring partner delivery.

## Investigation and user experience

Nemotron receives redacted report text and scoped read-only tools. Preserve the existing four tool call, one repair, one transient retry and 25-second overall limits. Store original and redacted source fields separately. Return `missingEvidence` items with a question, potential source and decision impact. Never infer liability or unsupported cost. Calculate costs in the typed estimator from confirmed inputs. Keep the public view working when inference is unavailable.

| Frontend route | Required states |
| --- | --- |
| /inspect/reports and /inspect/reports/{id} | Queue, intake, loading, sources, waiting/running, draft, clarification, degraded review, stale approval, receipt and field confirmation. |
| /inspect/moderation and /inspect/reports/{id}/estimates | Pending/redirected petition preview, approved projection, completed repair actuals, missing rate, estimate draft, ready to publish and stale scope. |
| /petitions, /petitions/new and /petitions/{publicId} | Nearby results, empty search, draft/receipt, sign-in for support, withdrawal, redirect, timeline and approved/withheld estimate. |

Use one shared API client per surface, safe text rendering, German and English messages, keyboard navigation and a text alternative to map selection. Avoid optimistic approval. Use visible timestamps, explicit status badges and announced updates. No browser receives provider credentials, raw staff notes outside authorized inspector views or hidden signer data.

## Implementation and release gates

Build the shared contracts and repositories first. Backend and frontend can then develop against typed fixtures. Run schema and permission tests, emulator integration, browser E2E and separate capped real-provider smoke. Freeze the existing 20-case benchmark before tuning; evaluate memory separately against the same cases. Verify approval and support convergence under concurrent requests. Check mobile, keyboard, locale, 429, 503, stale status and no private data in snapshots. Require a second-revision Cloud Run smoke and a restore rehearsal for pilot deployment. See the [deployment runbook](../../../docs/deployment.md).
