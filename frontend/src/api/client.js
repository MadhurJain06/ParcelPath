import axios from 'axios'
import { useAuthStore } from '../store/auth-store.js'

export const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080',
  headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
  timeout: 12_000,
})

api.interceptors.request.use((config) => {
  const { accessToken, expiresAt, logout } = useAuthStore.getState()
  if (accessToken && expiresAt <= Date.now()) {
    logout()
  } else if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`
  }
  return config
})

api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response?.status === 401 && !error.config?.url?.includes('/auth/login')) {
      useAuthStore.getState().logout()
      window.dispatchEvent(new CustomEvent('parcelpath:session-expired'))
    }
    return Promise.reject(error)
  },
)

export function getApiError(error) {
  if (error.response?.status === 401) return 'Your session is no longer valid. Please sign in again.'
  if (error.response?.status === 403) return 'You do not have permission to view this information.'
  if (error.response?.data?.message) return error.response.data.message
  if (error.code === 'ECONNABORTED') return 'The request timed out. Please try again.'
  if (!error.response) return 'Could not reach the API Gateway. Check that ParcelPath services are running.'
  return 'Something went wrong. Please try again.'
}
