import api from './client'

export interface AuthResponse {
  accessToken: string
  tokenType: string
  user: UserProfile
}

export interface UserProfile {
  id: number
  fullName: string
  email: string
  phone: string | null
  role: 'ADMIN' | 'CITIZEN' | 'FIELD_OFFICER'
  active: boolean
  createdAt: string
}

export const authApi = {
  register(data: { fullName: string; email: string; phone?: string; password: string; role: 'CITIZEN' }) {
    return api.post<{ data: AuthResponse }>('/api/auth/register', data)
  },
  login(data: { email: string; password: string }) {
    return api.post<{ data: AuthResponse }>('/api/auth/login', data)
  },
  logout() {
    return api.post('/api/auth/logout')
  },
  forgotPassword(data: { email: string }) {
    return api.post('/api/auth/forgot-password', data)
  },
  resetPassword(data: { token: string; newPassword: string }) {
    return api.post('/api/auth/reset-password', data)
  },
  getMe() {
    return api.get<{ data: UserProfile }>('/api/auth/me')
  },
}

export function saveAuth(auth: AuthResponse) {
  localStorage.setItem('jalsetu_token', auth.accessToken)
  localStorage.setItem('jalsetu_user', JSON.stringify(auth.user))
}

export function clearAuth() {
  localStorage.removeItem('jalsetu_token')
  localStorage.removeItem('jalsetu_user')
}

export function getStoredUser(): UserProfile | null {
  try {
    const raw = localStorage.getItem('jalsetu_user')
    return raw ? JSON.parse(raw) : null
  } catch { return null }
}

export function isLoggedIn(): boolean {
  return !!localStorage.getItem('jalsetu_token')
}
