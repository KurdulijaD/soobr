import { request } from '../http'

export type ImportStatus = 'VALID' | 'INVALID' | 'IMPORTED'

export type Severity = 'ERROR' | 'WARNING'

export interface Issue {
  severity: Severity
  code: string
  sheet: string | null
  row: number | null
  column: string | null
  message: string
}

export interface Summary {
  areaTypes: number
  categories: number
  performanceTypes: number
  errors: number
  warnings: number
}

export interface ImportJob {
  id: string
  fileName: string
  status: ImportStatus
  createdAt: string
  importedAt: string | null
  summary: Summary
  issues: Issue[]
}

export function uploadFile(file: File): Promise<ImportJob> {
  const body = new FormData()
  body.append('file', file)
  return request('/api/imports', { method: 'POST', body })
}

export function getImportJob(id: string): Promise<ImportJob> {
  return request(`/api/imports/${encodeURIComponent(id)}`)
}

export function commitImport(id: string): Promise<ImportJob> {
  return request(`/api/imports/${encodeURIComponent(id)}/commit`, { method: 'POST' })
}
