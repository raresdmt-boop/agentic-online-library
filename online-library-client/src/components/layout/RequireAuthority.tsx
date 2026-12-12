import { Navigate, Outlet } from 'react-router-dom'
import { useAuth } from '@/features/auth/useAuth'

/** Ascunderea e doar comoditate: dreptul îl verifică serverul. */
export function RequireAuthority({ authority }: { authority: string }) {
  const { ready, user } = useAuth()

  // Cât timp sesiunea nu se știe, nu se redirecționează: o adresă directă trebuie să rămână.
  if (!ready) {
    return (
      <p role="status" className="text-sm text-muted-foreground" data-testid="session-loading">
        Se verifică sesiunea...
      </p>
    )
  }
  return user?.authorities.includes(authority) ? <Outlet /> : <Navigate to="/" replace />
}
