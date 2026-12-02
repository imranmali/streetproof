// Vercel build: one site with the app, the pitch and the model-measurement proof.
//
//   /             React app (frontend/), single-page fallback
//   /pitch/       five-minute pitch (pitch/index.html)
//   /preview      static browser demo (frontend/preview.html), works without a backend
//   /proof/       model-measurement proof site (eval/)
//   /api/*, /health/*   proxied to the Java backend at STREETPROOF_API_ORIGIN
//
// The Java backend cannot run on Vercel. Set STREETPROOF_API_ORIGIN in the Vercel
// project (for example the Cloud Run URL from docs/deployment.md) and redeploy;
// without it, API calls get a clear 503 and the app shows its error state.
//
// Uses the Build Output API (https://vercel.com/docs/build-output-api/v3) so the
// proxy target can come from an environment variable.

import { execSync } from "node:child_process";
import { cpSync, existsSync, mkdirSync, rmSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const repo = join(dirname(fileURLToPath(import.meta.url)), "..");
const output = join(repo, ".vercel", "output");
const site = join(output, "static");
const run = (cmd, cwd = repo) => execSync(cmd, { cwd, stdio: "inherit" });

rmSync(output, { recursive: true, force: true });
mkdirSync(site, { recursive: true });

// 1. React app
const frontend = join(repo, "frontend");
run(existsSync(join(frontend, "package-lock.json")) ? "npm ci" : "npm install --no-audit --no-fund", frontend);
run("npm run build", frontend);
cpSync(join(frontend, "dist"), site, { recursive: true });
if (existsSync(join(frontend, "preview.html"))) cpSync(join(frontend, "preview.html"), join(site, "preview.html"));

// 2. Pitch
if (existsSync(join(repo, "pitch"))) cpSync(join(repo, "pitch"), join(site, "pitch"), { recursive: true });

// 3. Model-measurement proof site (writes public/)
run("node eval/site/build.mjs");
cpSync(join(repo, "public"), join(site, "proof"), { recursive: true });

// 4. Routing
const origin = (process.env.STREETPROOF_API_ORIGIN || "").replace(/\/+$/, "");
if (origin && !/^https:\/\/[^/]+$/.test(origin)) {
  throw new Error("STREETPROOF_API_ORIGIN must be an https origin without a path, e.g. https://api.example.run.app");
}
writeFileSync(join(site, "backend-unavailable.json"),
  JSON.stringify({ code: "backend_unavailable", message: "The demo backend is not connected to this deployment." }));

const oldProofPaths = ["report", "MODEL-ADVANTAGE.md.txt", "CASES.md.txt", "holdout.jsonl"];
const routes = [
  // Links shared before the app moved to the root keep working.
  ...oldProofPaths.map((p) => ({ src: `^/${p.replace(/\./g, "\\.")}$`, status: 308, headers: { Location: `/proof/${p}` } })),
  { src: "^/(baseline|v\\d+|vision)/(.*)$", status: 308, headers: { Location: "/proof/$1/$2" } },
  { src: "^/proof$", status: 308, headers: { Location: "/proof/" } },
  { src: "^/pitch$", status: 308, headers: { Location: "/pitch/" } },
  origin
    ? { src: "^/(api|health)/(.*)$", dest: `${origin}/$1/$2` }
    : { src: "^/(api|health)/(.*)$", dest: "/backend-unavailable.json", status: 503,
        headers: { "Content-Type": "application/json", "Cache-Control": "no-store" } },
  { src: "/(.*)", headers: { "X-Content-Type-Options": "nosniff", "X-Robots-Tag": "noindex" }, continue: true },
  { handle: "filesystem" },
  { src: "^/proof/$", dest: "/proof/index.html" },
  { src: "^/pitch/$", dest: "/pitch/index.html" },
  { src: "^/preview$", dest: "/preview.html" },
  { src: "^/proof/report$", dest: "/proof/report.html" },
  { src: "^/(?!proof/|pitch/).*", dest: "/index.html" },
];
writeFileSync(join(output, "config.json"), JSON.stringify({ version: 3, routes }, null, 2));
console.log(`Vercel output ready. Backend proxy: ${origin || "not configured (API returns 503)"}`);
