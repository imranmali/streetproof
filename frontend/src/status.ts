import type { ReportStatus } from "./api/types"

export const statusLabel: Record<ReportStatus, string> = {
  reported: "Reported",
  referred: "Referred",
  inspected: "Inspected",
  repaired: "Repaired",
}
