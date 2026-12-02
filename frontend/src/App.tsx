import { useCallback, useEffect, useRef, useState } from "react"
import type { FormEvent } from "react"
import { messageFrom } from "./api/errors"
import { api, apiUrl } from "./api/http"
import type { Ticket } from "./api/types"
import { statusLabel } from "./status"

async function preparePhoto(file: File): Promise<Blob> {
  const url = URL.createObjectURL(file)
  try {
    const image = new Image()
    image.src = url
    await image.decode()
    const scale = Math.min(1, 1280 / Math.max(image.naturalWidth, image.naturalHeight))
    const canvas = document.createElement("canvas")
    canvas.width = Math.max(1, Math.round(image.naturalWidth * scale))
    canvas.height = Math.max(1, Math.round(image.naturalHeight * scale))
    const context = canvas.getContext("2d", { alpha: false })
    if (!context) throw new Error("Could not prepare photo")
    context.fillStyle = "#fff"
    context.fillRect(0, 0, canvas.width, canvas.height)
    context.drawImage(image, 0, 0, canvas.width, canvas.height)
    const photo = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, "image/jpeg", 0.86))
    if (!photo) throw new Error("Could not prepare photo")
    return photo
  } finally {
    URL.revokeObjectURL(url)
  }
}

export function App() {
  const cameraRef = useRef<HTMLInputElement>(null)
  const uploadRef = useRef<HTMLInputElement>(null)
  const submitKey = useRef<string | null>(null)
  const [photo, setPhoto] = useState<Blob | null>(null)
  const [preview, setPreview] = useState("")
  const [preparing, setPreparing] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [formError, setFormError] = useState("")
  const [confirmation, setConfirmation] = useState("")
  const [tickets, setTickets] = useState<Ticket[]>([])
  const [cursor, setCursor] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)
  const [voting, setVoting] = useState<string | null>(null)
  const [boardError, setBoardError] = useState("")

  const loadTickets = useCallback(async (next?: string) => {
    setLoading(true)
    setBoardError("")
    try {
      const page = await api.tickets(next)
      setTickets((current) => next
        ? [...current, ...page.items.filter((item) => current.every(({ id }) => id !== item.id))]
        : page.items)
      setCursor(page.nextCursor)
    } catch (error) {
      setBoardError(messageFrom(error))
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => { void loadTickets() }, [loadTickets])
  useEffect(() => {
    if (!photo) {
      setPreview("")
      return
    }
    const url = URL.createObjectURL(photo)
    setPreview(url)
    return () => URL.revokeObjectURL(url)
  }, [photo])

  async function selectFile(input: HTMLInputElement) {
    const file = input.files?.[0]
    input.value = ""
    if (!file) return
    submitKey.current = null
    setFormError("")
    setConfirmation("")
    setPreparing(true)
    setPhoto(null)
    try {
      setPhoto(await preparePhoto(file))
    } catch {
      setFormError("This photo could not be opened. Try a JPEG or PNG.")
    } finally {
      setPreparing(false)
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!photo || loading || submitting) return
    const form = event.currentTarget
    const body = new FormData(form)
    body.set("street", String(body.get("street")).trim())
    body.set("text", String(body.get("text")).trim())
    body.set("photo", photo, "street-photo.jpg")
    const key = submitKey.current ??= crypto.randomUUID()
    setSubmitting(true)
    setFormError("")
    try {
      const ticket = await api.submitTicket(body, key)
      setTickets((current) => current.some(({ id }) => id === ticket.id) ? current : [ticket, ...current])
      setConfirmation(`${ticket.ticket} was submitted.`)
      setPhoto(null)
      form.reset()
      submitKey.current = null
    } catch (error) {
      setFormError(messageFrom(error))
    } finally {
      setSubmitting(false)
    }
  }

  async function vote(ticket: Ticket) {
    if (voting || loading) return
    setVoting(ticket.id)
    setBoardError("")
    try {
      const result = await api.vote(ticket.id, !ticket.voted)
      setTickets((current) => current.map((item) => item.id === ticket.id
        ? { ...item, votes: result.votes, voted: result.voted }
        : item))
    } catch (error) {
      setBoardError(messageFrom(error))
    } finally {
      setVoting(null)
    }
  }

  return (
    <>
      <header className="site-header">
        <div className="wrap bar">
          <a className="brand" href="/">
            <svg width="22" height="22" viewBox="0 0 22 22" aria-hidden="true">
              <rect width="22" height="22" rx="6" fill="#1c1915" />
              <path d="M6 16V9l5-3 5 3v7" fill="none" stroke="#f4f1ea" strokeWidth="1.6" />
              <path d="M9.5 16v-3.5h3V16" fill="none" stroke="#f4f1ea" strokeWidth="1.6" />
            </svg>
            StreetProof
          </a>
          <nav className="actions" aria-label="Main">
            <a className="nav" href="#tickets">Street tickets</a>
            <a className="nav" href="/inspect/reports">Inspector desk</a>
          </nav>
        </div>
      </header>
      <main>
        <section className="hero">
          <div className="wrap hero-grid">
            <div>
              <p className="eyebrow">City reports</p>
              <h1>A photo becomes a public ticket.</h1>
              <p className="lede">Take a picture of a street problem, or upload one you already have.</p>
              {preview && <img className="preview" src={preview} alt="Selected street photo" />}
              <div className="actions">
                <button type="button" className="action" disabled={preparing || submitting} onClick={() => cameraRef.current?.click()}>Take photo</button>
                <button type="button" className="action" disabled={preparing || submitting} onClick={() => uploadRef.current?.click()}>Upload photo</button>
              </div>
              <form className="report-form" onSubmit={submit} onChange={() => { submitKey.current = null }}>
                <fieldset disabled={submitting}>
                  <label>Street name<input name="street" required maxLength={200} /></label>
                  <label>What needs attention?<textarea name="text" required maxLength={4000} rows={3}
                    placeholder="Include a house number, street side, or nearby landmark." /></label>
                  <p className="muted">The photo will be public. Your description and street name go to inspectors.</p>
                  <button className="action ready" disabled={!photo || loading || submitting}>
                    {submitting ? "Submitting…" : "Submit report"}
                  </button>
                </fieldset>
              </form>
              {preparing && <p role="status">Preparing photo…</p>}
              {confirmation && <p role="status">{confirmation}</p>}
              {formError && <p className="error" role="alert">{formError}</p>}
            </div>
            <CityArt />
          </div>
        </section>
        <section className="board wrap" id="tickets">
          <div className="board-head">
            <h2>Street tickets</h2>
            <button type="button" className="action" disabled={loading || Boolean(voting) || submitting} onClick={() => void loadTickets()}>Refresh tickets</button>
          </div>
          {boardError && <p className="error" role="alert">{boardError}</p>}
          {loading && <p role="status">Loading tickets…</p>}
          {!loading && !boardError && tickets.length === 0 && <p className="muted">There are no street tickets yet.</p>}
          <div className="cards">
            {tickets.map((ticket) => (
              <article className="card" key={ticket.id}>
                <img src={apiUrl(ticket.photoUrl)} alt={`Street photo for ${ticket.ticket}`} loading="lazy" />
                <div className="card-row">
                  <div>
                    <p className="ticket">{ticket.ticket}</p>
                    <p className="ticket-status">{statusLabel[ticket.status]}</p>
                  </div>
                  <button type="button" className={ticket.voted ? "vote on" : "vote"} aria-pressed={ticket.voted}
                    aria-label={`Upvote ${ticket.ticket}`} disabled={loading || Boolean(voting)} onClick={() => void vote(ticket)}>
                    <svg width="14" height="14" viewBox="0 0 14 14" aria-hidden="true">
                      <path d="M7 2.2 11.2 8H8.2V11.8H5.8V8H2.8L7 2.2Z" fill="currentColor" />
                    </svg>
                    <span>{ticket.votes}</span>
                  </button>
                </div>
              </article>
            ))}
          </div>
          {cursor && <button type="button" className="action more" disabled={loading || Boolean(voting) || submitting}
            onClick={() => void loadTickets(cursor)}>Load more tickets</button>}
        </section>
      </main>
      <footer className="site-footer">
        <div className="wrap foot"><p><strong>StreetProof</strong></p><p>Street problems, filed in public.</p></div>
      </footer>
      <input ref={cameraRef} type="file" accept="image/*" capture="environment" hidden onChange={(event) => void selectFile(event.currentTarget)} />
      <input ref={uploadRef} type="file" accept="image/*" hidden onChange={(event) => void selectFile(event.currentTarget)} />
    </>
  )
}

function CityArt() {
  return (
    <div className="hero-art" aria-hidden="true">
      <svg viewBox="0 0 760 560">
        <defs>
          <linearGradient id="sky" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0" stopColor="#f6ead4" />
            <stop offset="1" stopColor="#d5e4ea" />
          </linearGradient>
        </defs>
        <rect width="760" height="560" fill="url(#sky)" />
        <circle cx="600" cy="92" r="42" fill="#e7b23f" />
        <ellipse cx="150" cy="110" rx="70" ry="22" fill="#fff" opacity="0.7" />
        <ellipse cx="200" cy="104" rx="46" ry="18" fill="#fff" opacity="0.8" />
        <path d="M0 250h760" stroke="#e7d7bc" strokeWidth="80" />
        <rect x="70" y="250" width="150" height="210" fill="#2e3338" />
        <rect x="250" y="210" width="120" height="250" fill="#2e3338" />
        <rect x="400" y="268" width="180" height="192" fill="#2e3338" />
        <rect x="610" y="230" width="110" height="230" fill="#2e3338" />
        <rect x="0" y="458" width="760" height="102" fill="#cabbab" />
        <rect x="48" y="400" width="10" height="58" fill="#6d5844" />
        <circle cx="53" cy="384" r="28" fill="#6f8b73" />
        <rect x="690" y="392" width="10" height="66" fill="#6d5844" />
        <circle cx="695" cy="376" r="26" fill="#7e9a7a" />
      </svg>
    </div>
  )
}
