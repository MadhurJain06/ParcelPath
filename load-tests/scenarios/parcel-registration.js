import http from 'k6/http'
import { check } from 'k6'
import { boundedWriteOptions } from '../config/options.js'
import { baseUrl, endpointParams, login, parseJson, recordResponse, uniqueKey } from '../config/shared.js'

export const options = boundedWriteOptions('K6_REGISTRATION_ITERATIONS', 'K6_WRITE_VUS', 100, 10)
http.setResponseCallback(http.expectedStatuses(201, 409))

export function setup() {
  return { receptionist: login('RECEPTIONIST'), student: login('STUDENT') }
}

export default function (accounts) {
  const studentId = accounts.student.user.id
  const key = uniqueKey('register')
  const payload = {
    studentId,
    carrier: 'k6 local load test',
    carrierReference: uniqueKey('carrier-reference').slice(0, 120),
    description: `Bounded k6 performance test record ${key}`,
  }
  const params = endpointParams('POST /api/v1/parcels', accounts.receptionist.token)
  params.headers['Idempotency-Key'] = key

  const first = http.post(`${baseUrl}/api/v1/parcels`, JSON.stringify(payload), params)
  recordResponse(first, 'POST /api/v1/parcels (new)')
  const firstBody = parseJson(first)
  check(first, { 'registration returns 201': (response) => response.status === 201, 'registration returns parcel id': () => Boolean(firstBody?.id) })
  if (first.status !== 201 || !firstBody?.id) return

  const replay = http.post(`${baseUrl}/api/v1/parcels`, JSON.stringify(payload), params)
  recordResponse(replay, 'POST /api/v1/parcels (idempotent replay)')
  check(replay, { 'same-key replay returns 201': (response) => response.status === 201, 'same-key replay returns same parcel': (response) => parseJson(response)?.id === firstBody.id })

  const conflictPayload = { ...payload, description: `${payload.description} changed` }
  const conflict = http.post(`${baseUrl}/api/v1/parcels`, JSON.stringify(conflictPayload), params)
  recordResponse(conflict, 'POST /api/v1/parcels (idempotency conflict)')
  check(conflict, { 'same key with changed payload returns 409': (response) => response.status === 409 })
}
