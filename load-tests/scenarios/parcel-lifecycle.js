import http from 'k6/http'
import { check, sleep } from 'k6'
import { boundedWriteOptions } from '../config/options.js'
import { baseUrl, endpointParams, login, parseJson, recordResponse, uniqueKey } from '../config/shared.js'

export const options = boundedWriteOptions('K6_LIFECYCLE_ITERATIONS', 'K6_LIFECYCLE_VUS', 25, 5)

export function setup() {
  return { admin: login('ADMIN'), receptionist: login('RECEPTIONIST'), student: login('STUDENT') }
}

export default function (accounts) {
  const studentId = accounts.student.user.id
  const registrationKey = uniqueKey('lifecycle-register')
  const registerParams = endpointParams('POST /api/v1/parcels (lifecycle)', accounts.receptionist.token)
  registerParams.headers['Idempotency-Key'] = registrationKey
  const registered = http.post(`${baseUrl}/api/v1/parcels`, JSON.stringify({
    studentId,
    carrier: 'k6 local lifecycle test',
    carrierReference: uniqueKey('lifecycle-reference').slice(0, 120),
    description: `Bounded lifecycle test ${registrationKey}`,
  }), registerParams)
  recordResponse(registered, 'POST /api/v1/parcels (lifecycle)')
  const parcel = parseJson(registered)
  check(registered, { 'lifecycle parcel registration returns 201': (response) => response.status === 201, 'lifecycle parcel has id': () => Boolean(parcel?.id) })
  if (registered.status !== 201 || !parcel?.id) return

  const readyParams = endpointParams('PATCH /api/v1/parcels/{parcelId}/ready', accounts.receptionist.token)
  readyParams.headers['Idempotency-Key'] = uniqueKey('ready')
  const ready = http.patch(`${baseUrl}/api/v1/parcels/${parcel.id}/ready`, JSON.stringify({ reason: 'Bounded k6 lifecycle test' }), readyParams)
  recordResponse(ready, 'PATCH /api/v1/parcels/{parcelId}/ready')
  check(ready, { 'mark ready returns 200': (response) => response.status === 200, 'parcel enters AWAITING_PICKUP': (response) => parseJson(response)?.status === 'AWAITING_PICKUP' })
  if (ready.status !== 200) return

  const issueParams = endpointParams('POST /api/v1/parcels/{parcelId}/pickup-otp', accounts.student.token)
  issueParams.headers['Idempotency-Key'] = uniqueKey('issue-otp')
  const issued = http.post(`${baseUrl}/api/v1/parcels/${parcel.id}/pickup-otp`, null, issueParams)
  recordResponse(issued, 'POST /api/v1/parcels/{parcelId}/pickup-otp')
  const otpResponse = parseJson(issued)
  const expiryIsValid = otpResponse?.expiresAt && new Date(otpResponse.expiresAt).getTime() > Date.now()
    && new Date(otpResponse.expiresAt).getTime() <= Date.now() + 5 * 60 * 1000 + 5000
  check(issued, { 'OTP issue returns 201': (response) => response.status === 201, 'OTP response has six digits and expiry': () => /^[0-9]{6}$/.test(otpResponse?.otp || '') && Boolean(expiryIsValid) })
  if (issued.status !== 201 || !otpResponse?.otp) return

  const verifyParams = endpointParams('POST /api/v1/parcels/{parcelId}/pickup-verifications', accounts.receptionist.token)
  verifyParams.headers['Idempotency-Key'] = uniqueKey('verify-otp')
  const verified = http.post(`${baseUrl}/api/v1/parcels/${parcel.id}/pickup-verifications`, JSON.stringify({ otp: otpResponse.otp }), verifyParams)
  recordResponse(verified, 'POST /api/v1/parcels/{parcelId}/pickup-verifications')
  check(verified, { 'verification returns 200': (response) => response.status === 200, 'verification marks collected': (response) => parseJson(response)?.status === 'COLLECTED' })

  const detail = http.get(`${baseUrl}/api/v1/parcels/${parcel.id}`, endpointParams('GET /api/v1/parcels/{parcelId} (lifecycle final)', accounts.admin.token))
  recordResponse(detail, 'GET /api/v1/parcels/{parcelId} (lifecycle final)')
  check(detail, { 'final parcel status is COLLECTED': (response) => parseJson(response)?.status === 'COLLECTED' })

  waitForReadyNotification(accounts.student.token, parcel.id)
}

function waitForReadyNotification(studentToken, parcelId) {
  const waitSeconds = Math.min(120, Math.max(1, Number(__ENV.K6_NOTIFICATION_WAIT_SECONDS || 60)))
  const deadline = Date.now() + waitSeconds * 1000
  let delivered = false
  while (Date.now() < deadline && !delivered) {
    const response = http.get(`${baseUrl}/api/v1/notifications/unread?page=0&size=100`, endpointParams('GET /api/v1/notifications/unread (outbox confirmation)', studentToken))
    recordResponse(response, 'GET /api/v1/notifications/unread (outbox confirmation)')
    delivered = response.status === 200 && (parseJson(response)?.items || []).some((item) => item.parcelId === parcelId)
    if (!delivered) sleep(2)
  }
  check({ delivered }, { 'ready notification eventually appears for student': (result) => result.delivered })
}
