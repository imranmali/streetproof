# District pilot design

## Context

Start with one read-only export from a partner who can supply both permit geometry and an inspector's actual outcome. Measure the full investigation, including cases the agent declines. Product viability depends on data access, recurring volume and time saved after human review.

## Decisions

- Isolate each pilot environment from the demo. Authenticate the operator with IAP or an equivalent configured OIDC gateway. Validate signature, issuer, expiration and audience. Map the subject to tenant and role on the server and block routes that bypass the gateway. Use tenant-scoped server repositories for every record, queue and audit read/write. Pilot approval records the authenticated subject. [Google IAP signed identity](https://docs.cloud.google.com/iap/docs/signed-headers-howto)
- Land each import under a partner and snapshot ID. Validate mandatory fields, normalize Berlin addresses and transform the declared coordinate reference system to WGS84. Keep the original provenance and a content hash. Publish a snapshot pointer after validation. Quarantine defects with actionable row errors. Keep the prior version readable while active investigations reference it.
- Record the operator's agreement, correction or reason for escalation. Freeze a historical evaluation set and keep later learning examples outside it. Re-run the previous benchmark on every prompt, model, retrieval or policy change.
- For an approved external handoff, atomically persist receipt and outbox event, then dispatch separately. Use an external idempotency key from tenant plus approval ID. If the remote API lacks idempotency or lookup, move ambiguous deliveries to an operator queue. Track local acceptance, partner acknowledgement and inspector-confirmed repair as distinct states.
- Require the partner to approve fields, retention, model-region handling, access, export and deletion procedures before real data enters inference. Agree who handles an interrupted service or an urgent report under the partner's existing intake process. Operating a Cloud Run service in Germany alone does not establish where a model provider processes requests.

## Migration, failure and exit

Use backward-compatible additions to stored documents, dual-read old versions when necessary and preserve approval IDs across deploys. Prefer replay into a clean environment for import revisions. Run an isolated restore and reconcile approval counts and outbox receipts before restoring normal delivery. On pilot exit, return the agreed export, disable partner delivery and credentials, and record completion of the retention/deletion agreement. Keep synthetic demo material independently reusable.

## Pilot decision

Offer shadow mode first. After acceptance, enable inspector-approved delivery for one team; retain a kill switch. Hold weekly error reviews with that team. Consider another district or tree maintenance only when evidence supports the business case. [Pilot decision gates](../../../docs/implementation-plan.md)
