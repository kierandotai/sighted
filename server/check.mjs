// Read-only production probe. Does not submit a sighting or flag.
import assert from 'node:assert/strict'
import { performance } from 'node:perf_hooks'

const origin = 'https://sighted.kieran-ai.workers.dev'
const start = performance.now()
async function get(path) {
  const response = await fetch(origin + path, {
    headers: { 'User-Agent': 'Sighted-ReleaseCheck/1.0' }, redirect: 'error', signal: AbortSignal.timeout(12000)
  })
  const data = await response.json()
  if (path === '/health') console.log(data)
  assert.equal(response.status, 200)
  return data
}
const health = await get('/health')
assert.ok(health.worlds?.fresh && health.prices?.fresh)
assert.equal(health.writesPaused, process.argv.includes('--paused'))
if (health.scheduled == null && process.argv.includes('--bootstrap')) {
  console.warn('Awaiting the first scheduled refresh after deployment')
} else {
  assert.ok(health.scheduled > Date.now() - 25 * 60000, 'Scheduled refresh overdue')
}
const snapshot = await fetch(origin + '/v1/sightings', { redirect: 'error', signal: AbortSignal.timeout(12000) })
assert.equal(snapshot.status, 200)
assert.ok(Array.isArray(await snapshot.json()))
assert.ok(snapshot.headers.get('etag'), 'Missing feed validator')
const socket = new WebSocket(origin.replace('https:', 'wss:') + '/v1/live')
try {
  const data = await new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error('Snapshot timed out')), 10000)
    socket.onmessage = e => { clearTimeout(timer); resolve(e.data) }
    socket.onerror = e => { clearTimeout(timer); reject(new Error(e.message)) }
  })
  assert.ok(Array.isArray(JSON.parse(data)))
  console.log('HTTP and stream ready in', Math.round(performance.now() - start), 'ms combined')
} finally { socket.close() }
