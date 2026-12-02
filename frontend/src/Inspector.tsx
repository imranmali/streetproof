import { useCallback, useEffect, useRef, useState } from "react"
import type { FormEvent } from "react"
import { messageFrom } from "./api/errors"
import { api, apiUrl, reportPath } from "./api/http"
import type { Draft, Receipt, Report, ReportDetail } from "./api/types"
import { statusLabel } from "./status"

const root = "/inspect/reports"
const actionLabel: Record<NonNullable<Draft["action"]>, string> = {
  inspect_completed_work: "Inspect the completed works",
  check_active_job: "Check the active works",
  clarify_location: "Clarify the location",
  manual_review: "Manual review required",
}

export function Inspector({ reportId }: { reportId?: string }) {
  return (
    <>
      <header className="site-header">
        <div className="wrap bar">
          <a className="brand" href="/">StreetProof</a>
          <a className="nav" href="/">Public tickets</a>
        </div>
      </header>
      <main className="wrap inspector">
        {reportId ? <ReportView id={reportId} /> : <ReportList />}
      </main>
    </>
  )
}

function ReportList() {
  const [reports, setReports] = useState<Report[]>([])
  const [cursor, setCursor] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState("")

  const load = useCallback(async (next?: string) => {
    setLoading(true)
    setError("")
    try {
      const page = await api.reports(next)
      setReports((current) => next
        ? [...current, ...page.items.filter((item) => current.every(({ id }) => id !== item.id))]
        : page.items)
      setCursor(page.nextCursor)
    } catch (failure) {
      setError(messageFrom(failure))
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => { void load() }, [load])

  return (
    <>
      <div className="board-head">
        <h1>Inspector desk</h1>
        <button className="action" disabled={loading} onClick={() => void load()}>Refresh reports</button>
      </div>
      {loading && <p role="status">Loading reports…</p>}
      {error && <p role="alert" className="error">{error}</p>}
      {!loading && !error && reports.length === 0 && <p>No reports have been submitted.</p>}
      <ul className="report-list">
        {reports.map((report) => (
          <li key={report.id}>
            <a href={`${root}/${encodeURIComponent(report.id)}`}>
              <strong>{report.street || "Pinned location"}</strong>
              <span>{report.text}</span>
              <span className="ticket-status">{statusLabel[report.status]}</span>
            </a>
          </li>
        ))}
      </ul>
      {cursor && <button className="action more" disabled={loading} onClick={() => void load(cursor)}>Load more reports</button>}
    </>
  )
}

function ReportView({ id }: { id: string }) {
  const [detail, setDetail] = useState<ReportDetail | null>(null)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState("")
  const [receipt, setReceipt] = useState<Receipt | null>(null)
  const retry = useRef<{ signature: string; key: string } | null>(null)

  const load = useCallback(async () => {
    setLoading(true)
    setError("")
    try {
      const report = await api.report(id)
      if (report.draft?.status === "running") {
        report.draft = await api.investigation(id, report.draft.id)
        // The run endpoint returns the current persisted status and also expires abandoned runs.
      }
      setDetail(report)
    } catch (failure) {
      setError(messageFrom(failure))
    } finally {
      setLoading(false)
    }
  }, [id])

  useEffect(() => { void load() }, [load])

  async function mutate(signature: string, action: (key: string) => Promise<void>) {
    if (busy || loading) return
    if (retry.current?.signature !== signature) {
      retry.current = { signature, key: crypto.randomUUID() }
    }
    setBusy(true)
    setError("")
    try {
      await action(retry.current.key)
      retry.current = null
      await load()
    } catch (failure) {
      setError(messageFrom(failure))
    } finally {
      setBusy(false)
    }
  }

  const report = detail?.report
  const draft = detail?.draft?.caseVersion === report?.version ? detail?.draft : null
  const canApprove = report?.status === "reported" && draft?.status === "completed" &&
    (draft.action === "inspect_completed_work" || draft.action === "check_active_job")
  const disabled = loading || busy

  function clarify(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!report) return
    const form = event.currentTarget
    const answer = String(new FormData(form).get("answer")).trim()
    void mutate(JSON.stringify(["clarify", report.version, answer]), async (key) => {
      await api.clarify(id, report.version, answer, key)
      form.reset()
    })
  }

  function recordOutcome(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!report) return
    const form = event.currentTarget
    const fields = new FormData(form)
    const status = fields.get("status") === "repaired" ? "repaired" : "inspected"
    const finding = String(fields.get("finding")).trim()
    const source = String(fields.get("source")).trim()
    void mutate(JSON.stringify(["outcome", report.version, status, finding, source]), async (key) => {
      await api.outcome(id, report.version, status, finding, source, key)
      form.reset()
    })
  }

  return (
    <>
      <div className="board-head">
        <a className="nav" href={root}>← All reports</a>
        <button className="action" disabled={disabled} onClick={() => void load()}>Refresh report</button>
      </div>
      {loading && <p role="status">Loading report…</p>}
      {busy && <p role="status">Saving changes…</p>}
      {error && <p className="error" role="alert">{error}</p>}
      {report && (
        <>
          <h1>{report.street || "Street report"}</h1>
          <p className="ticket-status">{statusLabel[report.status]}</p>
          <p className="report-text">{report.text}</p>
          {report.ticketId && <img className="inspection-photo" src={apiUrl(`${reportPath(id)}/photo`)} alt="Resident’s street report photo" />}
          <section className="panel" aria-labelledby="investigation">
            <h2 id="investigation">Investigation</h2>
            {detail.candidates.length > 0 && (
              <details>
                <summary>Nearby works records</summary>
                <ul>
                  {detail.candidates.map((candidate) => (
                    <li key={candidate.id}><strong>{candidate.id}</strong> · {candidate.permit} · {candidate.crewNote || "No crew note"}</li>
                  ))}
                </ul>
              </details>
            )}
            {draft?.status === "running" && <p role="status">Investigation in progress. Refresh the report to check for results.</p>}
            {draft?.action && (
              <>
                <h3>{actionLabel[draft.action]}</h3>
                <p>{draft.rationale}</p>
                {draft.clarification && <p>{draft.clarification}</p>}
                {draft.providerStatus === "stub" && <p className="muted">Synthetic investigation</p>}
                {Boolean(draft.citations?.length) && (
                  <ul>
                    {draft.citations?.map((citation) => (
                      <li key={`${citation.recordId}-${citation.field}`}>
                        <strong>{citation.recordId}, version {citation.version}</strong> · {citation.quote}
                      </li>
                    ))}
                  </ul>
                )}
              </>
            )}
            <div className="actions">
              {report.status === "reported" && draft?.status !== "running" && (
                <button className="action" disabled={disabled}
                  onClick={() => void mutate(`investigate:${report.version}`, async (key) => {
                    await api.investigate(id, report.version, key)
                  })}>Run investigation</button>
              )}
              {canApprove && (
                <button className="action ready" disabled={disabled}
                  onClick={() => void mutate(`approve:${draft.id}`, async (key) => {
                    setReceipt(await api.approve(id, draft, key))
                  })}>Approve referral</button>
              )}
            </div>
            {receipt && <p role="status">Referral {receipt.delivery === "local" ? "saved to the local queue" : "queued for delivery"}. Receipt {receipt.id}.</p>}
            {report.status === "reported" && draft?.action === "clarify_location" && (
              <form className="report-form" onSubmit={clarify}>
                <fieldset disabled={disabled}>
                  <label>Location clarification<textarea name="answer" required maxLength={800} rows={2} /></label>
                  <button className="action">Save clarification</button>
                </fieldset>
              </form>
            )}
          </section>
          {(report.status === "referred" || report.status === "inspected") && (
            <section className="panel" aria-labelledby="outcome">
              <h2 id="outcome">Field outcome</h2>
              <form className="report-form" onSubmit={recordOutcome}>
                <fieldset disabled={disabled}>
                  <label>Outcome<select name="status"><option value="inspected">Inspected</option><option value="repaired">Repaired</option></select></label>
                  <label>Finding<textarea name="finding" required maxLength={1000} rows={3} /></label>
                  <label>Evidence reference<input name="source" required maxLength={300} /></label>
                  <button className="action ready">Record outcome</button>
                </fieldset>
              </form>
            </section>
          )}
        </>
      )}
    </>
  )
}
