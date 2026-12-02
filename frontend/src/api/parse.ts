import { ApiError } from "./errors"
import type {
  Assessment,
  CaseKind,
  CaseRecord,
  CaseSummary,
  Citation,
  Evidence,
  ModelMode,
  Receipt,
  Session,
} from "./types"

function fail(message: string): never {
  throw new ApiError(500, "BAD_RESPONSE", message)
}

function record(value: unknown, message: string): Record<string, unknown> {
  if (typeof value !== "object" || value === null) fail(message)
  return value as Record<string, unknown>
}

function text(value: unknown, message: string): string {
  if (typeof value !== "string" || value.trim() === "") fail(message)
  return value
}

function kind(value: unknown): CaseKind {
  if (value === "completed_work" || value === "incomplete_work" || value === "referral") {
    return value
  }
  return fail("A case kind was missing from the response.")
}

function citation(value: unknown): Citation {
  const item = record(value, "A citation was incomplete.")
  return {
    id: text(item.id, "A citation was incomplete."),
    source: text(item.source, "A citation was incomplete."),
    excerpt: text(item.excerpt, "A citation was incomplete."),
  }
}

function evidence(value: unknown): Evidence {
  const item = record(value, "An evidence item was incomplete.")
  return {
    id: text(item.id, "An evidence item was incomplete."),
    label: text(item.label, "An evidence item was incomplete."),
    detail: text(item.detail, "An evidence item was incomplete."),
  }
}

export function parseReceipt(value: unknown): Receipt {
  const item = record(value, "The receipt was incomplete.")
  return {
    id: text(item.id, "The receipt was incomplete."),
    caseId: text(item.caseId, "The receipt was incomplete."),
    approvedAt: text(item.approvedAt, "The receipt was incomplete."),
    note: typeof item.note === "string" ? item.note : "",
  }
}

function summary(value: unknown): CaseSummary {
  const item = record(value, "A case summary was incomplete.")
  return {
    id: text(item.id, "A case summary was incomplete."),
    title: text(item.title, "A case summary was incomplete."),
    kind: kind(item.kind),
    address: text(item.address, "A case summary was incomplete."),
    eligible: typeof item.eligible === "boolean" ? item.eligible : fail("A case summary was incomplete."),
    receiptId: typeof item.receiptId === "string" ? item.receiptId : null,
  }
}

function assessment(value: unknown): Assessment {
  const item = record(value, "The assessment was incomplete.")
  const citations = Array.isArray(item.citations) ? item.citations.map(citation) : fail("The assessment was incomplete.")
  return {
    summary: text(item.summary, "The assessment was incomplete."),
    eligible: typeof item.eligible === "boolean" ? item.eligible : fail("The assessment was incomplete."),
    reason: text(item.reason, "The assessment was incomplete."),
    citations,
  }
}

export function parseSession(value: unknown): Session {
  const item = record(value, "The session response was incomplete.")
  const modelMode = item.modelMode
  if (modelMode !== "stub" && modelMode !== "live") fail("The session response was incomplete.")
  const errorRecord = item.error
  let error: Session["error"] = null
  if (errorRecord !== null && errorRecord !== undefined) {
    const body = record(errorRecord, "The session response was incomplete.")
    const code = body.code
    if (code !== "MODEL_KEY_MISSING" && code !== "MODEL_ID_MISSING") {
      fail("The session response was incomplete.")
    }
    error = { code, message: text(body.message, "The session response was incomplete.") }
  }
  return {
    streetproofMode: text(item.streetproofMode, "The session response was incomplete."),
    modelMode: modelMode as ModelMode,
    modelConfigured: typeof item.modelConfigured === "boolean" ? item.modelConfigured : fail("The session response was incomplete."),
    modelLabel: text(item.modelLabel, "The session response was incomplete."),
    dispatchEnabled: typeof item.dispatchEnabled === "boolean" ? item.dispatchEnabled : fail("The session response was incomplete."),
    error,
  }
}

export function parseCaseList(value: unknown): { cases: CaseSummary[] } {
  const item = record(value, "The case list was incomplete.")
  if (!Array.isArray(item.cases)) fail("The case list was incomplete.")
  return { cases: item.cases.map(summary) }
}

export function parseCase(value: unknown): CaseRecord {
  const item = record(value, "The case was incomplete.")
  const base = summary(item)
  const evidenceItems = Array.isArray(item.evidence) ? item.evidence.map(evidence) : fail("The case was incomplete.")
  return {
    ...base,
    summary: text(item.summary, "The case was incomplete."),
    evidence: evidenceItems,
    assessment: assessment(item.assessment),
    receipt: item.receipt === null || item.receipt === undefined ? null : parseReceipt(item.receipt),
  }
}
