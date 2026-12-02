"""Checks that the configured Nebius model answers and can call tools.

Reads NEBIUS_BASE_URL, NEBIUS_API_KEY and NEBIUS_MODEL from the environment or
the repository's .env. Makes two small requests; prints status, latency, served
model, token usage and whether a tool call came back. Never prints the key.

    python eval/smoke_model.py
"""

import json
import os
import time
import urllib.error
import urllib.request
from pathlib import Path


def load_env() -> dict:
    values = {}
    env = Path(__file__).resolve().parent.parent / ".env"
    if env.exists():
        for line in env.read_text(encoding="utf-8").splitlines():
            if "=" in line and not line.lstrip().startswith("#"):
                k, v = line.split("=", 1)
                values[k.strip()] = v.strip()
    for k in ("NEBIUS_BASE_URL", "NEBIUS_API_KEY", "NEBIUS_MODEL"):
        if os.environ.get(k):
            values[k] = os.environ[k]
    return values


def call(cfg: dict, body: dict) -> tuple[dict, float]:
    url = cfg["NEBIUS_BASE_URL"].rstrip("/") + "/chat/completions"
    req = urllib.request.Request(url, data=json.dumps(body).encode(), method="POST", headers={
        "Authorization": "Bearer " + cfg["NEBIUS_API_KEY"], "Content-Type": "application/json"})
    t = time.perf_counter()
    with urllib.request.urlopen(req, timeout=90) as r:
        return json.loads(r.read()), time.perf_counter() - t


def main() -> None:
    cfg = load_env()
    missing = [k for k in ("NEBIUS_BASE_URL", "NEBIUS_API_KEY", "NEBIUS_MODEL") if not cfg.get(k)]
    if missing:
        raise SystemExit(f"missing {missing} in environment or .env")

    tests = {
        "plain": {"model": cfg["NEBIUS_MODEL"], "max_tokens": 512, "messages": [
            {"role": "user", "content": "Reply with the single word OK."}]},
        "tool_call": {"model": cfg["NEBIUS_MODEL"], "max_tokens": 1024, "tool_choice": "auto", "messages": [
            {"role": "system", "content": "Use the find_jobs tool to look up works records before answering."},
            {"role": "user", "content": "Pavement sunk outside Lindenhofstraße 18. Which works are nearby?"}],
            "tools": [{"type": "function", "function": {
                "name": "find_jobs", "description": "Find street works records near a location.",
                "parameters": {"type": "object", "properties": {"street": {"type": "string"}},
                               "required": ["street"], "additionalProperties": False}}}]},
    }
    for name, body in tests.items():
        try:
            out, secs = call(cfg, body)
        except urllib.error.HTTPError as e:
            print(f"{name}: HTTP {e.code} {e.read()[:300].decode(errors='replace')}")
            continue
        except Exception as e:
            print(f"{name}: {type(e).__name__}: {e}")
            continue
        msg = out["choices"][0]["message"]
        calls = msg.get("tool_calls") or []
        print(f"{name}: ok in {secs:.2f}s, served model {out.get('model')}, usage {out.get('usage')}, "
              f"finish {out['choices'][0].get('finish_reason')}")
        if calls:
            print(f"  tool call: {calls[0]['function']['name']}({calls[0]['function']['arguments']})")
        else:
            print(f"  text: {(msg.get('content') or '')[:200]!r}")


if __name__ == "__main__":
    main()
