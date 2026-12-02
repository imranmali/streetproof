import { useMemo, useRef, useState } from "react"

interface Ticket {
  id: string
  ticket: string
  image: string
  votes: number
  voted: boolean
}

const STORAGE_KEY = "streetproof.tickets"

function loadTickets(): Ticket[] {
  try {
    const parsed: unknown = JSON.parse(localStorage.getItem(STORAGE_KEY) || "[]")
    if (!Array.isArray(parsed)) return []
    return parsed.filter((item): item is Ticket => {
      if (typeof item !== "object" || item === null) return false
      const ticket = item as Partial<Ticket>
      return typeof ticket.id === "string" && typeof ticket.ticket === "string" && typeof ticket.image === "string"
    }).map((item) => ({ ...item, votes: Number(item.votes) || 0, voted: Boolean(item.voted) }))
  } catch {
    return []
  }
}

function nextTicket(items: Ticket[]): string {
  const used = new Set(items.map((item) => item.ticket))
  let ticket = ""
  do {
    ticket = `SP-${1000 + Math.floor(Math.random() * 9000)}`
  } while (used.has(ticket))
  return ticket
}

export function App() {
  const cameraRef = useRef<HTMLInputElement>(null)
  const uploadRef = useRef<HTMLInputElement>(null)
  const [pending, setPending] = useState("")
  const [tickets, setTickets] = useState<Ticket[]>(() => loadTickets())
  const [analyzing, setAnalyzing] = useState(false)
  const ready = pending.length > 0 && !analyzing
  const analyzeLabel = useMemo(() => (analyzing ? "Analyzing" : "Analyze"), [analyzing])

  function persist(next: Ticket[]) {
    setTickets(next)
    localStorage.setItem(STORAGE_KEY, JSON.stringify(next))
  }

  function useFile(file: File | undefined) {
    if (!file || !file.type.startsWith("image/")) return
    const reader = new FileReader()
    reader.onload = () => setPending(typeof reader.result === "string" ? reader.result : "")
    reader.readAsDataURL(file)
  }

  function analyze() {
    if (!pending || analyzing) return
    const image = pending
    setAnalyzing(true)
    window.setTimeout(() => {
      const ticket: Ticket = { id: crypto.randomUUID(), ticket: nextTicket(tickets), image, votes: 0, voted: false }
      persist([ticket, ...tickets])
      setPending("")
      setAnalyzing(false)
    }, 500)
  }

  function vote(id: string) {
    persist(
      tickets.map((item) => {
        if (item.id !== id) return item
        const voted = !item.voted
        return { ...item, voted, votes: Math.max(0, item.votes + (voted ? 1 : -1)) }
      }),
    )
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
          <a className="nav" href="#tickets">Open tickets</a>
        </div>
      </header>
      <main>
        <section className="hero">
          <div className="wrap hero-grid">
            <div>
              <p className="eyebrow">City reports</p>
              <h1>A photo becomes a public ticket.</h1>
              <p className="lede">Take a picture of a street problem, or upload one you already have.</p>
              {pending ? <img className="preview" src={pending} alt="" /> : null}
              <div className="actions">
                <button type="button" className="action" onClick={() => cameraRef.current?.click()}>Take photo</button>
                <button type="button" className="action" onClick={() => uploadRef.current?.click()}>Upload</button>
                <button type="button" className={ready ? "action ready" : "action"} disabled={!ready} onClick={analyze}>{analyzeLabel}</button>
              </div>
            </div>
            <CityArt />
          </div>
        </section>
        <section className="board wrap" id="tickets">
          <div className="board-head">
            <h2>Open tickets</h2>
            <p>Anyone passing by can upvote.</p>
          </div>
          <div className="cards">
            {tickets.map((item) => (
              <article className="card" key={item.id}>
                <img src={item.image} alt="" />
                <div className="card-row">
                  <p className="ticket">{item.ticket}</p>
                  <button type="button" className={item.voted ? "vote on" : "vote"} aria-pressed={item.voted} aria-label={`Upvote ${item.ticket}`} onClick={() => vote(item.id)}>
                    <svg width="14" height="14" viewBox="0 0 14 14" aria-hidden="true">
                      <path d="M7 2.2 11.2 8H8.2V11.8H5.8V8H2.8L7 2.2Z" fill="currentColor" />
                    </svg>
                    <span>{item.votes}</span>
                  </button>
                </div>
              </article>
            ))}
          </div>
        </section>
      </main>
      <footer className="site-footer">
        <div className="wrap foot">
          <p><strong>StreetProof</strong></p>
          <p>Street problems, filed in public.</p>
        </div>
      </footer>
      <input ref={cameraRef} type="file" accept="image/*" capture="environment" hidden onChange={(event) => useFile(event.target.files?.[0])} />
      <input ref={uploadRef} type="file" accept="image/*" hidden onChange={(event) => useFile(event.target.files?.[0])} />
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
