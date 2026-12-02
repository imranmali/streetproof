# Deploy StreetProof to Google Cloud Run

This is the deployment target for the proposed application. The concept repository has no runnable service yet. Complete D13, the Firestore adapter, the approved model configuration and the inspector workflow before using these commands. This runbook assumes Bash, Docker Buildx, jq, gcloud, a billing-enabled dedicated Google Cloud project and an operator authorized to provision its resources. Provisioning and model calls incur charges.

## 1. Verify the release locally

From the release commit, the implementation must provide `mvnw`, a root Dockerfile, and a Compose service named `firestore` that publishes the emulator on localhost:8085. The same application container must serve the UI and API on `0.0.0.0:$PORT`. Cloud Run terminates TLS. Run the offline checks, then one capped synthetic test using the event-approved live model. Never pass partner data to the demo.

```bash
sh ./mvnw verify
docker compose up -d firestore
export FIRESTORE_EMULATOR_HOST=127.0.0.1:8085
export GOOGLE_CLOUD_PROJECT=demo-streetproof
export STREETPROOF_MODE=demo MODEL_MODE=stub PORT=8080
sh ./mvnw spring-boot:run
```

In another terminal, open localhost:8080, run the three seeded scenarios and approve one eligible inspection. Restart the app and verify its receipt persists. CI must also run the emulator integration suite and browser tests. The stub must be visibly labelled, and live mode must fail clearly if its key or model ID is missing.

## 2. Prepare a dedicated demo environment

Use a new shell after local testing. Set `SP_PROJECT` to the project ID, `SP_PRESENTER` to a Google identity email, and `SP_MODEL` to the exact eligible, tool-capable model ID available to your Nebius account. Confirm the provider's processing region separately for a pilot. These examples use Frankfurt for application and database resources.

```bash
set -euo pipefail
: "${SP_PROJECT:?Set SP_PROJECT to the dedicated project ID}"
: "${SP_PRESENTER:?Set SP_PRESENTER to a presenter email}"
: "${SP_MODEL:?Set SP_MODEL to the approved model ID}"
SP_REGION=europe-west3
SP_SERVICE=streetproof-demo
SP_REPO=streetproof-images
SP_SECRET=streetproof-nebius-key
SP_SA="streetproof-runtime@${SP_PROJECT}.iam.gserviceaccount.com"
gcloud auth login
gcloud services enable run.googleapis.com artifactregistry.googleapis.com firestore.googleapis.com secretmanager.googleapis.com iam.googleapis.com --project="$SP_PROJECT"
```

The following creation commands are for first setup. On later releases, reuse the existing resources after verifying project, region, database mode and access. If a default Firestore database already exists elsewhere, choose a different dedicated project before proceeding.

```bash
gcloud artifacts repositories create "$SP_REPO" --repository-format=docker --location="$SP_REGION" --project="$SP_PROJECT"
gcloud firestore databases create --database='(default)' --location="$SP_REGION" --type=firestore-native --project="$SP_PROJECT"
gcloud iam service-accounts create streetproof-runtime --project="$SP_PROJECT"
gcloud projects add-iam-policy-binding "$SP_PROJECT" --member="serviceAccount:$SP_SA" --role=roles/datastore.user
gcloud secrets create "$SP_SECRET" --replication-policy=automatic --project="$SP_PROJECT"
gcloud secrets add-iam-policy-binding "$SP_SECRET" --member="serviceAccount:$SP_SA" --role=roles/secretmanager.secretAccessor --project="$SP_PROJECT"
```

Use a runtime identity with access only to this database project and the dedicated secret. Give the release operator Cloud Run deployment rights, Artifact Registry write access and permission to act as this runtime identity. An IAM administrator performs the one-time bootstrap and presenter IAM changes. For CI, use a separate short-lived federated release identity; PR checks use the emulator and stubs.

## 3. Store the model key and build a traceable image

Enter the key interactively on a trusted machine. Keep shell tracing off. On later releases, reuse a recorded enabled secret version. For rotation, add a version, deploy and smoke the new revision, then retire the previous version after the rollback window. Keep the key entirely out of GitHub, the Docker build context and browser code.

```bash
set +x
read -rsp 'Nebius API key: ' SP_KEY
printf '\n'
SP_VERSION_PATH=$(printf '%s' "$SP_KEY" | gcloud secrets versions add "$SP_SECRET" --data-file=- --project="$SP_PROJECT" --format='value(name)')
unset SP_KEY
SP_VERSION=${SP_VERSION_PATH##*/}
[[ "$SP_VERSION" =~ ^[0-9]+$ ]]
SP_SHA=$(git rev-parse --verify HEAD)
test -z "$(git status --porcelain)"
SP_IMAGE="$SP_REGION-docker.pkg.dev/$SP_PROJECT/$SP_REPO/streetproof"
gcloud auth configure-docker "$SP_REGION-docker.pkg.dev" --quiet
SP_META=$(mktemp)
docker buildx build --platform linux/amd64 --metadata-file "$SP_META" --tag "$SP_IMAGE:$SP_SHA" --push .
SP_DIGEST=$(jq -er '."containerimage.digest"' "$SP_META")
rm -f "$SP_META"
[[ "$SP_DIGEST" =~ ^sha256:[0-9a-f]{64}$ ]]
SP_ENV="STREETPROOF_MODE=demo,MODEL_MODE=live,GOOGLE_CLOUD_PROJECT=$SP_PROJECT,NEBIUS_MODEL=$SP_MODEL,NEBIUS_BASE_URL=https://api.tokenfactory.nebius.com/v1"
```

## 4. First private deployment

Cloud Run supplies PORT. Demo mode must ship the seeded records in the image, persist approvals in Firestore and disable external ticket dispatch. Runtime limits below are starting values. Keep provider quotas and dashboard billing alerts in place; a billing alert does not cap spending.

```bash
sp_deploy() {
  gcloud run deploy "$SP_SERVICE" --project="$SP_PROJECT" --region="$SP_REGION" \
    --image="$SP_IMAGE@$SP_DIGEST" --service-account="$SP_SA" \
    --no-allow-unauthenticated --port=8080 --cpu=1 --memory=1Gi \
    --concurrency=4 --min-instances=0 --max-instances=2 --timeout=60s \
    --set-env-vars="$SP_ENV" --set-secrets="NEBIUS_API_KEY=$SP_SECRET:$SP_VERSION" "$@"
}
sp_deploy
gcloud run services add-iam-policy-binding "$SP_SERVICE" --region="$SP_REGION" --project="$SP_PROJECT" --member="user:$SP_PRESENTER" --role=roles/run.invoker
SP_URL=$(gcloud run services describe "$SP_SERVICE" --region="$SP_REGION" --project="$SP_PROJECT" --format='value(status.url)')
curl -s -o /dev/null -w '%{http_code}\n' "$SP_URL/health/live"
gcloud run services proxy "$SP_SERVICE" --region="$SP_REGION" --project="$SP_PROJECT" --port=8080
```

The anonymous check should return 401 or 403. The presenter signs in to gcloud and runs the proxy command on their own machine. Open localhost:8080. In another terminal, check `curl -fsS http://localhost:8080/health/ready`, run the three seeded cases, confirm live status and correct citations, approve the completed-work case twice and verify one receipt. Check logs for error categories and token counts. Record the Git SHA, digest, secret version, model ID, revision, benchmark version and smoke result in the release record. If the first release fails, keep it private and repair it before inviting presenters.

## 5. Subsequent releases and rollback

With the same shell variables and function, use the new image digest from step 3. At the start of a single-stable-revision release, read the actual revision carrying 100% of traffic. Stop and inspect traffic manually if a split already exists.

```bash
SP_STABLE=$(gcloud run services describe "$SP_SERVICE" --project="$SP_PROJECT" --region="$SP_REGION" --format=json | jq -er '[.status.traffic[] | select(.percent == 100) | .revisionName] | unique | select(length == 1) | .[0]')
sp_deploy --no-traffic --tag=candidate
SP_CANDIDATE=$(gcloud run services describe "$SP_SERVICE" --project="$SP_PROJECT" --region="$SP_REGION" --format=json | jq -er '.status.traffic[] | select(.tag == "candidate") | .revisionName')
gcloud run services proxy "$SP_SERVICE" --tag=candidate --region="$SP_REGION" --project="$SP_PROJECT" --port=8081
```

Run the same checks on localhost:8081. Stop the proxy with Ctrl+C. With pilot traffic, first use an agreed small canary and monitor it; explicitly promote only after acceptance. These commands show the simple single-revision demo promotion and its reversal:

```bash
gcloud run services update-traffic "$SP_SERVICE" --project="$SP_PROJECT" --region="$SP_REGION" --to-revisions="$SP_CANDIDATE=100"
```

If errors, unsupported referrals or missing approvals appear after promotion:

```bash
gcloud run services update-traffic "$SP_SERVICE" --project="$SP_PROJECT" --region="$SP_REGION" --to-revisions="$SP_STABLE=100"
gcloud run services logs read "$SP_SERVICE" --project="$SP_PROJECT" --region="$SP_REGION" --limit=50
```

Verify the old revision serves a known case and previously approved receipts remain readable. Traffic rollback does not undo data writes. Use additive schema changes and versioned records. Before removing old data formats, rehearse restoration in a separate environment. If Nebius returns 401/403, check the pinned secret version, selected model access and provider configuration. For 429/timeout, inspect quota and the bounded retry metrics. For Firestore permission errors, check runtime identity and project/database location.

## 6. Moving to pilot and managing spend

Create a separate pilot project, dedicated service identity, database and keys. Implement P02–P04 and P06 before handling municipal records. Use verified operator identity, tenant separation, partner-approved retention, redacted logs, backups and a restore rehearsal. Keep outbound partner writes disabled in shadow mode and enable them only through P05 after an approved sandbox test. Confirm storage/model processing locations and partner terms. Set Cloud Billing and provider alerts, per-session run limits and a named on-call owner. To close a demo, revoke presenter invocations, remove obsolete candidate tags and disable unused model keys after checking other revisions; review retained Firestore, secrets and image costs separately.

[Cloud Run container contract](https://docs.cloud.google.com/run/docs/container-contract) · [Private service proxy](https://docs.cloud.google.com/sdk/gcloud/reference/run/services/proxy) · [Secret versions](https://docs.cloud.google.com/run/docs/configuring/services/secrets) · [Revision traffic and rollback](https://docs.cloud.google.com/run/docs/rollouts-rollbacks-traffic-migration) · [Firestore setup](https://docs.cloud.google.com/sdk/gcloud/reference/firestore/databases/create) · [Nebius API example](https://dev.nebius.com/cookbook/claude-code-token-factory-relay)
