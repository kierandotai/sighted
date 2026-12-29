import { DurableObject } from 'cloudflare:workers'
import csv from '../src/main/resources/dev/sited/places.csv'
import { duplicateWindow, keyOf, lifetime, maxRows, valid } from './rules.mjs'
import { page } from './page.mjs'
import { petRequest, petAction, maxPets } from './pets.mjs'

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
    this.sql.exec('CREATE TABLE IF NOT EXISTS feed (id TEXT PRIMARY KEY, report TEXT, seen INTEGER, expires INTEGER)')
    this.sql.exec('CREATE TABLE IF NOT EXISTS pets (id TEXT PRIMARY KEY, owner TEXT, count INTEGER, expires INTEGER)')
    this.sql.exec('CREATE INDEX IF NOT EXISTS pets_expiry ON pets(expires)')
  }

  async pet(request) {
    const now = Date.now()
    const { id, op } = request
    const previous = this.sql.exec('SELECT owner, count FROM pets WHERE id = ? AND expires > ?', id, now).toArray()[0]
    const full = op === 'share' && !previous && this.sql.exec('SELECT count(*) AS n FROM pets').one().n >= maxPets
    const { status, value, save, remove } = petAction(request, previous, full, now)
    if (save) {
      this.sql.exec('INSERT OR REPLACE INTO pets VALUES (?, ?, ?, ?)', id, save.owner, save.count, save.expires)
      await this.scheduleCleanup()
    }
    if (remove) this.sql.exec('DELETE FROM pets WHERE id = ?', id)
    return { status, value }
  }

  list() {
    const now = Date.now()
    return this.sql.exec('SELECT report, seen FROM feed WHERE expires > ? ORDER BY seen DESC, rowid DESC', now)
      .toArray().flatMap(({ report, seen }) => {
        const r = JSON.parse(report)
        return valid(r, places) ? [{ ...r, ageMs: Math.max(0, now - seen) }] : []
      })
  }

  async post(report) {
    const now = Date.now()
    const id = keyOf(report)
    const prior = this.sql.exec('SELECT seen FROM feed WHERE id = ?', id).toArray()[0]
    if (prior && now - prior.seen < duplicateWindow) return false
    this.sql.exec('INSERT OR REPLACE INTO feed VALUES (?, ?, ?, ?)', id, JSON.stringify(report), now, now + lifetime(report))
    this.sql.exec('DELETE FROM feed WHERE rowid IN (SELECT rowid FROM feed ORDER BY seen DESC, rowid DESC LIMIT -1 OFFSET ?)', maxRows)
    await this.scheduleCleanup()
    return true
  }

  async scheduleCleanup() {
    const { next } = this.sql.exec('SELECT min(e) AS next FROM (SELECT min(expires) e FROM feed UNION ALL SELECT min(expires) FROM pets)').one()
    if (next !== null) await this.ctx.storage.setAlarm(next)
  }

  async alarm() {
    this.sql.exec('DELETE FROM feed WHERE expires <= ?', Date.now())
    this.sql.exec('DELETE FROM pets WHERE expires <= ?', Date.now())
    await this.scheduleCleanup()
  }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url)
    const html = url.pathname === '/'
    const pet = url.pathname === '/v1/pets'
    if (!html && !pet && url.pathname !== '/v1/sightings') return json(404)
    const write = request.method === 'POST'
    if ((pet && !write) || (request.method !== 'GET' && (!write || html))) return json(405)
    if (write && request.headers.has('Origin')) return json(403)
    const peer = request.headers.get('CF-Connecting-IP') || 'unknown'
    const { success } = await (write ? env.WRITES : env.READS).limit({ key: peer })
    if (!success) return json(429)
    const board = env.FEED.getByName('playtest')
    if (!write) {
      const rows = await board.list()
      return html ? new Response(page(rows, places), {
        headers: { ...headers, 'Content-Type': 'text/html; charset=utf-8' }
      }) : json(200, rows)
    }
    if (request.headers.get('Content-Type')?.split(';')[0] !== 'application/json') return json(415)
    if (!request.headers.has('Content-Length')) return json(411)
    if (Number(request.headers.get('Content-Length')) > 512) return json(413)
    let report
    try { report = await request.json() } catch { return json(400) }
    if (pet) {
      const change = await petRequest(report)
      if (!change) return json(400)
      const { status, value } = await env.FEED.getByName('pet-counts').pet(change)
      return json(status, value)
    }
    if (!valid(report, places)) return json(400)
    const accepted = await board.post(report)
    return json(accepted ? 201 : 200, { duplicate: !accepted })
  }
}
