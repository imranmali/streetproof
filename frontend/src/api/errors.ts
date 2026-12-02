export class ApiError extends Error {
  readonly status: number
  readonly code: string

  constructor(status: number, code: string, message: string) {
    super(message)
    this.name = "ApiError"
    this.status = status
    this.code = code
  }
}

export function messageFrom(error: unknown): string {
  if (error instanceof ApiError) return error.message
  return "The inspection service did not respond."
}
