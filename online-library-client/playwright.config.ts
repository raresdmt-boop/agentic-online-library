import { defineConfig } from '@playwright/test'

// Clientul de dezvoltare stă pe 5177; testele rulează pe 5178 cu API și Keycloak interceptate.
export default defineConfig({
  testDir: './e2e',
  use: { baseURL: 'http://localhost:5178' },
  webServer: {
    command: 'npm run dev -- --port 5178 --strictPort',
    url: 'http://localhost:5178',
    reuseExistingServer: false,
  },
})
