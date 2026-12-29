import { DurableObject } from 'cloudflare:workers'
import csv from '../src/main/resources/dev/sited/places.csv'
import { valid } from './rules.mjs'
import { sources, download } from './catalog.mjs'
import { Board } from './board.mjs'
import { page } from './page.mjs'

const places = new Map(csv.trim().split(/\r?\n/).map(row => row.split(',').slice(0, 2)))
const headers = {
  'Cache-Control': 'no-store',
  'X-Content-Type-Options': 'nosniff',
  'X-Robots-Tag': 'noindex, nofollow',
  'Referrer-Policy': 'no-referrer',
  'Content-Security-Policy': "default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'"
}
const json = (status, data = {}) => Response.json(data, { headers, status })

export class Sightings extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env)
    this.sql = ctx.storage.sql
    this.board = new Board(this.sql, places)
    this.sql.exec('CREATE TABLE IF NOT EXISTS catalog (name TEXT PRIMARY KEY, updated INTEGER, data TEXT)')
    this.sql.exec('CREATE TABLE IF NOT EXISTS state (key TEXT PRIMARY KEY, value TEXT)')
    this.sql.exec("INSERT OR IGNORE INTO state VALUES ('salt', ?)", crypto.randomUUID())
    this.salt = this.sql.exec("SELECT value FROM state WHERE key='salt'").one().value
    this.cache = {}
    this.lastTry = 0
    this.errors = {}
  }

  info() {
    const status = { errors: this.errors, writesPaused: this.env.WRITES_PAUSED !== 'false' }
    for (const { name, updated } of this.sql.exec('SELECT name,updated FROM catalog')) {
      status[name] = { updated, fresh: Date.now() - updated <= sources[name].maxAge }
    }
    const last = this.sql.exec("SELECT value FROM state WHERE key='scheduled'").toArray()[0]
    status.scheduled = last ? Number(last.value) : null
    return status
  }

  async scheduledRefresh() {
    const status = await this.refresh()
    if (!status.worlds?.fresh || !status.prices?.fresh || Object.keys(status.errors).length)
      throw new Error('Sighted catalogue refresh failed')
    this.sql.exec("INSERT OR REPLACE INTO state VALUES ('scheduled', ?)", String(Date.now()))
  }

  async refresh() {
    if (this.refreshing) return this.refreshing
    if (Date.now() - this.lastTry < 60000) return this.info()
    this.lastTry = Date.now()
    const status = this.info()
    this.refreshing = Promise.all(Object.entries(sources).map(async ([name, source]) => {
      if (status[name] && Date.now() - status[name].updated < source.interval - 30000) return
      try {
        const records = await download(name)
        this.sql.exec('INSERT OR REPLACE INTO catalog VALUES (?,?,?)', name, Date.now(), JSON.stringify(records))
        delete this.cache[name]
        delete this.errors[name]
      } catch (e) {
        this.errors[name] = /^HTTP [0-9]{3}$/.test(e.message) ? e.message :
          e.message === 'Incomplete catalogue' ? 'Incomplete' : e.name
        console.warn('Catalog refresh failed', name, e.message)
      }
    })).then(() => this.info()).finally(() => { this.refreshing = null })
    return this.refreshing
  }

  records(name, now) {
    if (!this.cache[name]) {
      const row = this.sql.exec('SELECT updated,data FROM catalog WHERE name = ?', name).toArray()[0]
      if (!row) return null
      const data = JSON.parse(row.data)
      this.cache[name] = { updated: row.updated, records: name === 'worlds' ? new Set(data) : new Map(data) }
    }
    const cached = this.cache[name]
    return now - cached.updated <= sources[name].maxAge ? cached.records : null
  }

  async digest(peer) {
    const bytes = new TextEncoder().encode(this.salt + '/' + peer)
    const hash = await crypto.subtle.digest('SHA-256', bytes)
    return Array.from(new Uint8Array(hash).slice(0, 16), x => x.toString(16).padStart(2, '0')).join('')
  }

  list() { return this.board.list(Date.now()) }

  snapshot(previous) { return this.board.snapshot(Date.now(), previous) }

  async write(data, network, flag) {
    if (this.env.WRITES_PAUSED !== 'false') return 503
    const peer = await this.digest(network)
    const now = Date.now()
    const status = this.ctx.storage.transactionSync(() => flag
      ? this.board.flag(data.id, peer, now)
      : this.board.post(data, peer, now, this.records('worlds', now),
        data.kind.startsWith('item:') ? this.records('prices', now) : null))
    if (status === 201 || (flag && status === 200)) {
      const snapshot = JSON.stringify(this.list())
      for (const socket of this.ctx.getWebSockets()) {
        try { socket.send(snapshot) } catch { socket.close(1011, 'Reconnect') }
      }
    }
    if (status === 201 || status === 202) await this.scheduleCleanup()
    return status
  }

  async scheduleCleanup() {
    const { next } = this.sql.exec(`SELECT min(t) AS next FROM (
      SELECT min(expires) t FROM reports UNION ALL SELECT min(seen)+60000 FROM writes
      UNION ALL SELECT min(seen)+60000 FROM flags WHERE id NOT IN (SELECT id FROM reports))`).one()
    if (next !== null) await this.ctx.storage.setAlarm(next)
  }

  async alarm() {
    this.board.cleanup(Date.now())
    await this.scheduleCleanup()
  }

  async fetch(request) {
    const tag = await this.digest(request.headers.get('X-Network'))
    if (this.ctx.getWebSockets(tag).length >= 12 || this.ctx.getWebSockets().length >= 2000) return json(429)
    const [client, server] = Object.values(new WebSocketPair())
    this.ctx.acceptWebSocket(server, [tag])
    server.send(JSON.stringify(this.list()))
    return new Response(null, { status: 101, webSocket: client })
  }

  webSocketMessage(socket) { socket.close(1008, 'Read only') }
  webSocketClose(socket) { socket.close(1000) }
  webSocketError(socket) { socket.close(1011) }
}

function network(ip) {
  if (!ip.includes(':')) return ip
  // Cloudflare supplies a canonical IPv6 address. Group rotating addresses on the same /64.
  const [head, tail] = ip.split('::')
  const left = head ? head.split(':') : []
  const right = tail ? tail.split(':') : []
  const expanded = [...left, ...Array(8 - left.length - right.length).fill('0'), ...right]
  return expanded.slice(0, 4).join(':')
}

export default {
  async scheduled(event, env) {
    await env.FEED.getByName('community').scheduledRefresh()
  },

  async fetch(request, env) {
    const { pathname } = new URL(request.url)
    const html = pathname === '/'
    const flag = pathname === '/v1/flags'
    const stream = pathname === '/v1/live'
    const health = pathname === '/health'
    const write = request.method === 'POST'
    if (!html && !flag && !stream && !health && pathname !== '/v1/sightings') return json(404)
    if (write ? html || health || stream : request.method !== 'GET' || flag) return json(405)
    if ((write || stream) && request.headers.has('Origin')) return json(403)
    if (stream && request.headers.get('Upgrade')?.toLowerCase() !== 'websocket') return json(426)
    const peer = network(request.headers.get('CF-Connecting-IP') || 'unknown')
    const limit = stream ? env.CONNECTS : write ? env.WRITES : env.READS
    if (!(await limit.limit({ key: peer })).success) return json(429)
    const board = env.FEED.getByName('community')
    if (stream) return board.fetch('https://board/live', { headers: { Upgrade: 'websocket', 'X-Network': peer } })
    if (health) {
      const state = await board.info()
      return json(state.worlds?.fresh && state.prices?.fresh ? 200 : 503, state)
    }
    if (html) return new Response(page(await board.list(), places), {
      headers: { ...headers, 'Content-Type': 'text/html; charset=utf-8' }
    })
    if (!write) {
      const previous = request.headers.get('If-None-Match')
      const { tag, rows } = await board.snapshot(previous?.length === 40 ? previous : null)
      const responseHeaders = { ...headers, ETag: tag }
      return rows === null ? new Response(null, { status: 304, headers: responseHeaders }) :
        Response.json(rows, { headers: responseHeaders })
    }
    if (env.WRITES_PAUSED !== 'false') return json(503)
    if (request.headers.get('Content-Type')?.split(';')[0] !== 'application/json' || request.headers.has('Content-Encoding')) return json(415)
    if (!request.headers.has('Content-Length')) return json(411)
    if (Number(request.headers.get('Content-Length')) > 512) return json(413)
    let data
    try { data = await request.json() } catch { return json(400) }
    if (flag ? !data || Object.keys(data).join() !== 'id' || typeof data.id !== 'string' ||
        !/^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/.test(data.id) : !valid(data, places)) return json(400)
    const status = await board.write(data, peer, flag)
    return json(status, flag ? {} : { duplicate: status === 200 })
  }
}
