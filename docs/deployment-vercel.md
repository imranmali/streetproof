# Vercel deployment

https://streetproof.vercel.app serves one site, built by `deploy/vercel-build.mjs`:

| Path | Content |
| --- | --- |
| `/` | The React app (`frontend/`) |
| `/pitch/` | The five-minute pitch (`pitch/index.html`) |
| `/preview` | The static browser demo (`frontend/preview.html`); works without a backend |
| `/proof/` | Model-measurement proof: the benchmark report, cases, traces and vision results from `eval/` |
| `/api/*`, `/health/*` | Proxied to the Java backend at `STREETPROOF_API_ORIGIN` |

Old proof links (`/report`, `/baseline/…`, `/vision/…`) redirect to `/proof/…`.

## Connecting the backend

The Spring Boot backend runs on Vercel as a container, in a second project `streetproof-api` (https://streetproof-api.vercel.app):

- **Build:** Root Directory `deploy/api`, with framework `container`. Vercel only gives the Docker build that folder, so `deploy/api/Dockerfile` downloads the backend source from `imranmali/streetproof` `main` and builds the jar.
- **Environment (production):** `STREETPROOF_MODE=demo`, `STREETPROOF_STORE=memory`, `STREETPROOF_SURFACE=local`, `STREETPROOF_SECURE_COOKIE=true`, `MODEL_MODE=live`, `NEBIUS_BASE_URL`, `NEBIUS_MODEL=nvidia/Nemotron-3.5-Super-VL`, `STREETPROOF_DEMO_ORIGIN=https://streetproof.vercel.app`, and `NEBIUS_API_KEY` as a sensitive variable.
- **Link:** the site project's `STREETPROOF_API_ORIGIN=https://streetproof-api.vercel.app` makes `/api/*` and `/health/*` on the site proxy to it. The calls are same-origin, so session cookies work.

**Limit:** the store is in memory. A cold start (after about 5 minutes idle) or a second instance starts with empty demo state, and sessions or reports created earlier disappear. Use a persistent store before relying on it beyond a live demo.

For Google Cloud instead, `SP_PROJECT=<id> bash deploy/cloudrun-deploy.sh` deploys the same profile to Cloud Run. It needs a billing-enabled project; then set `STREETPROOF_API_ORIGIN` to the printed URL.

## How deployments happen

Both Vercel projects (`streetproof` for the site and `streetproof-api` for the backend) are connected to the fork `Ahmed-Sohail2000/streetproof`. A workflow in that fork copies `imranmali/streetproof` `main` into the fork's `main` every 10 minutes, and both projects deploy each change to production. A failed build leaves the previous production deployment in place. To deploy sooner, run "Sync main from imranmali/streetproof" in the fork's Actions tab.

To check a build locally: `node deploy/vercel-build.mjs`, which writes `.vercel/output/`. The build installs the frontend's npm dependencies itself. `.vercelignore` uploads only `deploy/`, `frontend/`, `pitch/`, `eval/` and `vercel.json`; `.env` never leaves the machine.

## After each model run

1. Run the benchmark (`eval/run_eval.py` or `eval/vision/run_vision.py`) and update `eval/MODEL-ADVANTAGE.md`.
2. Merge to `main`. The proof pages update with the next deployment.
