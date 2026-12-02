import { defineConfig } from "vite"
import react from "@vitejs/plugin-react"

// Static build for the API host to serve at the site root.
// Dev requests to /api and /health proxy to the Spring Boot app when the mock is off.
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
