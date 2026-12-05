import axios from 'axios'

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080'

const api = axios.create({
  baseURL: API_BASE_URL,
  headers: { 'Content-Type': 'application/json' },
})

// Let the browser/Axios add the multipart boundary for FormData requests.
api.interceptors.request.use((config) => {
  if (typeof FormData !== 'undefined' && config.data instanceof FormData) {
    config.headers.delete('Content-Type')
  }
  return config
})

// Attach JWT token automatically
api.interceptors.request.use((config) => {
  const token = localStorage.getItem('jalsetu_token')
  if (token && config.headers) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// Handle 401 → clear stale token; only redirect if user had an active session
api.interceptors.response.use(
  (response) => {
    const method = response.config.method?.toLowerCase()
    if (typeof window !== 'undefined' && method && !['get', 'head', 'options'].includes(method)) {
      window.dispatchEvent(new Event('jalsetu:data-changed'))
    }
    return response
  },
  (error) => {
    if (error.response?.status === 401) {
      const hadToken = !!localStorage.getItem('jalsetu_token')
      localStorage.removeItem('jalsetu_token')
      localStorage.removeItem('jalsetu_user')
      if (hadToken && !window.location.pathname.startsWith('/login')) {
        window.location.href = '/login'
      }
    }
    return Promise.reject(error)
  }
)

export default api

export function apiErrorMessage(error: unknown, fallback: string): string {
  if (axios.isAxiosError(error)) {
    const data = error.response?.data
    if (typeof data?.message === 'string' && data.message.trim()) {
      if (data.message === 'An unexpected error occurred' && error.response?.status) {
        return `${error.config?.url || 'API request'} returned HTTP ${error.response.status}: ${data.message}`
      }
      return data.message
    }
    if (data?.data && typeof data.data === 'object') {
      const messages = Object.values(data.data).filter((value): value is string => typeof value === 'string')
      if (messages.length) return messages.join(' ')
    }
    if (error.response?.status === 403) return 'You do not have permission to perform this action.'
    if (error.response?.status && error.response.status >= 500) return 'The service encountered an error. Please try again.'
    if (!error.response) return 'Unable to reach the service. Check your connection and try again.'
  }
  return fallback
}
