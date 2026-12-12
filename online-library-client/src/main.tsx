import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import { ConfigError } from '@/components/ConfigError'
import { AuthProvider } from '@/features/auth/AuthContext'
import { loadConfig } from '@/lib/config'
import { App } from './App'
import './index.css'

const root = createRoot(document.getElementById('root')!)

loadConfig().then(
  () =>
    root.render(
      <StrictMode>
        <BrowserRouter>
          <AuthProvider>
            <App />
          </AuthProvider>
        </BrowserRouter>
      </StrictMode>,
    ),
  (error: unknown) =>
    root.render(
      <ConfigError message={error instanceof Error ? error.message : 'Configurarea nu a putut fi citită.'} />,
    ),
)
