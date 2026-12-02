# Draft answers for the submission form

Every claim below is backed by code or measurements in this repository. Change the wording, not the numbers.

## Responsible design

> StreetProof proposes and a person decides. The model only drafts a next step: an inspector approves every referral, and a referral is accepted only if it quotes the permit and crew-note text word for word. Anything unsupported, any missing or conflicting record, and any model failure falls back to manual review. Report and record text is treated as data rather than instructions, and the backend strips e-mail addresses and phone numbers from report text before it reaches the model. The demo runs only on fictional records; no resident or partner data is used until a district approves retention, access and processing region.

Evidence: `de/streetproof/Investigator.java` (exact-quote check and manual-review fallback), `Cases.redact`, `docs/backend.md`, and the test cases in `eval/` with an embedded instruction (H20) and a missing note (H17).

## NVIDIA bounty: what Nemotron does and how we get the most from it

> For the photo step of a resident's report, we use Nemotron 3.5 Super VL on Nebius: it decides whether there is surface damage, names the category and boxes where it is. This step has been benchmarked; wiring it into the live report page is next. Prices, sizes and urgency come from deterministic code, never from the model. Nemotron also drives the inspector agent, using `find_jobs` and `get_record` tools to match the report to the right utility works record and quote its evidence. To get the most out of it, we constrain output with a strict JSON schema (guided decoding), keep distance, dates and lookups in deterministic tools, and validate every answer server-side. On 12 real photos × 3 runs, the JSON schema raised fully correct answers from 30/36 to 33/36 and valid output from 33/36 to 36/36, at about $0.0014 per photo and a median of 4.2 s. A no-model street rule gets 3/20 on our held-out investigation cases. The Nemotron investigator run on those cases is still pending.

Evidence: `eval/vision/RESULTS.md`, `eval/MODEL-ADVANTAGE.md`.

**Before submitting:**
1. Have a person check `eval/vision/labels.json` and `eval/cases/CASES.md`.
2. Rerun `python eval/vision/run_vision.py --summary`.
3. Replace "still pending" with the investigator numbers once they exist.
4. If any of Gemini, GPT-6 Luna or Claude Haiku is run, add its row and state the comparison honestly.
