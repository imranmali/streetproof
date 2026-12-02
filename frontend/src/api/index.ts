import { httpApi } from "./http"
import type { StreetproofApi } from "./types"

export async function loadApi(): Promise<StreetproofApi> {
  if (import.meta.env.PROD || import.meta.env.VITE_USE_MOCK === "false") {
    return httpApi
  }
  const { mockApi } = await import("./mock")
  return mockApi
}

export type { StreetproofApi } from "./types"
export { ApiError, messageFrom } from "./errors"
