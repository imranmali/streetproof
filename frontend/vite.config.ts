import { defineConfig } from "vite"
import react from "@vitejs/plugin-react"

// Serve the static build and the API on the same origin.
// Vite proxies local dev and preview requests to Spring Boot.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      "/api": "http://127.0.0.1:8080",
      "/health": "http://127.0.0.1:8080",
    },
  },
  preview: {
    port: 4173,
  },
})
