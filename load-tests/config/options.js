const targets = { smoke: 10, light: 25, medium: 50, target: 100 }
const profile = (__ENV.LOAD_PROFILE || 'smoke').toLowerCase()
if (!(profile in targets)) throw new Error('LOAD_PROFILE must be smoke, light, medium, or target.')

const target = targets[profile]
const readP95 = Number(__ENV.K6_READ_P95_MS || 500)
const summaryTrendStats = ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)']
const stages = profile === 'medium'
  ? [
      { duration: '5s', target: 10 },
      { duration: '10s', target: 25 },
      { duration: '10s', target: 50 },
      { duration: '20s', target: 50 },
      { duration: '5s', target: 0 },
    ]
  : profile === 'light'
    ? [
      { duration: '5s', target: 5 },
      { duration: '10s', target: 15 },
      { duration: '10s', target: 25 },
      { duration: '15s', target: 25 },
      { duration: '5s', target: 0 },
      ]
    : [
        { duration: '5s', target: Math.max(1, Math.floor(target / 2)) },
        { duration: '5s', target },
        { duration: '15s', target },
        { duration: '5s', target: 0 },
      ]

export function readOptions(endpointNames = []) {
  const thresholds = {
    http_req_failed: ['rate<0.01'],
    checks: ['rate>0.99'],
    http_req_duration: [`p(95)<${readP95}`],
  }
  for (const name of endpointNames) thresholds[`http_req_duration{name:"${name}"}`] = [`p(95)<${readP95}`]
  return {
    stages,
    summaryTrendStats,
    thresholds,
  }
}

function boundedInteger(name, fallback, maximum) {
  const value = Number(__ENV[name] || fallback)
  if (!Number.isInteger(value) || value < 1 || value > maximum) throw new Error(`${name} must be an integer between 1 and ${maximum}.`)
  return value
}

export function boundedWriteOptions(iterationName, vusName, maxIterations, maxVus) {
  const iterations = boundedInteger(iterationName, 1, maxIterations)
  const vus = boundedInteger(vusName, 1, maxVus)
  return {
    scenarios: { bounded_write: { executor: 'shared-iterations', vus, iterations, maxDuration: '10m' } },
    summaryTrendStats,
    thresholds: { http_req_failed: ['rate<0.01'], checks: ['rate>0.99'] },
  }
}
