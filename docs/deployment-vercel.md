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

Vercel can't run the Spring Boot backend, which needs Firestore and Secret Manager. Deploy it to Cloud Run with the [deployment runbook](deployment.md), then:

1. In the Vercel project, set `STREETPROOF_API_ORIGIN` to the backend's https origin, for example `https://streetproof-demo-xxxxx.europe-west3.run.app`. Use no path and no trailing slash.
2. Redeploy.

API calls then go same-origin through Vercel, so the backend's session cookies keep working. Without the variable, `/api/*` returns a 503 JSON `backend_unavailable` and the app shows its error state.

The backend has to accept unauthenticated requests from Vercel's proxy. The runbook's private service (`--no-allow-unauthenticated`) won't answer them, so only make the demo backend public if it holds synthetic data alone.

## How deployments happen

Vercel is connected to the fork `Ahmed-Sohail2000/streetproof`. A workflow in that fork copies `imranmali/streetproof` `main` into the fork's `main` every 10 minutes, and Vercel deploys each change to production. To deploy sooner, run "Sync main from imranmali/streetproof" in the fork's Actions tab.

To check a build locally: `node deploy/vercel-build.mjs`, which writes `.vercel/output/`. The build installs the frontend's npm dependencies itself. `.vercelignore` uploads only `deploy/`, `frontend/`, `pitch/`, `eval/` and `vercel.json`; `.env` never leaves the machine.

## After each model run

1. Run the benchmark (`eval/run_eval.py` or `eval/vision/run_vision.py`) and update `eval/MODEL-ADVANTAGE.md`.
2. Merge to `main`. The proof pages update with the next deployment.
