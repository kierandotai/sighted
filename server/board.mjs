import { keyOf, lifetime, maxRows, valid } from './rules.mjs'
import { checked } from './catalog.mjs'

// SQLite operations are synchronous so admission and insertion happen in one turn.
export class Board {
  constructor(sql, places) {
    this.sql = sql
    this.places = places
    sql.exec('CREATE TABLE IF NOT EXISTS reports (id TEXT PRIMARY KEY, target TEXT UNIQUE, body TEXT, author TEXT, seen INTEGER, expires INTEGER, hidden INTEGER DEFAULT 0)')
    sql.exec('CREATE TABLE IF NOT EXISTS flags (id TEXT, peer TEXT, seen INTEGER, PRIMARY KEY(id,peer))')
    sql.exec('CREATE TABLE IF NOT EXISTS writes (peer TEXT, seen INTEGER)')
    sql.exec('CREATE INDEX IF NOT EXISTS reports_expiry ON reports(expires)')
    sql.exec('CREATE INDEX IF NOT EXISTS flags_time ON flags(seen)')
  }

  list(now) {
    return this.sql.exec('SELECT id, body, seen FROM reports WHERE expires > ? AND hidden = 0 ORDER BY seen DESC, rowid DESC LIMIT ?', now, maxRows)
      .toArray().flatMap(({ id, body, seen }) => {
        const row = JSON.parse(body)
        return valid(row, this.places) ? [{ ...row, id, ageMs: Math.max(0, now - seen) }] : []
      })
  }

  // Weak validators ignore elapsed time. The client keeps ageing its existing rows.
  snapshot(now, previous) {
    if (!this.version || now >= this.nextExpiry) {
      // Reconstruct the same validator across Durable Object hibernation. Reports are immutable.
      // For a fixed newest report, the older visible set can only shrink.
      const { newest, n, next } = this.sql.exec(`SELECT count(*) n, min(expires) AS next,
        (SELECT id FROM reports WHERE hidden = 0 AND expires > ? ORDER BY seen DESC, rowid DESC LIMIT 1) newest
        FROM reports WHERE hidden = 0 AND expires > ?`, now, now).one()
      const key = newest ? newest.replaceAll('-', '') : '0'.repeat(32)
      this.version = 'W/"' + key + '-' + String(n).padStart(3, '0') + '"'
      this.nextExpiry = next ?? Infinity
    }
    const tag = this.version
    return { tag, rows: previous === tag ? null : this.list(now) }
  }

  post(input, peer, now, worlds, prices) {
    if (!valid(input, this.places)) return 400
    const { report, status } = checked(input, worlds, prices)
    if (status) return status
    // A penalty only lasts while both independently suppressed reports are still active.
    const hidden = this.sql.exec('SELECT count(*) n FROM reports WHERE author = ? AND hidden = 1 AND expires > ?', peer, now).one().n
    if (hidden >= 2) return 429
    const target = keyOf(report)
    const prior = this.sql.exec('SELECT hidden FROM reports WHERE target = ? AND expires > ?', target, now).toArray()[0]
    if (prior) return prior.hidden ? 429 : 200
    const stats = this.sql.exec(`SELECT count(*) AS total, sum(peer = ?) AS mine,
      sum(seen > ?) AS burst, sum(peer = ? AND seen > ?) AS rapid,
      (SELECT count(*) FROM reports WHERE expires > ?) AS active FROM writes WHERE seen > ?`,
      peer, now - 10000, peer, now - 4000, now, now - 60000).one()
    if (stats.mine >= 4 || stats.rapid || stats.total >= 40 || stats.burst >= 8 || stats.active >= maxRows) return 429
    this.sql.exec('INSERT INTO writes VALUES (?,?)', peer, now)
    this.sql.exec('INSERT OR REPLACE INTO reports (id,target,body,author,seen,expires) VALUES (?,?,?,?,?,?)',
      crypto.randomUUID(), target, JSON.stringify(report), peer, now, now + lifetime(report))
    this.version = null
    return 201
  }

  flag(id, peer, now) {
    const row = this.sql.exec('SELECT author FROM reports WHERE id = ? AND expires > ? AND hidden = 0', id, now).toArray()[0]
    if (!row) return 404
    if (row.author === peer) return 403
    if (this.sql.exec('SELECT count(*) n FROM flags WHERE peer = ? AND seen > ?', peer, now - 60000).one().n >= 5) return 429
    this.sql.exec('INSERT OR IGNORE INTO flags VALUES (?,?,?)', id, peer, now)
    if (this.sql.exec('SELECT count(*) n FROM flags WHERE id = ?', id).one().n < 3) return 202
    this.sql.exec('UPDATE reports SET hidden = 1 WHERE id = ?', id)
    this.version = null
    return 200
  }

  cleanup(now) {
    this.sql.exec('DELETE FROM writes WHERE seen <= ?', now - 60000)
    this.sql.exec('DELETE FROM flags WHERE seen <= ? AND id NOT IN (SELECT id FROM reports WHERE expires > ?)', now - 60000, now)
    this.sql.exec('DELETE FROM reports WHERE expires <= ?', now)
  }
}
