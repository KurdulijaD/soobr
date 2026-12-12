export type ImportStatus = 'VALID' | 'INVALID' | 'IMPORTED'

export type Severity = 'ERROR' | 'WARNING'

export type CleaningSchedule = 'DAILY' | 'WEEKLY' | 'BIWEEKLY' | 'MONTHLY'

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

export interface CommitResult {
  areaTypes: number
  categories: number
  performanceTypes: number
}

export interface PerformanceType {
  id: number
  name: string
  cleaningSchedule: CleaningSchedule | null
  active: boolean
  estimatedDurationMinutes: number | null
}

export interface Category {
  id: number
  name: string
  code: string | null
  sortOrder: number | null
  performanceTypes: PerformanceType[]
}

export interface AreaType {
  id: number
  name: string
  categories: Category[]
}

export function uploadFile(file: File): Promise<ImportJob> {
  const body = new FormData()
  body.append('file', file)
  return request('/api/imports', { method: 'POST', body })
}

export function getImportJob(id: string): Promise<ImportJob> {
  return request(`/api/imports/${encodeURIComponent(id)}`)
}

export function commitImport(id: string): Promise<CommitResult> {
  return request(`/api/imports/${encodeURIComponent(id)}/commit`, { method: 'POST' })
}

export function getAreaTypes(): Promise<AreaType[]> {
  return request('/api/area-types')
}

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  const response = await fetch(url, init)
  if (!response.ok) {
    throw new Error(await errorMessage(response))
  }
  return response.json()
}

async function errorMessage(response: Response): Promise<string> {
  // nginx rejects a too-large upload with its own HTML page, so there is no Problem Details body to read.
  if (response.status === 413) {
    return 'The file is too large.'
  }
  const problem: { detail?: string } | null = await response.json().catch(() => null)
  return problem?.detail ?? `Something went wrong (HTTP ${response.status}).`
}
