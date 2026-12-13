import { Navigate, NavLink, Route, Routes } from 'react-router-dom'
import CatalogPage from './catalog/CatalogPage'
import ReportPage from './importing/ReportPage'
import UploadPage from './importing/UploadPage'

export default function App() {
  return (
    <>
      <nav className="tabs">
        <NavLink to="/import">Import</NavLink>
        <NavLink to="/catalog">Catalog</NavLink>
      </nav>
      <main>
        <Routes>
          <Route path="/import" element={<UploadPage />} />
          <Route path="/imports/:id" element={<ReportPage />} />
          <Route path="/catalog" element={<CatalogPage />} />
          <Route path="*" element={<Navigate to="/import" replace />} />
        </Routes>
      </main>
    </>
  )
}
