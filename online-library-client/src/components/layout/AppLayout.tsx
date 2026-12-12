import { Link, Outlet } from 'react-router-dom'
import { Alert } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { useAuth } from '@/features/auth/useAuth'

export function AppLayout() {
  const { ready, user, authenticated, profileError, authFailed, login, logout } = useAuth()

  // Catalogul e public și nu are permisiune: linkul din meniu se hotărăște după rol.
  const showCatalogLink = user?.roles.some((role) => role === 'MEMBER' || role === 'LIBRARIAN')
  const showLoansLink = user?.authorities.includes('LOAN_READ_OWN')
  const showNewBookLink = user?.authorities.includes('BOOK_WRITE')
  const showAdminLoansLink = user?.authorities.includes('LOAN_READ_ALL')

  return (
    <div className="min-h-screen">
      <header className="border-b border-border">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-x-4 gap-y-2 px-4 py-3">
          <span className="text-lg font-bold text-primary">Online Library</span>
          {(showCatalogLink || showLoansLink || showNewBookLink || showAdminLoansLink) && (
            <nav className="flex gap-x-4 text-sm" aria-label="Navigare">
              {showCatalogLink && (
                <Link to="/" className="hover:underline" data-testid="nav-catalog">
                  Catalog
                </Link>
              )}
              {showLoansLink && (
                <Link to="/loans" className="hover:underline" data-testid="nav-my-loans">
                  Împrumuturile mele
                </Link>
              )}
              {showNewBookLink && (
                <Link to="/books/new" className="hover:underline" data-testid="nav-new-book">
                  Carte nouă
                </Link>
              )}
              {showAdminLoansLink && (
                <Link to="/admin/loans" className="hover:underline" data-testid="nav-admin-loans">
                  Toate împrumuturile
                </Link>
              )}
            </nav>
          )}
          <div className="ml-auto flex min-h-8 items-center gap-2">
            {!ready ? null : authenticated ? (
              <>
                {user && (
                  <span className="text-sm text-muted-foreground" data-testid="user-name">
                    {user.fullName}
                  </span>
                )}
                <Button variant="outline" size="sm" onClick={logout} data-testid="logout">
                  Ieși din cont
                </Button>
              </>
            ) : (
              <Button size="sm" onClick={() => login()} data-testid="login-link">
                Autentificare
              </Button>
            )}
          </div>
        </div>
      </header>
      <main className="mx-auto max-w-6xl px-4 py-6">
        {authFailed && (
          <Alert
            variant="destructive"
            className="mb-4 flex flex-wrap items-center justify-between gap-2"
            data-testid="auth-error"
          >
            <span>Autentificarea a eșuat.</span>
            <Button variant="outline" size="sm" onClick={() => login()}>
              Încearcă din nou
            </Button>
          </Alert>
        )}
        {profileError && (
          <Alert variant="destructive" className="mb-4">
            {profileError}
          </Alert>
        )}
        <Outlet />
      </main>
    </div>
  )
}
