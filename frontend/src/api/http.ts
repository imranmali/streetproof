import { ApiError } from "./errors"
import type { Draft, Page, Receipt, Report, ReportDetail, Ticket } from "./types"

const base = import.meta.env.VITE_API_BASE ?? ""

export function apiUrl(path: string) {
  return `${base}${path}`
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch(apiUrl(path), {
      ...init,
      headers: { Accept: "application/json", ...init?.headers },
    })
  } catch {
    throw new ApiError(0, "network")
  }

  const body = await response.json().catch(() => null)
  if (!response.ok) {
    throw new ApiError(response.status, body?.code ?? "request_failed", body?.fields?.[0])
  }
  if (body === null) {
    throw new ApiError(response.status, "bad_response")
  }
  return body as T
}

function pagePath(path: string, cursor?: string) {
  return cursor ? `${path}?cursor=${encodeURIComponent(cursor)}` : path
}

export function reportPath(id: string) {
  return `/api/reports/${encodeURIComponent(id)}`
}

function post<T>(path: string, key: string, body: object) {
  return request<T>(path, {
    method: "POST",
    headers: { "Content-Type": "application/json", "Idempotency-Key": key },
    body: JSON.stringify(body),
  })
}

export const api = {
  tickets: (cursor?: string) => request<Page<Ticket>>(pagePath("/api/tickets", cursor)),
  submitTicket: (body: FormData, key: string) =>
    request<Ticket>("/api/tickets", { method: "POST", headers: { "Idempotency-Key": key }, body }),
  vote: (id: string, active: boolean) =>
    request<Pick<Ticket, "votes" | "voted">>(`/api/tickets/${encodeURIComponent(id)}/vote`, {
      method: active ? "PUT" : "DELETE",
    }),
  reports: (cursor?: string) => request<Page<Report>>(pagePath("/api/reports", cursor)),
  report: (id: string) => request<ReportDetail>(reportPath(id)),
  investigation: (id: string, runId: string) =>
    request<Draft>(`${reportPath(id)}/investigations/${encodeURIComponent(runId)}`),
  investigate: (id: string, version: number, key: string) =>
    post<Draft>(`${reportPath(id)}/investigations`, key, { version }),
  clarify: (id: string, version: number, answer: string, key: string) =>
    post<Report>(`${reportPath(id)}/clarifications`, key, { version, answer }),
  approve: (id: string, draft: Draft, key: string) =>
    post<Receipt>(`${reportPath(id)}/approvals`, key, {
      decisionId: draft.id,
      expectedSourceVersions: Object.fromEntries(
        draft.citations?.map(({ recordId, version }) => [recordId, version]) ?? [],
      ),
    }),
  outcome: (id: string, version: number, status: "inspected" | "repaired", finding: string, evidenceReference: string, key: string) =>
    post(`${reportPath(id)}/outcomes`, key, { version, status, finding, evidenceReference }),
}
