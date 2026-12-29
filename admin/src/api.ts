// Минимальный клиент REST API бекенда. Все пути — через Vite-прокси /api -> :8080.
// Аутентификация: access-токен из localStorage в заголовке Authorization;
// при 401 сессия сбрасывается и вызывается зарегистрированный обработчик (App).

import type {
  DashboardSummary, InspectorStat, Location, ProblemLocation, Template,
  TemplateField, User, UserRole, Visit, VisitDetail,
} from './types'

const BASE = '/api/admin'
const TOKEN_KEY = 'visits_token'
const USER_KEY = 'visits_user'

export interface AuthUser {
  id: string
  fullName: string
  login: string
  role: UserRole
  isActive: boolean
}

let onUnauthorized: (() => void) | null = null
export function setOnUnauthorized(cb: (() => void) | null) {
  onUnauthorized = cb
}

export function getStoredUser(): AuthUser | null {
  const raw = localStorage.getItem(USER_KEY)
  if (!raw) return null
  try {
    return JSON.parse(raw) as AuthUser
  } catch {
    return null
  }
}

function clearSession() {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(USER_KEY)
}

/** Вход: единый эндпоинт для админов и инспекторов. Сохраняет токен + профиль. */
export async function login(login: string, password: string): Promise<AuthUser> {
  const res = await fetch('/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ login, password }),
  })
  if (!res.ok) {
    const data = (await res.json().catch(() => null)) as { error?: string } | null
    throw new Error(data?.error ?? `HTTP ${res.status}`)
  }
  const data = (await res.json()) as { token: string; user: AuthUser }
  localStorage.setItem(TOKEN_KEY, data.token)
  localStorage.setItem(USER_KEY, JSON.stringify(data.user))
  return data.user
}

/** Явный выход. */
export function logout() {
  clearSession()
}

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  const token = localStorage.getItem(TOKEN_KEY)
  const res = await fetch(BASE + path, {
    method,
    headers: {
      ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  })
  if (res.status === 401) {
    clearSession()
    onUnauthorized?.()
    throw new Error('Сессия истекла')
  }
  if (!res.ok) {
    let message = `HTTP ${res.status}`
    try {
      const data = (await res.json()) as { error?: string }
      if (data.error) message = data.error
    } catch {
      // тело не JSON — оставляем HTTP-код
    }
    throw new Error(message)
  }
  if (res.status === 204) return undefined as T
  return (await res.json()) as T
}

export interface LocationSave {
  name: string
  address: string
  targetLat?: number | null
  targetLon?: number | null
}

export interface TemplateSave {
  name: string
  description: string
  fields: TemplateField[]
}

export interface VisitCreate {
  templateId: string
  locationId: string
  inspectorId: string
  scheduledAt: string // ISO-8601
  name?: string | null
}

export const api = {
  // Пользователи
  users: () => request<User[]>('GET', '/users'),
  createUser: (data: { fullName: string; login: string; password: string; role: UserRole }) =>
    request<User>('POST', '/users', data),
  updateUser: (id: string, data: { fullName?: string; isActive?: boolean }) =>
    request<User>('PATCH', `/users/${id}`, data),

  // Объекты
  locations: () => request<Location[]>('GET', '/locations'),
  createLocation: (data: LocationSave) => request<Location>('POST', '/locations', data),
  updateLocation: (id: string, data: LocationSave) => request<Location>('PUT', `/locations/${id}`, data),
  deleteLocation: (id: string) => request<void>('DELETE', `/locations/${id}`),

  // Шаблоны (PUT создаёт новую версию на беке)
  templates: () => request<Template[]>('GET', '/templates'),
  template: (id: string) => request<Template>('GET', `/templates/${id}`),
  createTemplate: (data: TemplateSave) => request<Template>('POST', '/templates', data),
  updateTemplate: (id: string, data: TemplateSave) => request<Template>('PUT', `/templates/${id}`, data),
  archiveTemplate: (id: string) => request<void>('DELETE', `/templates/${id}`),

  // Визиты
  visits: (params: Record<string, string> = {}) => {
    const qs = new URLSearchParams(params).toString()
    return request<Visit[]>('GET', `/visits${qs ? `?${qs}` : ''}`)
  },
  createVisit: (data: VisitCreate) => request<Visit>('POST', '/visits', data),
  updateVisit: (id: string, data: { scheduledAt?: string; inspectorId?: string }) =>
    request<Visit>('PATCH', `/visits/${id}`, data),
  cancelVisit: (id: string) => request<void>('DELETE', `/visits/${id}`),
  visitDetail: (id: string) => request<VisitDetail>('GET', `/visits/${id}`),

  // Дашборд
  summary: (period: 'week' | 'month' | 'all' = 'month') =>
    request<DashboardSummary>('GET', `/dashboard/summary?period=${period}`),
  inspectorStats: () => request<InspectorStat[]>('GET', '/dashboard/inspectors-stats'),
  problemLocations: () => request<ProblemLocation[]>('GET', '/dashboard/problem-locations'),
}
