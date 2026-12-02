export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    readonly field?: string,
  ) {
    super(code)
    this.name = "ApiError"
  }
}

export function messageFrom(error: unknown): string {
  if (!(error instanceof ApiError)) return "Something went wrong. Try again."
  switch (error.code) {
    case "network": return "Could not reach StreetProof. Try again."
    case "bad_response": return "StreetProof returned an unreadable response."
    case "invalid_input":
      if (error.field === "photo") return "Select a valid street photo."
      return "Check the form and try again."
    case "photo_too_large": return "Use a smaller photo and try again."
    case "stale_evidence":
    case "stale_version": return "The report or its evidence changed. Refresh the report and run a new investigation if needed."
    case "action_not_approvable": return "Resolve the missing evidence before approving."
    case "rate_limit": return "Too many requests. Wait a minute and try again."
    case "collection_limit": return "This board has reached its ticket limit."
    case "not_found": return "This item or service is unavailable."
    case "authentication_required": return "Sign in to continue."
    case "forbidden":
    case "origin_denied": return "This action is unavailable on this connection."
    case "invalid_cursor": return "The list changed. Refresh and try again."
    default: return "StreetProof could not complete the request. Try again."
  }
}
