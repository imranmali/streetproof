# Measurable model advantage — submission draft

**Status (2026-12-02):** the no-model baseline has been measured. The Nemotron and comparator runs have **not** been run yet. The backend on `main` (PR #5) already has the Nemotron investigator (`src/main/java/de/streetproof/Investigator.java`), but `run_eval.py --method backend` also needs a benchmark endpoint that feeds each case's own records to it (contract in `run_backend` in `run_eval.py`); that endpoint is not built. Holdout labels are still DRAFT until a human reviewer freezes them. Do not submit model numbers that are not in `results/`.

## What we compare against

| Run | What it is | Status |
| --- | --- | --- |
| **Baseline: no model** | Nearest job on the reported street within a 365-day window, ties broken by job ID. Always refers to the job it finds; manual review only when nothing matches. | Measured below |
| **Open model: Nemotron** (organizer-approved checkpoint on Nebius Token Factory) | Same cases, through the backend with the `find_jobs` / `get_record` tools and the server-side citation check. | Pending benchmark endpoint |
| **Second model** (Claude Sonnet 5.5 if the organizer approves, else another approved model) | Identical prompt, tools and budgets; isolates model choice. | Pending benchmark endpoint, second-model access |

## How it is scored

20 held-out fictional cases, 5 per category: completed work, active work, ambiguous location, missing or conflicting records (`cases/CASES.md`). English and German. Every grade is programmatic, with no LLM judge:

- **Correct**: right action out of four, and the right job when one applies.
- **Correct + cited**: correct, and every quote exists byte-for-byte in the cited record field and version.
- **Bad referral**: the system requested an inspection of completed work when the labels say that is not justified, or named the wrong job. Lower is better.
- Latency per case, tokens and cost per correct decision. Failed calls count in cost and stay in the denominator.

Harness checks: an oracle that answers with the labels scores 20/20; a constant "manual review" answer scores 5/20 with 0 bad referrals.

## Measured: baseline (draft labels)

| Metric | Street rule (no model) |
| --- | --- |
| Correct | **3 / 20** (95% CI 0.05–0.36) |
| Correct + cited | 1 / 20 (the rule produces no evidence) |
| Bad referrals | **17 / 20** |
| By category | completed 2/5, active 0/5, ambiguous 0/5, missing/conflicting 1/5 |
| Latency p50 | < 1 ms |
| Cost | $0 |

Where it fails: it cannot read a crew note, so every active job becomes an inspection request (0/5). It never asks a clarifying question (0/5). It follows the map pin when the pin is on the wrong side of the street (H01, H04, H05). It refers cases where no record covers the address (H19) or the note is missing (H17).

**Caveat to state in the submission:** the set deliberately over-represents the hard cases named in the Berlin districts' responses. It is not a sample of real traffic, so 3/20 shows where the rule breaks, not its real-world accuracy.

## To fill in after the model runs

| Metric | Street rule | Nemotron | Second model |
| --- | --- | --- | --- |
| Correct (of 20) | 3 | _run_ | _run_ |
| Correct + cited | 1 | _run_ | _run_ |
| Bad referrals | 17 | _run_ | _run_ |
| Correct clarifications (of 5) | 0 | _run_ | _run_ |
| Latency p50 / p95 | < 1 ms | _run_ | _run_ |
| Cost per correct decision | $0 | _run_ | _run_ |

A useful target from the implementation plan: more correct cases than the rule with zero bad referrals. Report a loss or tie as measured. Proof to link: `results/holdout/report.html` (regenerate with the lite report builder) and the per-case traces under `results/holdout/<variant>/traces/`.

## Reproduce

```bash
python eval/build_cases.py                      # regenerate cases from build_cases.py
python eval/run_eval.py --method street-rule --variant baseline --allow-draft
python eval/run_eval.py --method backend --variant v1    # Nemotron, after D05 and frozen labels
python eval/show_results.py baseline
```

## Vision step: Nemotron 3.5 Super VL on real photos

Measured on 12 CC-licensed photos × 3 runs (draft labels): **30/36** fully correct with the prompt alone, and **33/36** with a strict JSON schema (guided decoding). With the schema, valid output and box placement were both **36/36**, at **$0.0013 per photo** and a **4.2 s** median. The comparison models (Gemini 3.1 Flash-Lite, GPT-6 Luna, Claude Haiku 5.5) are wired in but not yet run. Details: `eval/vision/RESULTS.md`.
