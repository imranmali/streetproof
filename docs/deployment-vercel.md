# Publish the model measurement on Vercel

Vercel hosts the **proof site** for the model measurement: a static page with the benchmark report, every case and the trace behind every score. Use its URL as the "link to proof" in the hackathon submission.

The Java backend is **not** deployed to Vercel. Vercel's functions don't run a long-lived Spring Boot service, and the backend needs Firestore and Secret Manager. It stays on Cloud Run, as described in the [deployment runbook](deployment.md).

## What gets published

`node eval/site/build.mjs` writes `public/`:

| Path | Content |
| --- | --- |
| `/` | Index page with links |
| `/report` | Benchmark report: score per method and per case, each row linking to its trace |
| `/baseline/…`, `/v1/…` | Raw `results.jsonl` and `traces/` per method |
| `/CASES.md.txt`, `/holdout.jsonl` | The 20 held-out cases and labels |
| `/MODEL-ADVANTAGE.md.txt` | The draft submission answer |

Only fictional benchmark data is published, and no keys or `.env` values. Pages send `X-Robots-Tag: noindex`, so search engines don't list them, but anyone with the URL can open them. Don't add partner or resident data to `eval/` while this deployment is in use.

## Deploy

Vercel builds with the repository's `vercel.json`: no install step, build command `node eval/site/build.mjs`, output `public/`. A local build first shows exactly what will go out:

```bash
node eval/site/build.mjs          # then open public/index.html
npx vercel login                  # once per machine
npx vercel                        # preview deployment, prints a URL
npx vercel --prod                 # production URL for the submission
```

Alternatively, import the GitHub repository in the Vercel dashboard. That needs access to `imranmali/streetproof`, and Vercel then redeploys on every push.

## After each model run

1. Run the benchmark, for example `python eval/run_eval.py --method backend --variant v1` for Nemotron.
2. Update `eval/MODEL-ADVANTAGE.md` with the measured numbers.
3. Commit, then run `npx vercel --prod` again, or push if the repository is connected. The report picks up every `baseline` and `v<N>` folder automatically.
