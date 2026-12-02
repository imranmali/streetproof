import { ApiError } from "./errors"
import { parseCase, parseCaseList, parseReceipt, parseSession } from "./parse"
import type { ApprovalRequest, Receipt, StreetproofApi } from "./types"

const base = import.meta.env.VITE_API_BASE ?? ""

async function request(path: string, init?: RequestInit): Promise<unknown> {
  let response: Response
  try {
    response = await fetch(`${base}${path}`, {
      ...init,
      headers: {
        Accept: "application/json",
        ...(init?.body ? { "Content-Type": "application/json" } : {}),
        ...init?.headers,
      },
    })
  } catch {
    throw new ApiError(0, "NETWORK", "The inspection service did not respond.")
  }

  const text = await response.text()
  let body: unknown = null
  if (text) {
    try {
      body = JSON.parse(text)
    } catch {
      throw new ApiError(response.status, "BAD_RESPONSE", "The inspection service returned an unreadable response.")
    }
  }

  if (!response.ok) {
    const record = typeof body === "object" && body !== null ? (body as { code?: unknown; message?: unknown }) : {}
    const code = typeof record.code === "string" ? record.code : "REQUEST_FAILED"
    const message = typeof record.message === "string" ? record.message : "The inspection service rejected the request."
    throw new ApiError(response.status, code, message)
  }

  return body
}

export const httpApi: StreetproofApi = {
  async session() {
    return parseSession(await request("/api/session"))
  },
  async cases() {
    return parseCaseList(await request("/api/cases"))
  },
  async case(id) {
    return parseCase(await request(`/api/cases/${encodeURIComponent(id)}`))
  },
  async approve(id, body: ApprovalRequest): Promise<Receipt> {
    const receipt = parseReceipt(
      await request(`/api/cases/${encodeURIComponent(id)}/approvals`, {
        method: "POST",
        body: JSON.stringify({ note: body.note }),
      }),
    )
    if (receipt.caseId !== id) {
      throw new ApiError(500, "RECEIPT_MISMATCH", "The receipt did not match this case.")
    }
    return receipt
  },
}
