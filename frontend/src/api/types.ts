/**
 * StreetProof inspector API. The UI calls these paths on the same origin.
 *
 * GET  /api/session
 * GET  /api/cases
 * GET  /api/cases/:id
 * POST /api/cases/:id/approvals   body: { note: string }
 *
 * A repeat approval returns 200 with the original receipt and the same id.
 * A blocked case returns 409 { code: "NOT_ELIGIBLE", message }.
 * Live mode without a key or model id returns 503 { code: "MODEL_NOT_CONFIGURED", message }.
 * Session error codes are MODEL_KEY_MISSING and MODEL_ID_MISSING.
 */

export type ModelMode = "stub" | "live"
export type CaseKind = "completed_work" | "incomplete_work" | "referral"

export interface SessionError {
  code: "MODEL_KEY_MISSING" | "MODEL_ID_MISSING"
  message: string
}

export interface Session {
  streetproofMode: string
  modelMode: ModelMode
  modelConfigured: boolean
  modelLabel: string
  dispatchEnabled: boolean
  error: SessionError | null
}

export interface CaseSummary {
  id: string
  title: string
  kind: CaseKind
  address: string
  eligible: boolean
  receiptId: string | null
}

export interface Evidence {
  id: string
  label: string
  detail: string
}

export interface Citation {
  id: string
  source: string
  excerpt: string
}

export interface Assessment {
  summary: string
  eligible: boolean
  reason: string
  citations: Citation[]
}

export interface Receipt {
  id: string
  caseId: string
  approvedAt: string
  note: string
}

export interface CaseRecord extends CaseSummary {
  summary: string
  evidence: Evidence[]
  assessment: Assessment
  receipt: Receipt | null
}

export interface ApprovalRequest {
  note: string
}

export interface StreetproofApi {
  session(): Promise<Session>
  cases(): Promise<{ cases: CaseSummary[] }>
  case(id: string): Promise<CaseRecord>
  approve(id: string, body: ApprovalRequest): Promise<Receipt>
  clearDemoReceipts?(): Promise<void>
}
