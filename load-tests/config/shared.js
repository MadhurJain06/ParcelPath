import http from 'k6/http'
import { Counter } from 'k6/metrics'

const rawBaseUrl = __ENV.BASE_URL || 'http://localhost:8080'
const match = rawBaseUrl.match(/^http:\/\/(\[[0-9a-f:]+\]|[a-z0-9.-]+)(?::([0-9]{1,5}))?(\/[^?#]*)?$/i)
const host = match?.[1]?.toLowerCase()
const port = match?.[2] ? Number(match[2]) : null
const localHosts = ['localhost', '127.0.0.1', '[::1]', 'host.docker.internal']
if (!match || !localHosts.includes(host) || (port !== null && (port < 1 || port > 65535))) {
  throw new Error('BASE_URL must use http and a local host (localhost, loopback, or host.docker.internal).')
}
export const baseUrl = rawBaseUrl.replace(/\/$/, '')
export const apiErrors = new Counter('api_errors')

export function endpointParams(name, token) {
  return { headers: token ? { Authorization: `Bearer ${token}` } : {}, tags: { name } }
}

export function recordResponse(response, endpoint) {
  if (response.status >= 400) apiErrors.add(1, { endpoint, status: String(response.status) })
}

export function parseJson(response) {
  try { return response.json() } catch (_) { return null }
}

export function loginResponse(universityId, password) {
  const response = http.post(`${baseUrl}/api/v1/auth/login`, JSON.stringify({ universityId, password }), {
    headers: { 'Content-Type': 'application/json' },
    tags: { name: 'POST /api/v1/auth/login' },
  })
  recordResponse(response, 'POST /api/v1/auth/login')
  return response
}

export function credentials(role) {
  const prefix = `K6_${role}_`
  const universityId = __ENV[`${prefix}UNIVERSITY_ID`]
  const password = __ENV[`${prefix}PASSWORD`]
  if (!universityId || !password) throw new Error(`Set ${prefix}UNIVERSITY_ID and ${prefix}PASSWORD in the environment.`)
  return { universityId, password }
}

export function login(role) {
  const creds = credentials(role)
  const response = loginResponse(creds.universityId, creds.password)
  const body = parseJson(response)
  if (response.status !== 200 || !body?.accessToken || body.user?.role !== role) {
    throw new Error(`Could not obtain a ${role} token. Check the local test account and service availability.`)
  }
  return { token: body.accessToken, user: body.user }
}

export function uniqueKey(operation) {
  return `parcelpath-k6-${operation}-${__VU}-${__ITER}-${Date.now()}-${Math.random().toString(16).slice(2)}`
}

