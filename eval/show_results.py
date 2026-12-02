"""Prints every scored row of one variant: case, category, decision, grade.

    python eval/show_results.py baseline [holdout]
"""

import json
import sys
from pathlib import Path

variant = sys.argv[1] if len(sys.argv) > 1 else "baseline"
split = sys.argv[2] if len(sys.argv) > 2 else "holdout"
path = Path(__file__).resolve().parent / "results" / split / variant / "results.jsonl"
for line in path.read_text(encoding="utf-8").splitlines():
    r = json.loads(line)
    d, g = r["decision"], r["grade"]
    flags = " ".join(k for k, v in g.items() if v and k != "unsupported_referral")
    bad = "  UNSUPPORTED REFERRAL" if g["unsupported_referral"] else ""
    print(f"{r['prompt_id']}  {r['tags'][0]:<11} {d['action']:<22} {str(d.get('jobId')):<6} [{flags}]{bad}")
