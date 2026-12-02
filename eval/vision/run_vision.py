"""Vision-model benchmark: same photos, same prompt, same grading for every model.

Measures whether a model detects surface damage, names the right category and
places the damage box on the defect, plus latency, tokens and cost.

    python eval/vision/run_vision.py --model nemotron --reps 3
    python eval/vision/run_vision.py --model gemini-flash-lite
    python eval/vision/run_vision.py --summary

Keys come from the environment or the repository's .env:
    nemotron            NEBIUS_API_KEY          (Nebius Token Factory, OpenAI-compatible)
    gemini-flash-lite   GEMINI_API_KEY          (Gemini OpenAI-compatible endpoint)
    gpt-6-luna          OPENAI_API_KEY
    claude-haiku        ANTHROPIC_API_KEY       (Anthropic SDK: pip install anthropic)

Outputs per model: eval/vision/results/<model>/results.jsonl, errors.jsonl,
annotated/<photo>_rep<k>.jpg (green = labelled defect areas, red = model box).
"""

from __future__ import annotations

import argparse
import base64
import io
import json
import math
import os
import random
import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

from PIL import Image, ImageDraw

HERE = Path(__file__).resolve().parent
REPO = HERE.parent.parent
LONG_SIDE = 1280

MODELS = {
    "nemotron": {"provider": "openai", "id": "nvidia/Nemotron-3.5-Super-VL",
                 "base": "https://api.tokenfactory.nebius.com/v1", "key": "NEBIUS_API_KEY",
                 "label": "Nemotron 3.5 Super VL (Nebius)"},
    "nemotron-structured": {"provider": "openai", "id": "nvidia/Nemotron-3.5-Super-VL",
                            "base": "https://api.tokenfactory.nebius.com/v1", "key": "NEBIUS_API_KEY",
                            "label": "Nemotron 3.5 Super VL + JSON schema (Nebius)", "json_schema": True},
    "gemini-flash-lite": {"provider": "openai", "id": "gemini-3.1-flash-lite",
                          "base": "https://generativelanguage.googleapis.com/v1beta/openai", "key": "GEMINI_API_KEY",
                          "label": "Gemini 3.1 Flash-Lite"},
    "gpt-6-luna": {"provider": "openai", "id": "gpt-6-luna", "base": "https://api.openai.com/v1",
                   "key": "OPENAI_API_KEY", "label": "GPT-6 Luna"},
    "claude-haiku": {"provider": "anthropic", "id": "claude-haiku-5-5", "key": "ANTHROPIC_API_KEY",
                     "label": "Claude Haiku 5.5"},
}
CATEGORIES = {"pothole", "crack", "sidewalk_damage", "other_damage", "none"}
BOX = {"type": "object", "additionalProperties": False, "required": ["x1", "y1", "x2", "y2"],
       "properties": {k: {"type": "integer", "minimum": 0, "maximum": 1000} for k in ("x1", "y1", "x2", "y2")}}
ISSUE_SCHEMA = {"type": "object", "additionalProperties": False,
                "required": ["is_defect", "category", "damageBox", "confidence", "description"],
                "properties": {"is_defect": {"type": "boolean"},
                               "category": {"type": "string", "enum": sorted(CATEGORIES)},
                               "damageBox": {"anyOf": [BOX, {"type": "null"}]},
                               "confidence": {"type": "string", "enum": ["low", "medium", "high"]},
                               "description": {"type": "string"}}}


# ------------------------------------------------------------------ inputs

def load_env() -> dict:
    values = {}
    env = REPO / ".env"
    if env.exists():
        for line in env.read_text(encoding="utf-8").splitlines():
            if "=" in line and not line.lstrip().startswith("#"):
                k, v = line.split("=", 1)
                values[k.strip()] = v.strip()
    values.update({k: v for k, v in os.environ.items() if v})
    return values


def load_photo(path: Path) -> tuple[bytes, Image.Image]:
    """Resize to LONG_SIDE and re-encode once, so every model sees identical bytes."""
    img = Image.open(path).convert("RGB")
    scale = LONG_SIDE / max(img.size)
    if scale < 1:
        img = img.resize((round(img.width * scale), round(img.height * scale)), Image.LANCZOS)
    buf = io.BytesIO()
    img.save(buf, "JPEG", quality=88)
    return buf.getvalue(), img


# ------------------------------------------------------------------ providers

def call_openai_compatible(cfg: dict, key: str, prompt: str, jpeg: bytes, timeout: float) -> dict:
    b64 = base64.b64encode(jpeg).decode()
    body = {"model": cfg["id"], "max_tokens": 4000, "messages": [
        {"role": "system", "content": prompt},
        {"role": "user", "content": [
            {"type": "image_url", "image_url": {"url": "data:image/jpeg;base64," + b64}},
            {"type": "text", "text": "Inspect this photo."}]}]}
    if cfg.get("json_schema"):
        body["response_format"] = {"type": "json_schema", "json_schema": {"name": "issue", "strict": True, "schema": ISSUE_SCHEMA}}
    req = urllib.request.Request(cfg["base"].rstrip("/") + "/chat/completions", data=json.dumps(body).encode(),
                                 method="POST", headers={"Authorization": "Bearer " + key,
                                                         "Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        out = json.loads(r.read())
    choice = out["choices"][0]
    u = out.get("usage") or {}
    details = u.get("completion_tokens_details") or {}
    return {"text": choice["message"].get("content") or "", "stop": choice.get("finish_reason"),
            "served_model": out.get("model", cfg["id"]),
            "usage": {"input_tokens": u.get("prompt_tokens", 0), "output_tokens": u.get("completion_tokens", 0),
                      "reasoning_tokens": details.get("reasoning_tokens") or 0}}


def call_anthropic(cfg: dict, key: str, prompt: str, jpeg: bytes, timeout: float) -> dict:
    import anthropic  # pip install anthropic

    client = anthropic.Anthropic(api_key=key, timeout=timeout, max_retries=0)
    resp = client.messages.create(
        model=cfg["id"], max_tokens=4000, system=prompt,
        messages=[{"role": "user", "content": [
            {"type": "image", "source": {"type": "base64", "media_type": "image/jpeg",
                                         "data": base64.b64encode(jpeg).decode()}},
            {"type": "text", "text": "Inspect this photo."}]}])
    text = "".join(b.text for b in resp.content if b.type == "text")
    return {"text": text, "stop": resp.stop_reason, "served_model": resp.model,
            "usage": {"input_tokens": resp.usage.input_tokens, "output_tokens": resp.usage.output_tokens,
                      "reasoning_tokens": 0}}


def call_model(cfg: dict, key: str, prompt: str, jpeg: bytes, timeout: float) -> tuple[dict, int]:
    """One attempt plus up to two retries on 429/5xx/timeouts, with jittered backoff."""
    fn = call_anthropic if cfg["provider"] == "anthropic" else call_openai_compatible
    for attempt in range(3):
        try:
            return fn(cfg, key, prompt, jpeg, timeout), attempt
        except urllib.error.HTTPError as e:
            if e.code not in (429, 500, 502, 503, 504) or attempt == 2:
                raise RuntimeError(f"HTTP {e.code}: {e.read()[:200].decode(errors='replace')}") from e
        except (urllib.error.URLError, TimeoutError):
            if attempt == 2:
                raise
        time.sleep(2 ** attempt + random.random())
    raise AssertionError("unreachable")


# ------------------------------------------------------------------ grading

def parse_reply(text: str) -> dict | None:
    text = re.sub(r"(?s)<think>.*?</think>", "", text)
    start, end = text.find("{"), text.rfind("}")
    if start < 0 or end < start:
        return None
    try:
        return json.loads(text[start:end + 1])
    except json.JSONDecodeError:
        return None


def as_box(b):
    """Accept the requested object form, or a bare [x1, y1, x2, y2] list (counted separately as a format miss)."""
    if isinstance(b, list) and len(b) == 4:
        return dict(zip(("x1", "y1", "x2", "y2"), b))
    return b


def valid_box(b) -> bool:
    b = as_box(b)
    try:
        return all(0 <= int(b[k]) <= 1000 for k in ("x1", "y1", "x2", "y2")) and b["x2"] > b["x1"] and b["y2"] > b["y1"]
    except (TypeError, KeyError, ValueError):
        return False


def grade(reply: dict | None, label: dict) -> dict:
    if reply is None or not isinstance(reply.get("is_defect"), bool) or reply.get("category") not in CATEGORIES:
        return {"all_correct": 0, "detect_correct": 0, "category_correct": 0, "box_hit": 0, "json_valid": 0,
                "exact_format": 0}
    detect = reply["is_defect"] == label["is_defect"]
    category = reply["category"] in label["categories"]
    raw_box = reply.get("damageBox")
    exact = raw_box is None or isinstance(raw_box, dict)
    box = as_box(raw_box)
    if label["is_defect"]:
        hit = False
        if valid_box(box):
            cx, cy = (box["x1"] + box["x2"]) / 2, (box["y1"] + box["y2"]) / 2
            hit = any(r[0] <= cx <= r[2] and r[1] <= cy <= r[3] for r in label["regions"])
    else:
        hit = box is None
    return {"all_correct": int(detect and category and hit), "detect_correct": int(detect),
            "category_correct": int(category), "box_hit": int(hit), "json_valid": 1, "exact_format": int(exact)}


def annotate(img: Image.Image, label: dict, reply: dict | None, path: Path) -> None:
    im = img.copy()
    d = ImageDraw.Draw(im)
    sx, sy = im.width / 1000, im.height / 1000
    for r in label["regions"]:
        d.rectangle([r[0] * sx, r[1] * sy, r[2] * sx, r[3] * sy], outline=(0, 200, 0), width=4)
    box = as_box((reply or {}).get("damageBox"))
    if valid_box(box):
        d.rectangle([box["x1"] * sx, box["y1"] * sy, box["x2"] * sx, box["y2"] * sy], outline=(230, 0, 0), width=5)
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path, "JPEG", quality=80)


# ------------------------------------------------------------------ run + summary

def run(model: str, reps: int, timeout: float) -> int:
    cfg = MODELS[model]
    key = load_env().get(cfg["key"], "")
    if not key:
        print(f"{model}: set {cfg['key']} in .env or the environment first")
        return 2
    prompt = (HERE / "prompt.txt").read_text(encoding="utf-8")
    labels = json.loads((HERE / "labels.json").read_text(encoding="utf-8"))["photos"]
    out = HERE / "results" / model
    out.mkdir(parents=True, exist_ok=True)
    results, errors = out / "results.jsonl", out / "errors.jsonl"
    done = set()
    if results.exists():
        for line in results.read_text(encoding="utf-8").splitlines():
            row = json.loads(line)
            done.add((row["photo"], row["rep"]))

    for pid, label in labels.items():
        jpeg, img = load_photo(HERE / "photos" / f"{pid}.jpg")
        for rep in range(reps):
            if (pid, rep) in done:
                continue
            t = time.perf_counter()
            try:
                res, retries = call_model(cfg, key, prompt, jpeg, timeout)
            except Exception as e:
                with errors.open("a", encoding="utf-8") as f:
                    f.write(json.dumps({"photo": pid, "rep": rep, "class": type(e).__name__, "error": str(e)[:300]}) + "\n")
                print(f"  {pid} rep{rep}: ERROR {type(e).__name__}")
                continue
            latency = time.perf_counter() - t
            reply = parse_reply(res["text"])
            g = grade(reply, label)
            annotate(img, label, reply, out / "annotated" / f"{pid}_rep{rep}.jpg")
            row = {"photo": pid, "rep": rep, "model": res["served_model"], "grade": g, "reply": reply,
                   "raw_text": res["text"][-2000:], "stop": res["stop"], "usage": res["usage"],
                   "latency_s": round(latency, 3), "retries": retries, "image_bytes": len(jpeg)}
            with results.open("a", encoding="utf-8") as f:
                f.write(json.dumps(row, ensure_ascii=False) + "\n")
            print(f"  {pid} rep{rep}: {latency:5.1f}s  {g}  -> {(reply or {}).get('category')}")
    return 0


def wilson(k: int, n: int, z: float = 1.96) -> str:
    if n == 0:
        return "n/a"
    p, d = k / n, 1 + z * z / n
    c, h = (p + z * z / (2 * n)) / d, z * math.sqrt(p * (1 - p) / n + z * z / (4 * n * n)) / d
    return f"{max(0, c - h):.2f}-{min(1, c + h):.2f}"


def summary() -> None:
    card = json.loads((HERE / "rate_card.json").read_text(encoding="utf-8"))
    lines = ["| Model | All correct | Detect | Category | Box on defect | Valid JSON | Exact format | Latency p50 / p95 | "
             "Tokens in / out per photo | Cost per photo | Cost per correct | Errors |",
             "| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |"]
    for model, cfg in MODELS.items():
        path = HERE / "results" / model / "results.jsonl"
        errs = HERE / "results" / model / "errors.jsonl"
        n_err = len(errs.read_text(encoding="utf-8").splitlines()) if errs.exists() else 0
        if not path.exists():
            lines.append(f"| {cfg['label']} | not run | | | | | | | | | | |")
            continue
        labels = json.loads((HERE / "labels.json").read_text(encoding="utf-8"))["photos"]
        rows = [json.loads(l) for l in path.read_text(encoding="utf-8").splitlines()]
        for r in rows:  # always grade against the current labels
            r["grade"] = grade(r["reply"], labels[r["photo"]])
        n = len(rows)
        s = {k: sum(r["grade"][k] for r in rows) for k in rows[0]["grade"]}
        lat = sorted(r["latency_s"] for r in rows)
        p50, p95 = lat[n // 2], lat[min(n - 1, math.ceil(0.95 * n) - 1)]
        tin = sum(r["usage"]["input_tokens"] for r in rows) / n
        tout = sum(r["usage"]["output_tokens"] for r in rows) / n
        price = card.get(cfg["id"])
        if price:
            per_photo = (tin * price["input_per_mtok"] + tout * price["output_per_mtok"]) / 1e6
            cost = f"${per_photo:.5f}"
            per_correct = f"${per_photo * n / s['all_correct']:.5f}" if s["all_correct"] else "undefined"
        else:
            cost = per_correct = "no price"
        lines.append(f"| {cfg['label']} | {s['all_correct']}/{n} ({wilson(s['all_correct'], n)}) | {s['detect_correct']}/{n} | "
                     f"{s['category_correct']}/{n} | {s['box_hit']}/{n} | {s['json_valid']}/{n} | {s['exact_format']}/{n} | {p50:.1f}s / {p95:.1f}s | "
                     f"{tin:.0f} / {tout:.0f} | {cost} | {per_correct} | {n_err} |")
    table = "\n".join(lines)
    (HERE / "results" / "SUMMARY.md").parent.mkdir(exist_ok=True)
    (HERE / "results" / "SUMMARY.md").write_text(table + "\n", encoding="utf-8")
    print(table)


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--model", choices=sorted(MODELS))
    ap.add_argument("--reps", type=int, default=1)
    ap.add_argument("--timeout-s", type=float, default=120)
    ap.add_argument("--summary", action="store_true")
    args = ap.parse_args()
    if args.model:
        rc = run(args.model, args.reps, args.timeout_s)
        if rc:
            return rc
    summary()
    return 0


if __name__ == "__main__":
    sys.exit(main())
