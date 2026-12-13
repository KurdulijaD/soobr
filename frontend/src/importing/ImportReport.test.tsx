import { act, cleanup, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { commitImport, type ImportJob } from './importApi'
import ImportReport from './ImportReport'

vi.mock('./importApi', async (importOriginal) => ({
  ...(await importOriginal<typeof import('./importApi')>()),
  commitImport: vi.fn(),
}))

afterEach(cleanup)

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

it('asks before replacing the catalog', async () => {
  const validJob: ImportJob = {
    ...invalidJob,
    status: 'VALID',
    summary: { areaTypes: 4, categories: 12, performanceTypes: 38, errors: 0, warnings: 0 },
    issues: [],
  }
  render(
    <MemoryRouter>
      <ImportReport job={validJob} />
    </MemoryRouter>,
  )

  fireEvent.click(screen.getByRole('button', { name: 'Import' }))

  expect(screen.getByText(/^This replaces/).textContent).toBe(
    'This replaces the current catalog with 4 area types, 12 categories and 38 performance types.',
  )
  expect(commitImport).not.toHaveBeenCalled()

  await act(async () => fireEvent.click(screen.getByRole('button', { name: 'Replace catalog' })))

  expect(commitImport).toHaveBeenCalledWith(validJob.id)
})
