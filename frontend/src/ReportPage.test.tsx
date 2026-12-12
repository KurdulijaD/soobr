import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { expect, it } from 'vitest'
import type { ImportJob } from './api'
import { ImportReport } from './ReportPage'

const invalidJob: ImportJob = {
  id: '6f1c2e7a-0d4b-4a59-9a43-6f3f2b8d1c55',
  fileName: 'catalog.xlsx',
  status: 'INVALID',
  createdAt: '2026-12-12T10:41:07Z',
  importedAt: null,
  summary: { areaTypes: 4, categories: 12, performanceTypes: 38, errors: 1, warnings: 0 },
  issues: [
    {
      severity: 'ERROR',
      code: 'UNKNOWN_REFERENCE',
      sheet: 'Categories',
      row: 7,
      column: 'D',
      message: '"Buero" is not on the sheet "Area Types".',
    },
  ],
}

it('disables the Import button when the report has errors', () => {
  render(
    <MemoryRouter>
      <ImportReport job={invalidJob} />
    </MemoryRouter>,
  )

  expect(screen.getByRole<HTMLButtonElement>('button', { name: 'Import' }).disabled).toBe(true)
})
