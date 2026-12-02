"""Runs the three demo scenarios against a running backend and prints each outcome.

    python eval/smoke_backend.py http://localhost:8080
    python eval/smoke_backend.py https://streetproof.vercel.app

Uses the demo session cookie and the backend's own seeded records. Expected:
original -> inspect_completed_work (F-42); temporary note -> check_active_job;
no side of street -> clarify_location. Prints the model, status and latency.
"""

import http.cookiejar
import json
import sys
import time
import urllib.request

base = (sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080").rstrip("/")
origin = base if not base.startswith("http://localhost") else "https://streetproof.vercel.app"
jar = http.cookiejar.CookieJar()
opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))


def call(method, path, body=None, key=None):
    headers = {"Accept": "application/json", "Origin": origin}
    data = None
    if body is not None:
        data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        headers["Content-Type"] = "application/json; charset=utf-8"
    if key:
        headers["Idempotency-Key"] = key
    req = urllib.request.Request(base + path, data=data, method=method, headers=headers)
    try:
        with opener.open(req, timeout=60) as r:
            return r.status, json.loads(r.read() or b"null")
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read() or b"null")


stamp = str(int(time.time()))
print("session:", call("GET", "/api/session"))
scenarios = [
    ("original", None, "The pavement outside number 18 has sunk on the bakery side of the street."),
    ("temporary note", {"surface": "temporary"}, "The pavement outside number 18 has sunk on the bakery side of the street."),
    ("no side given", None, "The pavement has sunk near number 18."),
]
for name, fixture, text in scenarios:
    call("PUT", "/api/demo/fixture", fixture or {"surface": "final"})
    status, report = call("POST", "/api/reports", {"text": text, "street": "Beispielstraße"}, f"r-{name.replace(chr(32), chr(45))}-{stamp}")
    if status >= 300:
        print(name, "report failed", status, report)
        continue
    t = time.perf_counter()
    status, run = call("POST", f"/api/reports/{report['id']}/investigations", {"version": report["version"]}, f"i-{name.replace(chr(32), chr(45))}-{stamp}")
    print(f"{name:15} {status} {run.get('action')!s:24} job={run.get('jobId')} provider={run.get('providerStatus')} "
          f"model={run.get('model')} {time.perf_counter() - t:.1f}s cites={len(run.get('citations') or [])}")
