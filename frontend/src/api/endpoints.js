import { api } from './client.js'

export const authApi = {
  login: (credentials) => api.post('/api/v1/auth/login', credentials).then(({ data }) => data),
}

export const userApi = {
  create: (request) => api.post('/api/v1/users', request).then(({ data }) => data),
  get: (userId) => api.get(`/api/v1/users/${userId}`).then(({ data }) => data),
  setActive: (userId, active) => api.patch(`/api/v1/users/${userId}/active`, { active }).then(({ data }) => data),
  setRole: (userId, role) => api.put(`/api/v1/users/${userId}/role`, { role }).then(({ data }) => data),
}

export const parcelApi = {
  mine: (page = 0, size = 5) => api.get('/api/v1/parcels/my', { params: { page, size } }).then(({ data }) => data),
  list: (options = {}, legacySize) => {
    const params = typeof options === 'number'
      ? { page: options, size: legacySize ?? 5 }
      : { page: 0, size: 5, ...options }
    return api.get('/api/v1/parcels', { params }).then(({ data }) => data)
  },
  details: (parcelId) => api.get(`/api/v1/parcels/${parcelId}`).then(({ data }) => data),
  history: (parcelId, page = 0, size = 100) => api.get(`/api/v1/parcels/${parcelId}/history`, { params: { page, size } }).then(({ data }) => data),
  requestPickupOtp: (parcelId, idempotencyKey) => api.post(`/api/v1/parcels/${parcelId}/pickup-otp`, null, { headers: { 'Idempotency-Key': idempotencyKey } }).then(({ data }) => data),
  register: (request, idempotencyKey) => api.post('/api/v1/parcels', request, { headers: { 'Idempotency-Key': idempotencyKey } }).then(({ data }) => data),
  markReady: (parcelId, request, idempotencyKey) => api.patch(`/api/v1/parcels/${parcelId}/ready`, request, { headers: { 'Idempotency-Key': idempotencyKey } }).then(({ data }) => data),
  verifyPickup: (parcelId, otp, idempotencyKey) => api.post(`/api/v1/parcels/${parcelId}/pickup-verifications`, { otp }, { headers: { 'Idempotency-Key': idempotencyKey } }).then(({ data }) => data),
}

export const notificationApi = {
  unread: (page = 0, size = 5) => api.get('/api/v1/notifications/unread', { params: { page, size } }).then(({ data }) => data),
}
