<!--
REFERENCE ONLY. NOT A SOURCE OF TRUTH.
Agents and contributors: do not implement from this file, change code to match it, or treat its
contracts, endpoints, stack, prices or model choices as decided for StreetProof. The sources of
truth are, in order: the code on main, openspec/ (accepted changes and specs), docs/backend.md,
docs/implementation-plan.md, and eval/ for model measurement. Where this brief disagrees with them,
they win. Use this brief only for ideas, and propose any idea you take from it as an OpenSpec change.
-->

# Reference: photo-to-report agent brief (external, not adopted)

> **Status: reference only, not a source of truth.** This brief describes a *different* product
> (a citizen photo-to-report app with AR measurement, a TypeScript backend and an iOS client). It
> was added on 2026-12-02 for inspiration while implementing and measuring StreetProof's model.
> Nothing in it is a StreetProof requirement. The text below is kept as received and is
> **incomplete**: it ends partway through section 6E, and Appendices A and B (the vision system
> prompt and the JSON schema) and the referenced files (`prompt.ts`, `schema.ts`, `analyze.ts`,
> `estimate.ts`) were not provided. Do not reconstruct them from memory.

## How it relates to StreetProof

| Topic | This brief | StreetProof today (authoritative) |
| --- | --- | --- |
| User | Citizen with a phone | Municipal road inspector; residents use existing channels |
| Model job | Vision: classify and locate a defect in a photo | Text + tools: match a report to works records and cite evidence |
| Decision rule | "The model observes, code decides"; model never outputs a price | Same principle: deterministic tools, server-side validation, human approval |
| Stack | TypeScript (Hono/Express), SQLite, iOS ARKit | Java 21 Spring Boot, Firestore, web frontend (see `docs/backend.md`) |
| Model | Nemotron 3.5 Super VL, unconfirmed; Gemini fallback | Organizer-approved Nemotron on Nebius; measured in `eval/` |
| Cost estimates | Price table in code | Petition repair estimates in the main backend (`Estimates.java`) |

Ideas that may be worth proposing as OpenSpec changes, after measurement: reporting every number
as a range with confidence and source; preferring "unknown" over a guess; a vision check (photo →
damage box) as a separate, separately benchmarked capability. Each would need its own cases in
`eval/` before any claim about model quality.

---

## Brief as received

Agent Brief: Photo-to-Report App for City Defects (Hackathon MVP)
You are one of several agents building a hackathon MVP. Read this whole file before you start. Your own work package is in section 6. Shared contracts (section 5) are fixed: do not change them without telling the other agents.

### 1. Product in one sentence
A citizen points the phone at a defect in public space (pothole, broken sidewalk slab, trip edge …), takes one photo, optionally adds a short text, and the app produces a finished report: category, description, measured size like a tape-measure app, estimated repair cost, repair time and urgency, plus location, ready to send to the city.

### 2. Ground rules
Hackathon MVP. Working demo over completeness. No authentication, no security hardening, no rate limits, no privacy blurring, no analytics, no translations.
Everything in English: code, comments, identifiers, UI copy, generated report text.
The model observes, code decides. The vision model only classifies and locates. Sizes come from AR measurement where possible; cost, time and urgency come from deterministic code with a price table. The model never outputs a price.
Use the system prompt in Appendix A for every vision API request. Send it verbatim as the system message of each request to the vision model. Do not shorten or paraphrase it, and do not move it into the user message. The user message carries only the photo and the citizen text (exact format in Appendix A).
Prefer "unknown" over a guess. Every number is shown as a range with a confidence level and its source (AR, reference object, model guess).
Keep it small. If something is not in this brief, leave it out and note it in your hand-back.

### 3. Reference files (in this folder)
These are reference implementations. They type-check and their unit tests pass, but they have not been run against a real model or a real photo.

| File | Content |
| --- | --- |
| prompt.ts | Vision system prompt (section 7 explains it, full text in Appendix A) |
| schema.ts | Zod schema of the model's JSON reply (= contract C2, full text in Appendix B) |
| analyze.ts | One call to any OpenAI-compatible chat API + tolerant JSON parsing |
| estimate.ts | Cost / work hours / urgency from the observations; price table with sources |
| estimate.test.ts | Unit tests (npx tsx --test estimate.test.ts) |

Known gap: estimate.ts does not yet accept an AR measurement. Work package B adds it (see 6B).

*(Not provided with this copy: none of these files are in this repository.)*

### 4. Size measurement (core feature)
Size must work like a tape-measure app, not only as a guess from the photo. Four sources, used in this priority order. The result always records which one was used.

| Priority | Source | How | Expected quality |
| --- | --- | --- | --- |
| 1 | ar_auto | AR session runs while the camera is open. On shutter, the app keeps the AR frame (image, camera pose, intrinsics, detected ground plane, LiDAR depth if available). After the model returns damageBox, the app raycasts the box corners from the captured image onto the ground plane and gets real-world length and width. With LiDAR it also measures hole depth. Fully automatic. | best |
| 2 | ar_manual | Like a tape-measure app: the user taps start and end point on the live AR view, once for length and once for width; the app draws the line with a cm label. Used when auto fails or the user wants to correct it. | good |
| 3 | reference | No AR (photo from the gallery, unsupported device): the model's reference box (sidewalk slab, drain grate, shoe …) gives the scale. Already implemented in estimate.ts. | medium |
| 4 | model_guess | The model's own cm estimate. | low |

#### 4.1 Platform decision
Primary: native iOS (Swift, SwiftUI, ARKit + RealityKit). iPhone Pro models with LiDAR also give hole depth; other iPhones still get length and width via plane detection.
Not web on iPhone: iOS Safari does not support WebXR AR / hit-test (caniuse shows "not supported" through 26.5), so a browser app cannot measure on iPhones.
Alternative if the team only has Android phones: native Android (Kotlin, ARCore). Same steps: Frame.hitTest / raycast against detected planes; ARCore Depth API (Raw Depth is the recommended mode for measurement, works without a ToF sensor, better with one) for hole depth.

#### 4.2 ar_auto step by step (iOS)
Run ARWorldTrackingConfiguration with planeDetection = [.horizontal]. If ARWorldTrackingConfiguration.supportsFrameSemantics(.sceneDepth) is true, enable .sceneDepth.
Show a hint until a horizontal plane is found ("Move the phone slowly over the ground"). Shutter stays enabled anyway (fallback to priority 3).
On shutter: keep the current ARFrame. Convert frame.capturedImage to a JPEG (this exact image is sent to the server, oriented as captured; do not crop it). Store frame.camera.transform, frame.camera.intrinsics, image size, and frame.sceneDepth if present. Also store the device GPS location.
When the server reply contains damageBox (0–1000 relative to the sent image): for each corner and the midpoints of each side, convert to normalized image coordinates (x/1000, y/1000) and call frame.raycastQuery(from:allowing: .estimatedPlane, alignment: .horizontal) (point in normalized captured-image space), then session.raycast(_:). Use the stored frame, not a newer one.
Length = distance between the midpoints of the two short sides; width = distance between the midpoints of the two long sides (3D world distance, in cm). If fewer than 2 of 4 midpoints hit a plane, fall back to priority 2/3.
Depth with LiDAR: inside the box, take the depth map values; the ground plane distance along each pixel ray gives the expected surface; hole depth = 90th percentile of (measured depth − expected surface depth), in cm, ignoring low-confidence pixels. Without LiDAR: depth stays whatever the model says (usually unknown).
Send the measurement to the server (PATCH /api/reports/:id/measurement, contract C3) and show it on the result screen.
Note on image orientation: capturedImage is in sensor orientation (landscape). Whatever orientation you send to the model, map the returned box back into the same normalized space before raycasting. Test this first (6A acceptance).

#### 4.3 ar_manual
A measurement screen on the live AR view: tap = raycast from screen point (ARView.raycast(from:allowing:alignment:)), place a dot; second tap places the end point and shows a line with the length in cm. Two lines: length, then width. Optional third: depth (hold the phone over the hole, LiDAR only). "Done" sends contract C3 with source: "ar_manual".

#### 4.4 Accuracy target (to verify, not a known fact)
Target for the demo: length and width within ±15 % of a real tape measure for holes ≥ 20 cm, photographed from 0.5–1.5 m at an angle from above. Package E measures this on at least 5 real defects.

### 5. Shared contracts

**C1 POST /api/reports (multipart/form-data)**
Fields: photo (JPEG, long side ≤ 2048 px), text (optional, ≤ 500 chars), lat, lng, capturedAt (ISO), imageWidth, imageHeight, arAvailable ("true"/"false").

Response 201:

```json
{
  "id": "rep_01J…",
  "issue": { "...": "the model reply, contract C2" },
  "estimate": { "...": "contract C4" },
  "duplicateOf": null,
  "createdAt": "2026-12-02T10:15:00Z"
}
```

duplicateOf is the id of an existing report with the same category within 15 m, else null. A duplicate is still stored and increases confirmations of the original.

**C2 Model reply**
Exactly issueSchema in schema.ts. Boxes are {x1, y1, x2, y2}, integers 0–1000, x from the left, y from the top, relative to the image that was sent.

**C3 PATCH /api/reports/:id/measurement**

```json
{ "source": "ar_auto", "lengthCm": 84.2, "widthCm": 47.9, "depthCm": 4.1 }
```

source ∈ ar_auto | ar_manual. depthCm optional (LiDAR or manual only). Response: the updated report (same shape as C1), with the estimate recomputed.

**C4 Estimate**
Shape of Estimate in estimate.ts, with size.method extended to ar_auto | ar_manual | reference | model_guess and a new field:

```json
"breakdown": [
  { "label": "Site setup and traffic safety", "eur": { "min": 100, "max": 250 } },
  { "label": "Hot asphalt, 0.9–1.8 m² at 80–100 €/m²", "eur": { "min": 70, "max": 180 } }
]
```

The breakdown is shown in the app under "How was this calculated?".

**C5 GET /api/reports**
List for the map: [{ id, lat, lng, category, title, hazard, costEur, confirmations, createdAt, photoUrl }]. GET /api/reports/:id returns the full report.

### 6. Work packages
Each package can start immediately against the contracts. Use mock data until the other side exists.

**6A — iOS app (camera, AR measurement, result)**
Screens: Camera (AR, shutter, optional text field) → Analysing (steps: "Uploading", "Recognising the defect", "Measuring", "Estimating cost") → Result → Map (list is fine if time is short).
Implement section 4.2 and 4.3. Location via CoreLocation, one fix at shutter time.
Result screen: the photo with damageBox (and the reference box if used) drawn on it; size with source badge ("Measured with AR" / "Estimated from a sidewalk slab" / "Rough estimate"); cost range; work hours; urgency; confidence; notes; "How was this calculated?" (breakdown); button "Send to city" opens a pre-filled e-mail (mailto:) with title, description, size, location link and photo attached via the share sheet.
Acceptance: (1) a box drawn by hand into a test photo lands on the right spot after the orientation mapping; (2) ar_auto measures a sheet of A4 paper on the floor (29.7 × 21 cm) within ±15 %; (3) full flow works on a real device against the real backend.

**6B — Backend + estimate**
Small TypeScript server (Hono or Express) with the endpoints C1, C3, C5. Store reports in SQLite (or a JSON file) and photos on disk. Serve photos statically.
POST /api/reports: call analyzePhoto (from analyze.ts), run estimate, check duplicates (haversine distance ≤ 15 m and same category), store, return.
System prompt: every vision request must send the prompt from Appendix A (VISION_SYSTEM_PROMPT in prompt.ts) unchanged as its system message. analyze.ts already does this. If you write your own request code, build it exactly like the example request in Appendix A (temperature 0.1, max_tokens ≥ 1200).
Extend estimate.ts: optional measured input { source, lengthCm, widthCm, depthCm? }. It overrides the photo-based size with a spread of ±10 % (ar_auto, ar_manual; assumption, adjust after 6E). If depthCm is present, map it to under_2cm / 2_to_5cm / over_5cm and use it instead of the model's depth for hazard and repair method. Add breakdown (C4). Add unit tests for both.
Model config through env: VISION_BASE_URL, VISION_MODEL, VISION_API_KEY.
Acceptance: npx tsx --test green; a curl with a test photo returns a full C1 response; C3 recomputes the estimate.

**6C — Vision model check (do this first, it decides the model)**
Target model: NVIDIA Nemotron 3.5 Super VL (120B total / 12B active, image + video + text input). Still unconfirmed: hosted OpenAI-compatible endpoint, exact model id, whether it returns usable bounding boxes. Find out from build.nvidia.com and the Hugging Face model card.
Test with exactly the production request: system prompt from Appendix A as the system message, unchanged. Results with a different prompt do not count.
Run analyzePhoto on 5–10 test photos (6E). For each, draw the returned damageBox and reference box onto the photo and save the images.
Decide: if boxes are on target in most photos, keep Nemotron. If not, switch to Google Gemini Flash-Lite (bounding boxes known to work) through its OpenAI-compatible endpoint; only the env variables change.
If the model puts reasoning before the JSON or uses markdown fences, parseIssue already strips them. If replies are cut off, raise max_tokens.
Hand back: chosen model, base URL, model id, the annotated photos, and any prompt change you made.

**6D — Web map (optional, only if a 4th agent is free)**
One static page: map (Leaflet + OpenStreetMap tiles) with markers coloured by hazard from GET /api/reports; click → photo with boxes, size, cost, urgency, confirmations. This is the "city view" in the demo.

**6E — Test data and accuracy check**
Collect 10 photos of real defects (potholes, broken slabs, trip edges) plus 2 non-defects (intact road, a selfie). For 5 defects, measu

*[The received text ends here. The rest of 6E, section 7 and Appendices A and B are missing.]*
