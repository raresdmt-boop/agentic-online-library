import { Navigate, Route, Routes } from 'react-router-dom'
import { AppLayout } from '@/components/layout/AppLayout'
import { RequireAuthority } from '@/components/layout/RequireAuthority'
import { BookFormPage } from '@/features/bookForm/BookFormPage'
import { CatalogPage } from '@/features/catalog/CatalogPage'
import { MyLoansPage } from '@/features/myLoans/MyLoansPage'

export function App() {
  return (
    <Routes>
      <Route element={<AppLayout />}>
        <Route index element={<CatalogPage />} />
        <Route element={<RequireAuthority authority="BOOK_WRITE" />}>
          <Route path="books/new" element={<BookFormPage key="new" />} />
          <Route path="books/:id/edit" element={<BookFormPage key="edit" />} />
        </Route>
        <Route element={<RequireAuthority authority="LOAN_READ_OWN" />}>
          <Route path="loans" element={<MyLoansPage />} />
        </Route>
        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  )
}
