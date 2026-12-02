import { ApiError } from "./errors"
import type { CaseRecord, Receipt, Session, StreetproofApi } from "./types"

const STORAGE_KEY = "streetproof.demo.receipts"

const SEED: Array<Omit<CaseRecord, "receipt" | "receiptId">> = [
  {
    id: "sp-demo-01",
    title: "Completed carriageway repair",
    kind: "completed_work",
    address: "14 Elm Street",
    eligible: true,
    summary:
      "The carriageway excavation at 14 Elm Street was reinstated with permanent material. Work order WO-1044 is closed, and the after photo matches the site.",
    evidence: [
      {
        id: "ev-01-wo",
        label: "Work order WO-1044",
        detail: "Closed 28 Nov 2026. Permanent carriageway reinstatement at 14 Elm Street.",
      },
      {
        id: "ev-01-before",
        label: "Before photo PH-88A",
        detail: "Open excavation in the westbound lane.",
      },
      {
        id: "ev-01-after",
        label: "After photo PH-88B",
        detail: "Continuous surface, no open excavation, joints sealed.",
      },
      {
        id: "ev-01-note",
        label: "Inspection note",
        detail: "Depth and joints recorded within the reinstatement spec.",
      },
    ],
    assessment: {
      summary:
        "The completed-work checks are met. The closed work order, the after photo, and the reinstatement rule cite the same visit.",
      eligible: true,
      reason: "Eligible. Permanent reinstatement is recorded, photographed, and cited.",
      citations: [
        {
          id: "cit-01-wo",
          source: "WO-1044",
          excerpt: "Carriageway reinstated with permanent material and marked complete.",
        },
        {
          id: "cit-01-photo",
          source: "PH-88B",
          excerpt: "After photo shows a continuous surface with no open excavation.",
        },
        {
          id: "cit-01-rule",
          source: "RS-10",
          excerpt: "Permanent reinstatement is required before an inspection can be approved.",
        },
      ],
    },
  },
  {
    id: "sp-demo-02",
    title: "Incomplete footway repair",
    kind: "incomplete_work",
    address: "8 Oak Avenue",
    eligible: false,
    summary:
      "The footway at 8 Oak Avenue is still a temporary patch. Work order WO-1102 is open, and the after photo was never filed.",
    evidence: [
      {
        id: "ev-02-wo",
        label: "Work order WO-1102",
        detail: "Open. Temporary footway patch pending final reinstatement.",
      },
      {
        id: "ev-02-before",
        label: "Before photo PH-12A",
        detail: "Broken slabs outside 8 Oak Avenue.",
      },
      {
        id: "ev-02-missing",
        label: "After photo",
        detail: "Not on file. The photo checklist has an empty slot.",
      },
    ],
    assessment: {
      summary:
        "The repair cannot be closed. The file has an open work order and a before photo, and it has no after photo.",
      eligible: false,
      reason: "Not eligible. The after photo is missing, so this repair cannot be approved.",
      citations: [
        {
          id: "cit-02-wo",
          source: "WO-1102",
          excerpt: "Footway repair remains open pending final reinstatement.",
        },
        {
          id: "cit-02-photo",
          source: "PH-12",
          excerpt: "After photo is not on file.",
        },
      ],
    },
  },
  {
    id: "sp-demo-03",
    title: "Utility lighting referral",
    kind: "referral",
    address: "2 High Street",
    eligible: false,
    summary:
      "A dark street light was reported at 2 High Street. Column LT-220 is on the utility asset register, outside the carriageway programme.",
    evidence: [
      {
        id: "ev-03-report",
        label: "Report R-77",
        detail: "Street light out at 2 High Street, reported by the evening patrol.",
      },
      {
        id: "ev-03-asset",
        label: "Asset register LT-220",
        detail: "Lighting column owned by the utility, not by the street-works team.",
      },
      {
        id: "ev-03-rule",
        label: "Referral rule RF-4",
        detail: "Utility lighting defects are referred out. They are not completed street works.",
      },
    ],
    assessment: {
      summary: "This is a utility referral. It sits outside the street-works programme, so there is nothing to approve.",
      eligible: false,
      reason: "Not eligible. Utility lighting defects are referred out and are not approved as completed street works.",
      citations: [
        {
          id: "cit-03-asset",
          source: "LT-220",
          excerpt: "Lighting column is a utility asset, outside the carriageway repair programme.",
        },
        {
          id: "cit-03-rule",
          source: "RF-4",
          excerpt: "Utility lighting defects are referred out and are not approved as completed street works.",
        },
      ],
    },
  },
]

function wait(ms = 160): Promise<void> {
  return new Promise((resolve) => {
    window.setTimeout(resolve, ms)
  })
}

function readStore(): Record<string, Receipt> {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY)
    if (!raw) return {}
    const parsed: unknown = JSON.parse(raw)
    if (typeof parsed !== "object" || parsed === null) return {}
    const receipts: Record<string, Receipt> = {}
    for (const [id, value] of Object.entries(parsed)) {
      if (typeof value !== "object" || value === null) continue
      const item = value as Partial<Receipt>
      if (typeof item.id === "string" && typeof item.caseId === "string" && typeof item.approvedAt === "string") {
        receipts[id] = {
          id: item.id,
          caseId: item.caseId,
          approvedAt: item.approvedAt,
          note: typeof item.note === "string" ? item.note : "",
        }
      }
    }
    return receipts
  } catch {
    return {}
  }
}

function writeStore(receipts: Record<string, Receipt>) {
  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(receipts))
  } catch {
    // The in-memory copy still serves this browser tab.
  }
}

let receipts = readStore()

function sessionFromLocation(): Session {
  const model = new URLSearchParams(window.location.search).get("model")
  if (model === "live") {
    return {
      streetproofMode: "demo",
      modelMode: "live",
      modelConfigured: true,
      modelLabel: "demo-eligible-model",
      dispatchEnabled: false,
      error: null,
    }
  }
  if (model === "missing-key") {
    return {
      streetproofMode: "demo",
      modelMode: "live",
      modelConfigured: false,
      modelLabel: "Live model",
      dispatchEnabled: false,
      error: {
        code: "MODEL_KEY_MISSING",
        message: "The Nebius API key is missing. Live assessments and approvals are unavailable.",
      },
    }
  }
  if (model === "missing-model") {
    return {
      streetproofMode: "demo",
      modelMode: "live",
      modelConfigured: false,
      modelLabel: "Live model",
      dispatchEnabled: false,
      error: {
        code: "MODEL_ID_MISSING",
        message: "The model id is missing. Live assessments and approvals are unavailable.",
      },
    }
  }
  return {
    streetproofMode: "demo",
    modelMode: "stub",
    modelConfigured: true,
    modelLabel: "Stub model",
    dispatchEnabled: false,
    error: null,
  }
}

function findSeed(id: string): Omit<CaseRecord, "receipt" | "receiptId"> | undefined {
  return SEED.find((item) => item.id === id)
}

function withReceipt(seed: Omit<CaseRecord, "receipt" | "receiptId">): CaseRecord {
  const receipt = receipts[seed.id] ?? null
  return {
    ...structuredClone(seed),
    receiptId: receipt?.id ?? null,
    receipt: receipt ? structuredClone(receipt) : null,
  }
}

export const mockApi: StreetproofApi = {
  async session() {
    await wait()
    return sessionFromLocation()
  },
  async cases() {
    await wait()
    return {
      cases: SEED.map((item) => {
        const full = withReceipt(item)
        return {
          id: full.id,
          title: full.title,
          kind: full.kind,
          address: full.address,
          eligible: full.eligible,
          receiptId: full.receiptId,
        }
      }),
    }
  },
  async case(id: string) {
    await wait()
    const seed = findSeed(id)
    if (!seed) throw new ApiError(404, "NOT_FOUND", "This seeded case was not found.")
    return withReceipt(seed)
  },
  async approve(id, body) {
    await wait(220)
    const session = sessionFromLocation()
    if (!session.modelConfigured) {
      throw new ApiError(
        503,
        "MODEL_NOT_CONFIGURED",
        session.error?.message ?? "Live mode is missing its key or model id.",
      )
    }
    const seed = findSeed(id)
    if (!seed) throw new ApiError(404, "NOT_FOUND", "This seeded case was not found.")
    if (!seed.eligible) throw new ApiError(409, "NOT_ELIGIBLE", seed.assessment.reason)
    const existing = receipts[id]
    if (existing) return structuredClone(existing)
    const receipt: Receipt = {
      id: `rcpt-${id}`,
      caseId: id,
      approvedAt: new Date().toISOString(),
      note: body.note.trim(),
    }
    receipts = { ...receipts, [id]: receipt }
    writeStore(receipts)
    return structuredClone(receipt)
  },
  async clearDemoReceipts() {
    receipts = {}
    try {
      window.localStorage.removeItem(STORAGE_KEY)
    } catch {
      // Memory is already clear.
    }
  },
}
