# StreetProof backend

This branch implements the Java 21 Spring Boot backend. It serves JSON APIs for a frontend and starts with synthetic data. The API routes in the [full-stack design](../openspec/changes/define-full-stack-contracts/design.md) describe the frontend integration.

## Run locally

```bash
sh ./mvnw verify
STREETPROOF_STORE=memory STREETPROOF_SURFACE=local STREETPROOF_SECURE_COOKIE=false sh ./mvnw spring-boot:run
```

Memory mode is for synthetic development and loses state on restart. For persistent local development run `docker compose up -d firestore`, then use `FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 GOOGLE_CLOUD_PROJECT=demo-streetproof STREETPROOF_STORE=firestore` with the same local-surface and cookie settings.

## Inspect a report

```bash
sp_cookies=$(mktemp)
curl -fsS -c "$sp_cookies" http://localhost:8080/api/session
sp_report=$(curl -fsS -b "$sp_cookies" -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: demo-report-1' -d '{"text":"Hole outside 18 on the bakery side","street":"Beispielstraße"}' \
  http://localhost:8080/api/reports | jq -r .id)
curl -fsS -b "$sp_cookies" -H 'Content-Type: application/json' -H 'Idempotency-Key: demo-run-1' \
  -d '{"version":1}' "http://localhost:8080/api/reports/$sp_report/investigations"
rm -f "$sp_cookies"
```

Each request using the same cookie belongs to the same demo session. Change the F-42 crew note via `PUT /api/demo/fixture` using `{"surface":"temporary"}`. Use a new idempotency key to investigate again. A draft can be approved using the decision ID and an `expectedSourceVersions` object keyed by cited job ID. A stale report or source version blocks approval.

The petition estimate fixture is `demo-pavement` version 1. Submit confirmed 8 m², `repairType=pavement`, an explicit measurement source and `expectedScopeVersion=0` for the first draft. The draft returns €605–€825 net and 6–10 person-hours. Approve with the returned version and scope version, rate-card version and an explicit `publish` flag.

## Configuration and pilot limits

- Demo API defaults to the private surface and labelled stub inference. For real model access, use `MODEL_MODE=live`, `NEBIUS_API_KEY` and an approved `NEBIUS_MODEL`. Store the key outside the repo. Live requests use scoped tools, a shared deadline and redacted report fields.
- Pilot authentication validates an OIDC bearer token against the configured HTTPS `STREETPROOF_ISSUER` and `STREETPROOF_JWKS`, and `STREETPROOF_AUDIENCE`. The identity provider must issue the trusted `streetproof_role` and `streetproof_tenant` claims from administrator-managed membership. Use independently configured public/private surfaces. Local mode serves both surfaces under a synthetic session.
- The backend stores published petition fields separately from raw cases in its logical data model. Physical isolation of public/private Firestore credentials, district retention/backup controls and a partner sandbox acceptance run remain pilot work. By default, approvals create a local receipt and queue only. Keep real records and public pilot deployment on hold until those controls are in place.
- Imports currently accept bounded normalized EPSG:4326 records as JSON. Provide a SHA-256 checksum over the records array serialized with object fields sorted and no added whitespace. A quarantined import cannot replace the published snapshot. CSV/GeoJSON partner adapter and other coordinate systems are pending.
- The in-repo workflow tests exercise the HTTP application with the memory store. Cloud Run, Firestore emulator and a real second-model evaluation need separate integration evidence. The [deployment runbook](deployment.md) covers the private demo target.

## Partner handoff

The configurable adapter is disabled by default and always disabled in demo mode. Set `STREETPROOF_PARTNER_URL`, `STREETPROOF_PARTNER_TOKEN` and `STREETPROOF_PARTNER_DISTRICT` only for an approved district sandbox. The adapter expects authenticated `GET /tickets/{externalReference}` and idempotent `POST /tickets`. An inspector can inspect delivery via `GET /api/queue/{decisionId}/delivery` and trigger delivery with `POST /api/queue/{decisionId}/deliver`. A leased attempt checks the stable reference before sending, backs off after a transient fault, and stops for manual reconciliation when it cannot safely proceed. Schedule production delivery only after the actual partner contract and retry behavior have been verified.
