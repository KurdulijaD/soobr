import { request } from '../http'

export type CleaningSchedule = 'DAILY' | 'WEEKLY' | 'BIWEEKLY' | 'MONTHLY'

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

export function getAreaTypes(): Promise<AreaType[]> {
  return request('/api/area-types')
}
