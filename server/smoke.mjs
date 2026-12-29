// Use only the isolated local Wrangler instance. No production writes or synthetic alerts.
import assert from 'node:assert/strict'
import { performance } from 'node:perf_hooks'
const root = 'http://127.0.0.1:18792'
const sockets = []
const headers = n => ({ 'CF-Connecting-IP': '192.0.2.' + n })
async function post(path, data, n, expected) {
  const result = await fetch(root + '/v1/' + path, {
    method: 'POST', redirect: 'error', headers: { ...headers(n), 'Content-Type': 'application/json' },
    body: JSON.stringify(data)
  })
  assert.equal(result.status, expected, path + ' returned ' + result.status + ' expected ' + expected)
}
function message(socket) {
  return new Promise((resolve, reject) => {
    const alarm = setTimeout(() => reject(new Error('No snapshot within 10s')), 10000)
    socket.addEventListener('error', e => { clearTimeout(alarm); reject(new Error(e.message)) }, { once:true })
    socket.addEventListener('message', e => {
      clearTimeout(alarm)
      resolve({ at: performance.now(), rows: JSON.parse(e.data) })
    }, { once:true })
  })
}
const sample = { world: 330, area: 'g' + (20 + Math.floor(Math.random() * 70)) + '-80-0', dir: 'near', kind: 'dragon', tier: 0 }
try {
  // Wrangler exposes the cron handler on loopback only with --test-scheduled.
  const refresh = await fetch(root + '/cdn-cgi/handler/scheduled', { redirect:'error' })
  assert.equal(refresh.status, 200)
  const health = await (await fetch(root + '/health', { redirect:'error' })).json()
  assert.ok(health.worlds?.fresh && health.prices?.fresh && !health.writesPaused)
  assert.ok(health.scheduled > Date.now() - 60000)
  const get = tag => fetch(root + '/v1/sightings', { redirect:'error', headers: tag ? { 'If-None-Match': tag } : {} })
  const initial = await get()
  const tag = initial.headers.get('etag')
  assert.ok(tag)
  await initial.json()
  assert.equal((await get(tag)).status, 304)
  for (let group = 1; group <= 10; group++) {
    const ready = []
    for (let i = 0; i < 10; i++) {
      const socket = new WebSocket('ws://127.0.0.1:18792/v1/live', { headers:headers(group) })
      sockets.push(socket)
      ready.push(message(socket))
    }
    await Promise.all(ready)
  }
  const pushed = Promise.all(sockets.map(message))
  const sent = performance.now()
  await post('sightings', sample, 150, 201)
  const snapshots = await pushed
  const changed = await get(tag)
  assert.equal(changed.status, 200)
  const changedTag = changed.headers.get('etag')
  assert.notEqual(changedTag, tag)
  await changed.json()
  assert.equal((await get(changedTag)).status, 304)
  const id = snapshots[0].rows[0].id
  assert.ok(id && snapshots.every(s => s.rows[0]?.id === id && s.rows[0]?.area === sample.area))
  const times = snapshots.map(s => s.at - sent).sort((a,b) => a-b)
  console.log('Delivered to', times.length, 'readers, local p95', times[94].toFixed(1), 'ms')
  await post('sightings', sample, 151, 200)
  await post('sightings', { ...sample, world: 999 }, 151, 422)
  await post('sightings', { ...sample, kind:'item:2', quantity:1, ttlMs:20000, value:1000000 }, 151, 422)
  await post('flags', { id }, 150, 403)
  await post('flags', { id }, 151, 202)
  await post('flags', { id }, 151, 202)
  await post('flags', { id }, 152, 202)
  const removals = Promise.all(sockets.map(message))
  await post('flags', { id }, 153, 200)
  assert.ok((await removals).every(s => !s.rows.some(row => row.id === id)))
  const removed = await get(changedTag)
  assert.equal(removed.status, 200)
  assert.ok(!(await removed.json()).some(row => row.id === id))
  await post('sightings', sample, 154, 429)
  console.log('Duplicate, world, price, flag, removal and resubmission checks passed')
} finally {
  for (const socket of sockets) socket.close()
}
