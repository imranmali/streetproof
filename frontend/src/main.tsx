import { StrictMode } from "react"
import { createRoot } from "react-dom/client"
import { App } from "./App"
import { Inspector } from "./Inspector"
import "./styles.css"

const root = document.getElementById("root")
if (!root) throw new Error("Missing #root")
const path = window.location.pathname
const inspectorPath = "/inspect/reports"
const isInspector = path === inspectorPath || path.startsWith(inspectorPath + "/")
const reportId = path.slice(inspectorPath.length + 1) || undefined

createRoot(root).render(
  <StrictMode>
    {isInspector ? <Inspector reportId={reportId} /> : <App />}
  </StrictMode>,
)
