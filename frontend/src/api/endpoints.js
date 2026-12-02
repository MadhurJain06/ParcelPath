import { api } from './client.js'

export const authApi = {
  login: (credentials) => api.post('/api/v1/auth/login', credentials).then(({ data }) => data),
}

export const parcelApi = {
  mine: (page = 0, size = 5) => api.get('/api/v1/parcels/my', { params: { page, size } }).then(({ data }) => data),
  list: (page = 0, size = 5) => api.get('/api/v1/parcels', { params: { page, size } }).then(({ data }) => data),
}

export const notificationApi = {
  unread: (page = 0, size = 5) => api.get('/api/v1/notifications/unread', { params: { page, size } }).then(({ data }) => data),
}
