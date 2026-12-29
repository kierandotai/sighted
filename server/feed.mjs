import { valid, keyOf, lifetime, duplicateWindow, maxRows } from './rules.mjs'
import { createServer } from 'node:http'
import { petAction, petRequest, maxPets } from './pets.mjs'
import { readFileSync } from 'node:fs'
import { pathToFileURL } from 'node:url'

const places = new Set(readFileSync(new URL('../src/main/resources/dev/sited/places.csv', import.meta.url), 'utf8')
  .trim().split(/\r?\n/).map(line => line.split(',')[0]))

export function createFeed(now = () => performance.now()) {
  const rows = new Map()
  const pets = new Map()
  const writers = new Map()
  function prune(t) {
    for (const [key, row] of rows) if (row.until <= t) rows.delete(key)
    for (const [key, row] of pets) if (row.expires <= t) pets.delete(key)
    for (const [ip, limit] of writers) if (limit.until <= t) writers.delete(ip)
  }
  const timer = setInterval(() => prune(now()), 10000)
  timer.unref()
  const server = createServer({ requestTimeout: 5000 }, async (req, res) => {
    const send = (code, data) => {
      res.writeHead(code, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' })
      res.end(JSON.stringify(data))
    }
    const pet = req.url === '/v1/pets'
    if (!pet && req.url !== '/v1/sightings') return send(404, {})
    if (pet && req.method !== 'POST') return send(405, {})
    if (req.headers.origin) return send(403, {})
    if (req.method === 'GET') {
      const t = now()
      prune(t)
      return send(200, [...rows.values()].reverse().map(row => ({
        ...row.report, ageMs: Math.floor(t - row.seen)
      })))
    }
    if (req.method !== 'POST') return send(405, {})
    if (req.headers['content-type']?.split(';')[0] !== 'application/json') return send(415, {})
    const ip = req.socket.remoteAddress
    const start = now()
    prune(start)
    if (!writers.has(ip)) {
      if (writers.size >= 4096) return send(429, {})
      writers.set(ip, { count: 0, until: start + 60000 })
    }
    if (++writers.get(ip).count > 12) return send(429, {})
    let report
    try {
      let body = ''
      for await (const chunk of req) {
        if (body.length + chunk.length > 512) return send(413, {})
        body += chunk.toString('utf8')
      }
      report = JSON.parse(body)
    } catch {
      return send(400, {})
    }
    if (pet) {
      const change = await petRequest(report)
      if (!change) return send(400, {})
      const t = now()
      prune(t)
      const { status, value, save, remove } = petAction(change, pets.get(change.id), pets.size >= maxPets, t)
      if (save) pets.set(change.id, save)
      if (remove) pets.delete(change.id)
      return send(status, value ?? {})
    }
    if (!valid(report, places)) return send(400, {})
    const t = now()
    const key = keyOf(report)
    const previous = rows.get(key)
    if (previous && t - previous.seen < duplicateWindow) return send(200, { duplicate: true })
    rows.delete(key)
    rows.set(key, { report, seen: t, until: t + lifetime(report) })
    if (rows.size > maxRows) rows.delete(rows.keys().next().value)
    send(201, { duplicate: false })
  })
  server.on('close', () => clearInterval(timer))
  return server
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  createFeed().listen(8787, '127.0.0.1', () => console.log('Sighted listening on http://127.0.0.1:8787'))
}
