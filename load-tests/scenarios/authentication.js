import http from 'k6/http'
import { check } from 'k6'
import { readOptions } from '../config/options.js'
import { loginResponse, parseJson } from '../config/shared.js'

export const options = readOptions(['POST /api/v1/auth/login'])
http.setResponseCallback(http.expectedStatuses(200, 401))

export default function () {
  const role = (__ENV.K6_AUTH_ROLE || 'ADMIN').toUpperCase()
  if (!['ADMIN', 'RECEPTIONIST', 'STUDENT'].includes(role)) throw new Error('K6_AUTH_ROLE must be ADMIN, RECEPTIONIST, or STUDENT.')
  const universityId = __ENV[`K6_${role}_UNIVERSITY_ID`]
  const password = __ENV[`K6_${role}_PASSWORD`]
  const invalidId = __ENV.K6_INVALID_UNIVERSITY_ID
  const invalidPassword = __ENV.K6_INVALID_PASSWORD
  if (!universityId || !password || !invalidId || !invalidPassword) {
    throw new Error('Set credentials for K6_AUTH_ROLE and K6_INVALID_UNIVERSITY_ID/K6_INVALID_PASSWORD.')
  }

  const success = loginResponse(universityId, password)
  const successBody = parseJson(success)
  check(success, {
    'valid login returns 200': (response) => response.status === 200,
    'valid login returns a bearer token': () => Boolean(successBody?.accessToken && successBody?.tokenType === 'Bearer'),
    'valid login returns requested role': () => successBody?.user?.role === role,
  })

  const failure = loginResponse(invalidId, invalidPassword)
  check(failure, { 'invalid login is rejected with 401': (response) => response.status === 401 })
}
