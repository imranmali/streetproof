export interface Page<T> {
  items: T[]
  nextCursor: string | null
}

export type ReportStatus = "reported" | "referred" | "inspected" | "repaired"

export interface Ticket {
  id: string
  ticket: string
  photoUrl: string
  status: ReportStatus
  votes: number
  voted: boolean
}

export interface Report {
  id: string
  version: number
  text: string
  street: string
  status: ReportStatus
  ticketId?: string
}

export interface Candidate {
  id: string
  version: number
  permit: string
  crewNote: string
}

export interface Draft {
  id: string
  caseVersion: number
  status: "running" | "completed" | "manual_review"
  action?: "inspect_completed_work" | "check_active_job" | "clarify_location" | "manual_review"
  rationale?: string
  clarification?: string | null
  citations?: { recordId: string; version: number; field: string; quote: string }[]
  providerStatus?: "stub" | "live" | "degraded"
}

export interface ReportDetail {
  report: Report
  draft: Draft | null
  candidates: Candidate[]
}

export interface Receipt {
  id: string
  delivery: "queued" | "local"
}
