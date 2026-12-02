# Vision model measurement: photo → defect, category, location

**Measured 2026-12-02.** Labels are a DRAFT by Claude: a person still has to check `labels.json`. Scores are recomputed from `labels.json` every time `--summary` runs, so fixing a label updates the table without calling any model again.

## Setup

- **Photos:** 12 real photos from Wikimedia Commons (10 with surface damage, 2 without), all CC-licensed. Authors and licences are in `photos/sources.json`. They are resized to a 1280 px long side, and every model receives the same bytes.
- **Same request for every model:** system prompt `prompt.txt`, one image and the text "Inspect this photo."; up to 4,000 output tokens.
- **Grading (programmatic, no LLM judge):**
  - *Detect*: is there damage or not.
  - *Category*: one of five, and some photos accept two.
  - *Box on defect*: the centre of the model's box falls inside a labelled damage area; on clean photos, no box.
  - *Valid JSON*: the reply parses with the required fields.
  - *Exact format*: the box is the requested object rather than a bare list.
  - *All correct*: detect, category and box all right.
- **Repetitions:** 3 runs per photo, so 36 attempts per model. The 95% Wilson interval is shown in brackets.
- **Cost:** tokens × list price from `rate_card.json`. Reasoning tokens are billed as output.

## Results

| Model | All correct | Detect | Category | Box on defect | Valid JSON | Exact format | Latency p50 / p95 | Tokens in / out per photo | Cost per photo | Cost per correct |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Nemotron 3.5 Super VL (Nebius) | 30/36 (0.68–0.92) | 33/36 | 30/36 | 33/36 | 33/36 | 30/36 | 3.5 s / 9.0 s | 1330 / 1126 | $0.00141 | $0.00170 |
| **Nemotron 3.5 Super VL + JSON schema** | **33/36 (0.78–0.97)** | **36/36** | 33/36 | **36/36** | **36/36** | **36/36** | 4.2 s / 8.5 s | 1330 / 1012 | $0.00131 | **$0.00143** |
| Gemini 3.1 Flash-Lite | not run: the Google key in this environment is invalid | | | | | | | | | |
| GPT-6 Luna | not run: no OpenAI key | | | | | | | | | |
| Claude Haiku 5.5 | not run: no Anthropic API key | | | | | | | | | |

**What changed between the two Nemotron rows:** only `response_format` with a strict JSON schema (guided decoding on Nebius).
- Without the schema, 3 of 36 replies were invalid JSON (an unquoted `description` string), and 3 returned the box as a list instead of the requested object.
- With the schema, both problems went to 0 out of 36, and the model spent about 10% fewer output tokens.

**Remaining misses:** all three are P08, an asphalt heave in a car park. Nemotron called it a `pothole` on every run, while the draft label says `other_damage` or `crack`. The label is debatable, so a reviewer should decide it before the score is final.

**Reasoning cost:** about 90% of output tokens are reasoning, roughly 1,000 per photo, with one outlier of 3,600. That reasoning is why the p95 latency is about 9 s.

## Limits

- 12 photos is a small sample. The intervals are wide, so read these numbers as showing the model works, not as a precise accuracy.
- The prompt is this repository's own. The external brief's Appendix A prompt was not provided.
- "Box on defect" is lenient: a very large box whose centre lands on the damage still counts. Box tightness is not scored.
- List prices come from third-party listings (see `rate_card.json`). Confirm them in each provider's console.
- Nothing here measures the text investigator (report → works record). That benchmark is in `eval/run_eval.py`.

## Run the other three models

Add each provider's key to `.env`, then run each model:

```bash
python eval/vision/run_vision.py --model gemini-flash-lite --reps 3   # GEMINI_API_KEY
python eval/vision/run_vision.py --model gpt-6-luna --reps 3          # OPENAI_API_KEY
pip install anthropic && python eval/vision/run_vision.py --model claude-haiku --reps 3   # ANTHROPIC_API_KEY
python eval/vision/run_vision.py --summary
```

Annotated images for the first run of each photo are in `results/<model>/annotated/`: green marks the labelled damage, red marks the model's box.
