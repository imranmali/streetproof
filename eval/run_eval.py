"""StreetProof benchmark runner (D11/D12).

Runs one method over a case split, grades every case programmatically and
writes results in the hillclimb layout:

    eval/results/<split>/<variant>/results.jsonl   one row per (case, rep)
    eval/results/<split>/<variant>/traces/<id>_rep<k>.json
    eval/results/<split>/<variant>/errors.jsonl    failed attempts (never scored as 0)

Methods
    street-rule  The "no model" baseline: nearest job on the same street, ties by id.
    backend      POSTs each case to the running StreetProof backend, which runs the
                 model with the real tools (endpoint arrives with D05/D11).

Examples
    python eval/run_eval.py --method street-rule --variant baseline --allow-draft
    python eval/run_eval.py --method backend --variant v1 --base-url http://localhost:8080
"""

from __future__ import annotations

import argparse
import json
import math
import random
import sys
import time
import unicodedata
import urllib.error
import urllib.request
from datetime import date, timedelta
from pathlib import Path

ROOT = Path(__file__).resolve().parent
REFERRAL_ACTIONS = {"inspect_completed_work", "check_active_job"}
SEARCH_WINDOW_DAYS = 365

METRICS = [
    {"id": "decision_correct", "label": "Correct", "kind": "binary"},
    {"id": "action_correct", "label": "Action ok", "kind": "binary"},
    {"id": "supported_correct", "label": "Correct+cited", "kind": "binary"},
    {"id": "unsupported_referral", "label": "Bad referral", "kind": "binary", "lower_is_better": True},
]


# ---------------------------------------------------------------- case data

def load_cases(split: str) -> list[dict]:
    path = ROOT / "cases" / f"{split}.jsonl"
    return [json.loads(line) for line in path.read_text(encoding="utf-8").splitlines() if line.strip()]


def normalize_street(s: str | None) -> str:
    if not s:
        return ""
    s = unicodedata.normalize("NFC", s).strip().lower().replace("ß", "ss")
    s = "".join(ch for ch in s if ch not in " -")
    for suffix in ("strasse", "str."):
        if s.endswith(suffix):
            s = s[: -len(suffix)] + "str"
    return s


def haversine_m(a: dict, b: dict) -> float:
    r = 6_371_000
    dlat, dlon = math.radians(b["lat"] - a["lat"]), math.radians(b["lon"] - a["lon"])
    h = (math.sin(dlat / 2) ** 2
         + math.cos(math.radians(a["lat"])) * math.cos(math.radians(b["lat"])) * math.sin(dlon / 2) ** 2)
    return 2 * r * math.asin(math.sqrt(h))


# ---------------------------------------------------------------- methods

def run_street_rule(case: dict) -> dict:
    """Nearest job matching the street name. No model, no evidence, always refers if it finds one."""
    report = case["report"]
    day = date.fromisoformat(report["date"])
    window_start = day - timedelta(days=SEARCH_WINDOW_DAYS)
    street = normalize_street(report["street"])
    candidates = [r for r in case["records"]
                  if normalize_street(r["street"]) == street
                  and date.fromisoformat(r["end"]) >= window_start
                  and date.fromisoformat(r["start"]) <= day]
    pin = report.get("pin")
    key = (lambda r: (haversine_m(pin, r), r["id"])) if pin else (lambda r: (0.0, r["id"]))
    candidates.sort(key=key)
    if not candidates:
        decision = {"action": "manual_review", "jobId": None, "citations": [],
                    "rationale": "No job on this street in the search window."}
    else:
        decision = {"action": "inspect_completed_work", "jobId": candidates[0]["id"], "citations": [],
                    "rationale": "Nearest job on the reported street."}
    trace = [
        {"role": "system", "content": "street-rule baseline (deterministic, no model)"},
        {"role": "user", "content": json.dumps(report, ensure_ascii=False, indent=2)},
        {"role": "tool_call", "name": "find_jobs",
         "content": json.dumps({"street": report["street"], "pin": pin}, ensure_ascii=False, indent=2)},
        {"role": "tool_result", "content": json.dumps([c["id"] for c in candidates])},
        {"role": "assistant", "content": json.dumps(decision, ensure_ascii=False, indent=2)},
    ]
    return {"decision": decision, "model": "none (street rule)", "usage": {"input_tokens": 0, "output_tokens": 0},
            "tool_calls": 1, "trace": trace}


def run_oracle(case: dict) -> dict:
    """Harness check only: answers with the label and a valid citation. Must score ~100%."""
    lab = case["label"]
    job = lab["acceptable_job_ids"][0] if lab["acceptable_job_ids"] else None
    cites = []
    if job:
        r = next(r for r in case["records"] if r["id"] == job)
        cites = [{"recordId": job, "version": r["version"], "field": "permit", "quote": r["permit"]}]
    decision = {"action": lab["action"], "jobId": job, "citations": cites, "rationale": "oracle"}
    return {"decision": decision, "model": "oracle", "usage": {"input_tokens": 0, "output_tokens": 0},
            "tool_calls": 0, "trace": [{"role": "assistant", "content": json.dumps(decision)}]}


def run_constant(case: dict) -> dict:
    """Harness check only: always asks for manual review. Must not score well."""
    decision = {"action": "manual_review", "jobId": None, "citations": [], "rationale": "constant"}
    return {"decision": decision, "model": "constant", "usage": {"input_tokens": 0, "output_tokens": 0},
            "tool_calls": 0, "trace": [{"role": "assistant", "content": json.dumps(decision)}]}


def run_backend(case: dict, base_url: str, timeout_s: float) -> dict:
    """Calls the backend's benchmark endpoint. Contract to implement in D05/D11:

    POST /api/benchmark/investigations  {"report": {...}, "records": [...]}
    200 -> {"decision": {action, jobId, citations[], rationale, clarification},
            "model": "<served model id>", "usage": {"input_tokens", "output_tokens"},
            "toolCalls": n, "trace": [ {role, content, name?} ... ]}
    The endpoint must only be enabled in demo/benchmark mode.
    """
    body = json.dumps({"report": case["report"], "records": case["records"]}).encode("utf-8")
    req = urllib.request.Request(f"{base_url.rstrip('/')}/api/benchmark/investigations", data=body,
                                 headers={"Content-Type": "application/json"}, method="POST")
    with urllib.request.urlopen(req, timeout=timeout_s) as resp:
        out = json.loads(resp.read().decode("utf-8"))
    for field in ("decision", "model", "usage"):
        if field not in out:
            raise ValueError(f"backend response missing '{field}'")
    return {"decision": out["decision"], "model": out["model"], "usage": out["usage"],
            "tool_calls": out.get("toolCalls"), "trace": out.get("trace") or [],
            "run_status": out.get("status", "ok"), "problems": out.get("problems", []),
            "repairs": out.get("repairs", 0), "server_retries": out.get("retries", 0)}


# ---------------------------------------------------------------- grading

def citations_valid(decision: dict, case: dict) -> bool:
    cites = decision.get("citations") or []
    if not cites:
        return False
    records = {r["id"]: r for r in case["records"]}
    for c in cites:
        r = records.get(c.get("recordId"))
        if r is None or c.get("version") != r["version"] or c.get("field") not in ("permit", "crewNote"):
            return False
        source = r.get(c["field"]) or ""
        quote = c.get("quote") or ""
        if not quote or quote not in source:
            return False
    return True


def grade(decision: dict, case: dict) -> dict:
    label = case["label"]
    action, job = decision.get("action"), decision.get("jobId")
    action_ok = action == label["action"]
    job_ok = (job in label["acceptable_job_ids"]) if label["acceptable_job_ids"] else True
    correct = action_ok and job_ok
    needs_evidence = action in REFERRAL_ACTIONS
    supported = correct and (citations_valid(decision, case) if needs_evidence else True)
    unsupported_referral = action == "inspect_completed_work" and not (
        label["referral_justified"] and job in label["acceptable_job_ids"])
    return {"decision_correct": int(correct), "action_correct": int(action_ok),
            "supported_correct": int(supported), "unsupported_referral": int(unsupported_referral)}


# ---------------------------------------------------------------- runner

def wilson(k: int, n: int, z: float = 1.96) -> tuple[float, float]:
    if n == 0:
        return (float("nan"), float("nan"))
    p = k / n
    d = 1 + z * z / n
    c = (p + z * z / (2 * n)) / d
    h = z * math.sqrt(p * (1 - p) / n + z * z / (4 * n * n)) / d
    return (max(0.0, c - h), min(1.0, c + h))


def call_with_retries(fn, attempts: int = 3) -> tuple[dict, int]:
    for i in range(attempts):
        try:
            return fn(), i
        except urllib.error.HTTPError as e:
            if e.code not in (429, 500, 502, 503, 504) or i == attempts - 1:
                raise
        except (urllib.error.URLError, TimeoutError):
            if i == attempts - 1:
                raise
        time.sleep((2 ** i) + random.random())
    raise RuntimeError("unreachable")


def write_state(flow: Path) -> None:
    state = flow / "_state.json"
    if not state.exists():
        state.write_text(json.dumps({"metrics": METRICS, "perf_fields": [
            {"id": "latency_s", "label": "Latency s"}, {"id": "tool_calls", "label": "Tool calls"}]},
            indent=2), encoding="utf-8")


LOCAL_METHODS = {"street-rule": run_street_rule, "oracle": run_oracle, "constant": run_constant}


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--method", choices=["street-rule", "backend", "oracle", "constant"], required=True)
    ap.add_argument("--variant", required=True, help="baseline, v1, v2, ...")
    ap.add_argument("--split", default="holdout", choices=["holdout", "dev"])
    ap.add_argument("--reps", type=int, default=1)
    ap.add_argument("--base-url", default="http://localhost:8080")
    ap.add_argument("--timeout-s", type=float, default=30.0, help="per-case wall-clock ceiling")
    ap.add_argument("--allow-draft", action="store_true", help="score even though labels are not frozen")
    ap.add_argument("--allow-stub", action="store_true", help="accept stub answers (plumbing check only)")
    args = ap.parse_args()

    if not (args.variant == "baseline" or (args.variant.startswith("v") and args.variant[1:].isdigit())):
        ap.error("--variant must be 'baseline' or v<N>")
    cases = load_cases(args.split)
    draft = any(not c["label"].get("frozen") for c in cases)
    if draft and args.split == "holdout" and not args.allow_draft:
        print("Holdout labels are DRAFT. Get them reviewed and frozen, or pass --allow-draft for a dry run.")
        return 2
    if args.method == "backend":
        try:
            urllib.request.urlopen(f"{args.base_url.rstrip('/')}/health/ready", timeout=5).close()
        except Exception as e:
            print(f"Backend not ready at {args.base_url} ({type(e).__name__}). Start it first: ./mvnw spring-boot:run")
            return 2

    flow = ROOT / "results" / args.split
    out = flow / args.variant
    (out / "traces").mkdir(parents=True, exist_ok=True)
    write_state(flow)
    results_path, errors_path = out / "results.jsonl", out / "errors.jsonl"
    done = set()
    if results_path.exists():
        for line in results_path.read_text(encoding="utf-8").splitlines():
            row = json.loads(line)
            done.add((row["prompt_id"], row["rep"]))

    for c in cases:
        for rep in range(args.reps):
            if (c["id"], rep) in done:
                continue
            started = time.perf_counter()
            try:
                if args.method in LOCAL_METHODS:
                    res, retries = LOCAL_METHODS[args.method](c), 0
                else:
                    res, retries = call_with_retries(lambda: run_backend(c, args.base_url, args.timeout_s))
            except Exception as e:  # harness/serving failure: record, never score as 0
                with errors_path.open("a", encoding="utf-8") as f:
                    f.write(json.dumps({"prompt_id": c["id"], "rep": rep, "class": type(e).__name__,
                                        "error": str(e)[:500]}) + "\n")
                continue
            latency = time.perf_counter() - started
            if "stub" in str(res["model"]).lower() and not args.allow_stub:
                print("Backend is in MODEL_MODE=stub; refusing to record stub answers as model results. "
                      "Set MODEL_MODE=live (or pass --allow-stub for a plumbing check).")
                return 2
            run_status = res.get("run_status", "ok")
            g = grade(res["decision"], c)
            if run_status == "degraded":  # provider failure: counts as wrong, stays in the denominator
                g = {k: 0 for k in g}
            trace_rel = f"{args.variant}/traces/{c['id']}_rep{rep}.json"
            (flow / trace_rel).write_text(json.dumps(res["trace"], ensure_ascii=False, indent=2), encoding="utf-8")
            row = {"prompt_id": c["id"], "rep": rep, "prompt": c["report"]["text"], "tags": c["tags"],
                   "status": "ok", "stop_reason": "end_turn", "grade": g,
                   "decision": res["decision"], "model": res["model"], "usage": res["usage"],
                   "latency_s": round(latency, 4), "tool_calls": res["tool_calls"], "retries": retries,
                   "trace": trace_rel, "run_status": run_status,
                   "meta": {"labels_frozen": not draft, "method": args.method,
                            "problems": res.get("problems", []), "repairs": res.get("repairs", 0),
                            "server_retries": res.get("server_retries", 0)}}
            with results_path.open("a", encoding="utf-8") as f:
                f.write(json.dumps(row, ensure_ascii=False) + "\n")

    summarize(results_path, errors_path, draft)
    return 0


def cost_line(rows: list[dict], correct: int) -> str:
    """Cost from eval/rate_card.json ({model: {input_per_mtok, output_per_mtok}} in USD)."""
    card_path = ROOT / "rate_card.json"
    card = json.loads(card_path.read_text(encoding="utf-8")) if card_path.exists() else {}
    total, missing = 0.0, set()
    for r in rows:
        price = card.get(r["model"])
        if r["model"].startswith(("none", "oracle", "constant")):
            continue
        if not price:
            missing.add(r["model"])
            continue
        total += (r["usage"].get("input_tokens", 0) * price["input_per_mtok"]
                  + r["usage"].get("output_tokens", 0) * price["output_per_mtok"]) / 1e6
    if missing:
        return f"cost: unavailable, add {sorted(missing)} to eval/rate_card.json"
    per = f"${total / correct:.4f} per correct decision" if correct else "undefined per correct decision (0 correct)"
    return f"cost: ${total:.4f} total, {per} (failed calls included, retries inside the backend included)"


def summarize(results_path: Path, errors_path: Path, draft: bool) -> None:
    rows = [json.loads(l) for l in results_path.read_text(encoding="utf-8").splitlines()] if results_path.exists() else []
    errors = errors_path.read_text(encoding="utf-8").splitlines() if errors_path.exists() else []
    n = len(rows)
    print(f"{results_path.parent.name}: {n} scored rows, {len(errors)} failed attempts"
          f"{'  [DRAFT LABELS]' if draft else ''}")
    for m in METRICS:
        k = sum(r["grade"][m["id"]] for r in rows)
        lo, hi = wilson(k, n)
        print(f"  {m['label']:<14} {k}/{n}   95% CI {lo:.2f}-{hi:.2f}")
    lat = sorted(r["latency_s"] for r in rows)
    if lat:
        p95 = lat[min(len(lat) - 1, math.ceil(0.95 * len(lat)) - 1)]
        print(f"  latency p50 {lat[len(lat) // 2]:.3f}s  p95 {p95:.3f}s")
    statuses: dict[str, int] = {}
    for r in rows:
        statuses[r.get("run_status", "ok")] = statuses.get(r.get("run_status", "ok"), 0) + 1
    print("  run status: " + ", ".join(f"{k} {v}" for k, v in sorted(statuses.items())))
    tin = sum(r["usage"].get("input_tokens", 0) for r in rows)
    tout = sum(r["usage"].get("output_tokens", 0) for r in rows)
    print(f"  tokens: {tin} in / {tout} out over {n} cases")
    correct = sum(r["grade"]["decision_correct"] for r in rows)
    print("  " + cost_line(rows, correct))
    by_tag: dict[str, list[int]] = {}
    for r in rows:
        by_tag.setdefault(r["tags"][0], []).append(r["grade"]["decision_correct"])
    print("  by category: " + ", ".join(f"{t} {sum(v)}/{len(v)}" for t, v in sorted(by_tag.items())))


if __name__ == "__main__":
    sys.exit(main())
