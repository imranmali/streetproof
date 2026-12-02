// Builds the static "model measurement proof" site that Vercel serves.
//
//   node eval/site/build.mjs        -> writes public/
//
// Contents: the benchmark report (one row per case, each linking to its trace),
// the raw results and traces, the case list with labels, and the draft
// model-advantage answer. Only fictional benchmark data is published.
// Node builtins only, so Vercel needs no install step.

import { execFileSync } from "node:child_process";
import { cpSync, existsSync, mkdirSync, readdirSync, rmSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const repo = join(dirname(fileURLToPath(import.meta.url)), "..", "..");
const flow = join(repo, "eval", "results", "holdout");
const out = join(repo, "public");

execFileSync(process.execPath, [join(repo, "eval", "report", "build-report-lite.mjs"), flow], { stdio: "inherit" });

rmSync(out, { recursive: true, force: true });
mkdirSync(out, { recursive: true });
cpSync(join(flow, "report.html"), join(out, "report.html"));

// Variant folders (baseline, v1, v2 ...) with results.jsonl, errors.jsonl and traces.
const variants = readdirSync(flow, { withFileTypes: true })
  .filter((d) => d.isDirectory() && /^(baseline|v\d+)$/.test(d.name))
  .map((d) => d.name);
for (const v of variants) cpSync(join(flow, v), join(out, v), { recursive: true });

for (const [src, dest] of [
  ["eval/MODEL-ADVANTAGE.md", "MODEL-ADVANTAGE.md.txt"],
  ["eval/cases/CASES.md", "CASES.md.txt"],
  ["eval/cases/holdout.jsonl", "holdout.jsonl"],
  ["eval/vision/RESULTS.md", "vision/RESULTS.md.txt"],
  ["eval/vision/results/SUMMARY.md", "vision/SUMMARY.md.txt"],
  ["eval/vision/labels.json", "vision/labels.json"],
  ["eval/vision/photos/sources.json", "vision/photo-sources.json"],
]) {
  if (existsSync(join(repo, src))) cpSync(join(repo, src), join(out, dest));
}

// Vision benchmark: per-model results and annotated photos (first run of each photo).
const visionResults = join(repo, "eval", "vision", "results");
const visionModels = existsSync(visionResults)
  ? readdirSync(visionResults, { withFileTypes: true }).filter((d) => d.isDirectory()).map((d) => d.name)
  : [];
for (const m of visionModels) {
  mkdirSync(join(out, "vision", m, "annotated"), { recursive: true });
  cpSync(join(visionResults, m, "results.jsonl"), join(out, "vision", m, "results.jsonl"));
  for (const f of readdirSync(join(visionResults, m, "annotated")).filter((f) => f.endsWith("_rep0.jpg"))) {
    cpSync(join(visionResults, m, "annotated", f), join(out, "vision", m, "annotated", f));
  }
}

const links = [
  ["report.html", "Benchmark report: score per method and per case, with a link to every trace"],
  ["MODEL-ADVANTAGE.md.txt", "Draft answer: baseline, what was measured, results"],
  ["CASES.md.txt", "All 20 held-out cases with their expected answers"],
  ["holdout.jsonl", "Cases as JSON"],
  ...variants.map((v) => [`${v}/results.jsonl`, `Raw scored results: ${v}`]),
  ["vision/RESULTS.md.txt", "Vision benchmark: Nemotron 3.5 Super VL on 12 real photos (method and results)"],
  ["vision/SUMMARY.md.txt", "Vision benchmark: score table per model"],
  ...visionModels.flatMap((m) => [
    [`vision/${m}/results.jsonl`, `Vision raw results: ${m}`],
    ...["P01", "P04", "P07", "P11"].map((p) => [`vision/${m}/annotated/${p}_rep0.jpg`, `Annotated photo ${p}: ${m} (green = labelled damage, red = model box)`]),
  ]),
];
const items = links.map(([href, text]) => `<li><a href="${href}">${text}</a></li>`).join("\n      ");
writeFileSync(join(out, "index.html"), `<!doctype html>
<html lang="en">
  <head>
    <meta charset="utf-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>StreetProof model measurement</title>
    <style>
      body { font: 16px/1.5 system-ui, sans-serif; max-width: 46rem; margin: 3rem auto; padding: 0 1rem; color: #1b1b1b; }
      a { color: #0b5cad; } li { margin: .4rem 0; } .note { color: #555; font-size: .9rem; }
    </style>
  </head>
  <body>
    <h1>StreetProof model measurement</h1>
    <p>How the open model compares with a no-model rule on 20 held-out, fictional road-damage cases.
       Every number links back to the case and the full exchange that produced it.</p>
    <ul>
      ${items}
    </ul>
    <p class="note">All streets, records and reports are fictional. Labels are marked draft until reviewed.
       Built ${new Date().toISOString().slice(0, 10)} from the repository's eval/ folder.</p>
  </body>
</html>
`);
console.log(`wrote ${out} (${variants.length} variant(s): ${variants.join(", ")})`);
