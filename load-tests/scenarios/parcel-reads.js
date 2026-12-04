import http from 'k6/http'
import { check } from 'k6'
import { readOptions } from '../config/options.js'
import { baseUrl, endpointParams, login, parseJson, recordResponse } from '../config/shared.js'

export const options = readOptions([
  'GET /api/v1/parcels (admin)',
  'GET /api/v1/parcels (receptionist)',
  'GET /api/v1/parcels/my',
  'GET /api/v1/parcels/{parcelId}',
  'GET /api/v1/parcels/{parcelId}/history',
  'GET /api/v1/parcels/{parcelId} (student owner)',
])

export function setup() {
  return { admin: login('ADMIN'), receptionist: login('RECEPTIONIST'), student: login('STUDENT') }
}

export default function (accounts) {
  const adminList = http.get(`${baseUrl}/api/v1/parcels?page=0&size=20`, endpointParams('GET /api/v1/parcels (admin)', accounts.admin.token))
  recordResponse(adminList, 'GET /api/v1/parcels (admin)')
  const adminData = parseJson(adminList)
  check(adminList, { 'Admin parcel list returns 200': (response) => response.status === 200, 'Admin parcel list has page shape': () => Array.isArray(adminData?.items) && Number.isFinite(adminData?.totalItems) })

  const staffList = http.get(`${baseUrl}/api/v1/parcels?page=0&size=20`, endpointParams('GET /api/v1/parcels (receptionist)', accounts.receptionist.token))
  recordResponse(staffList, 'GET /api/v1/parcels (receptionist)')
  const staffData = parseJson(staffList)
  check(staffList, { 'Receptionist parcel list returns 200': (response) => response.status === 200, 'Receptionist parcel list has page shape': () => Array.isArray(staffData?.items) })

  const mine = http.get(`${baseUrl}/api/v1/parcels/my?page=0&size=20`, endpointParams('GET /api/v1/parcels/my', accounts.student.token))
  recordResponse(mine, 'GET /api/v1/parcels/my')
  const mineData = parseJson(mine)
  check(mine, { 'Student parcel list returns 200': (response) => response.status === 200, 'Student parcel list has page shape': () => Array.isArray(mineData?.items) })

  const parcel = staffData?.items?.[0]
  if (parcel?.id) {
    const details = http.get(`${baseUrl}/api/v1/parcels/${parcel.id}`, endpointParams('GET /api/v1/parcels/{parcelId}', accounts.receptionist.token))
    const history = http.get(`${baseUrl}/api/v1/parcels/${parcel.id}/history?page=0&size=100`, endpointParams('GET /api/v1/parcels/{parcelId}/history', accounts.receptionist.token))
    recordResponse(details, 'GET /api/v1/parcels/{parcelId}')
    recordResponse(history, 'GET /api/v1/parcels/{parcelId}/history')
    check(details, { 'Parcel detail returns 200': (response) => response.status === 200, 'Parcel detail includes status': (response) => Boolean(parseJson(response)?.status) })
    check(history, { 'Parcel history returns 200': (response) => response.status === 200, 'Parcel history has items': (response) => Array.isArray(parseJson(response)?.items) })
  }

  const ownParcel = mineData?.items?.[0]
  if (ownParcel?.id) {
    const ownDetails = http.get(`${baseUrl}/api/v1/parcels/${ownParcel.id}`, endpointParams('GET /api/v1/parcels/{parcelId} (student owner)', accounts.student.token))
    recordResponse(ownDetails, 'GET /api/v1/parcels/{parcelId} (student owner)')
    check(ownDetails, { 'Student can read own parcel': (response) => response.status === 200 })
  }
}
