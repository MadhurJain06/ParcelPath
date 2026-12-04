import http from 'k6/http'
import { check } from 'k6'
import { readOptions } from '../config/options.js'
import { baseUrl, endpointParams, login, parseJson, recordResponse } from '../config/shared.js'

export const options = readOptions(['GET /api/v1/notifications', 'GET /api/v1/notifications/unread'])

export function setup() { return { student: login('STUDENT') } }

export default function ({ student }) {
  const all = http.get(`${baseUrl}/api/v1/notifications?page=0&size=20`, endpointParams('GET /api/v1/notifications', student.token))
  recordResponse(all, 'GET /api/v1/notifications')
  check(all, { 'notification list returns 200': (response) => response.status === 200, 'notification list has page shape': (response) => Array.isArray(parseJson(response)?.items) })

  const unread = http.get(`${baseUrl}/api/v1/notifications/unread?page=0&size=20`, endpointParams('GET /api/v1/notifications/unread', student.token))
  recordResponse(unread, 'GET /api/v1/notifications/unread')
  check(unread, { 'unread notification list returns 200': (response) => response.status === 200, 'unread list has page shape': (response) => Array.isArray(parseJson(response)?.items) })
}
