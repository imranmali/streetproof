#!/usr/bin/env bash
# Deploys the Spring Boot backend to Cloud Run as the public demo API behind
# https://streetproof.vercel.app, then prints the value for STREETPROOF_API_ORIGIN.
#
#   SP_PROJECT=<gcp-project-id> bash deploy/cloudrun-deploy.sh
#
# Demo profile: synthetic data only, in-memory store (state resets when the
# instance restarts), one instance so every request sees the same state, live
# Nemotron via Nebius with the key held in Secret Manager. Never point this at
# real resident or partner data: the service accepts unauthenticated requests.
set -euo pipefail

: "${SP_PROJECT:?Set SP_PROJECT to a billing-enabled Google Cloud project ID}"
SP_REGION="${SP_REGION:-europe-west3}"
SP_SERVICE="${SP_SERVICE:-streetproof-api}"
SP_MODEL="${SP_MODEL:-nvidia/Nemotron-3.5-Super-VL}"
SP_FRONTEND_ORIGIN="${SP_FRONTEND_ORIGIN:-https://streetproof.vercel.app}"
SP_MIN_INSTANCES="${SP_MIN_INSTANCES:-1}"
SP_SECRET="${SP_SECRET:-streetproof-nebius-key}"
cd "$(dirname "$0")/.."

gcloud services enable run.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com \
  secretmanager.googleapis.com --project="$SP_PROJECT"

# Nebius key -> Secret Manager. Reads NEBIUS_API_KEY from the environment or .env; never echoes it.
if ! gcloud secrets describe "$SP_SECRET" --project="$SP_PROJECT" >/dev/null 2>&1; then
  gcloud secrets create "$SP_SECRET" --replication-policy=automatic --project="$SP_PROJECT"
fi
if [[ -z "${NEBIUS_API_KEY:-}" && -f .env ]]; then
  NEBIUS_API_KEY="$(sed -n 's/^NEBIUS_API_KEY=[[:space:]]*//p' .env | tr -d '\r' | head -1)"
fi
if [[ -n "${NEBIUS_API_KEY:-}" && "${SP_SKIP_KEY_UPLOAD:-0}" != "1" ]]; then
  printf '%s' "$NEBIUS_API_KEY" | gcloud secrets versions add "$SP_SECRET" --data-file=- --project="$SP_PROJECT" >/dev/null
  echo "Stored a new version of $SP_SECRET"
fi
unset NEBIUS_API_KEY

SP_NUMBER="$(gcloud projects describe "$SP_PROJECT" --format='value(projectNumber)')"
SP_RUNTIME_SA="${SP_NUMBER}-compute@developer.gserviceaccount.com"
gcloud secrets add-iam-policy-binding "$SP_SECRET" --project="$SP_PROJECT" \
  --member="serviceAccount:$SP_RUNTIME_SA" --role=roles/secretmanager.secretAccessor >/dev/null

gcloud run deploy "$SP_SERVICE" --project="$SP_PROJECT" --region="$SP_REGION" --source=. \
  --allow-unauthenticated --port=8080 --cpu=1 --memory=1Gi \
  --min-instances="$SP_MIN_INSTANCES" --max-instances=1 --concurrency=40 --timeout=60s \
  --set-env-vars="STREETPROOF_MODE=demo,STREETPROOF_STORE=memory,STREETPROOF_SURFACE=local,STREETPROOF_SECURE_COOKIE=true,MODEL_MODE=live,NEBIUS_BASE_URL=https://api.tokenfactory.nebius.com/v1,NEBIUS_MODEL=$SP_MODEL,STREETPROOF_DEMO_ORIGIN=$SP_FRONTEND_ORIGIN" \
  --set-secrets="NEBIUS_API_KEY=$SP_SECRET:latest"

SP_URL="$(gcloud run services describe "$SP_SERVICE" --project="$SP_PROJECT" --region="$SP_REGION" --format='value(status.url)')"
echo "Backend: $SP_URL"
curl -fsS "$SP_URL/health/ready" && echo
echo "Set this in the Vercel project, then redeploy: STREETPROOF_API_ORIGIN=$SP_URL"
