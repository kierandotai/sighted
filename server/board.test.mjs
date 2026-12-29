import { test } from 'node:test'
import assert from 'node:assert/strict'
import { DatabaseSync } from 'node:sqlite'
import { Board } from './board.mjs'
import { eligibleWorlds, itemPrices, checked } from './catalog.mjs'

const worlds = new Set([301, 330, 420])
const prices = new Map([[4151, 1500000], [2, 230]])
const report = { world: 330, area: 'minew', dir: 'near', kind: 'star', tier: 6 }
const loot = { ...report, kind: 'item:4151', value: 20000000, quantity: 1, tier: 0, ttlMs: 10000 }

function setup(t) {
  const db = new DatabaseSync(':memory:')
  t.after(() => db.close())
  const sql = { exec(query, ...params) {
    const rows = db.prepare(query).all(...params)
    return { one: () => rows[0], toArray: () => rows }
  } }
  const board = new Board(sql, new Set(['minew','draynor']))
  const post = (input, peer = 'a', now = 0) => board.post(input, peer, now, worlds, prices)
  return { board, post, db }
}

test('accept only known ordinary worlds with a valid population', () => {
  const input = [
    ['MEMBERS'], ['MEMBERS','SKILL_TOTAL'], [], ['PVP'], ['BOUNTY'], ['HIGH_RISK'], ['DEADMAN'], ['UNKNOWN']
  ].map((types, i) => ({ id: 301 + i, players: 50, types }))
  input.push({ id: 310, types: [], players: -1 }, { id: 311, types: [], players: 65535 })
  assert.deepEqual([...eligibleWorlds({ worlds: input })], [301,302,303])
  assert.deepEqual([...itemPrices([{id:1,price:-1},{id:2,price:1}])], [[2,1]])
  assert.equal(checked(report, null, prices).status, 503)
  assert.equal(checked(loot, worlds, null).status, 503)
  assert.equal(checked(report, worlds, null).report, report)
})

test('world, loot threshold and valuation are checked independently of the reporter', t => {
  const { board, post } = setup(t)
  assert.equal(post({ ...report, world: 345 }), 422)
  assert.equal(post({ ...report, name: 'Nope' }), 400)
  assert.equal(post({ ...loot, kind: 'item:2' }), 422)
  assert.equal(post({ ...loot, kind: 'item:9999' }), 422)
  assert.equal(post({ ...loot, quantity: 2000000 }), 422)
  assert.equal(post(loot), 201)
  const [row] = board.list(0)
  assert.equal(row.value, 1500000)
  assert.equal(row.author, undefined)
  assert.equal(row.peer, undefined)
  assert.equal(post(loot, 'b', 9900), 200)
  assert.deepEqual(board.list(10000), [])
})

test('duplicates and flagging cannot refresh or revive a misleading report', t => {
  const { board, post } = setup(t)
  assert.equal(post(report), 201)
  const [{ id }] = board.list(0)
  assert.equal(board.flag(id, 'a', 1), 403)
  assert.equal(board.flag(id, 'b', 2), 202)
  assert.equal(board.flag(id, 'b', 3), 202)
  assert.equal(board.flag(id, 'c', 4), 202)
  assert.equal(board.list(5).length, 1)
  assert.equal(board.flag(id, 'd', 6), 200)
  assert.deepEqual(board.list(7), [])
  assert.equal(post(report, 'b', 60000), 429)
  assert.equal(post(report, 'b', 300000), 201)
  assert.equal(board.flag(id, 'b', 300001), 404)
  assert.notEqual(board.list(300001)[0].id, id)
})

test('one network cannot bypass rate limits by expiring short loot', t => {
  const { board, post, db } = setup(t)
  for (let i = 0; i < 4; i++) {
    const now = i * 11000
    board.cleanup(now)
    assert.equal(post(loot, 'same', now), 201)
    assert.equal(post(report, 'same', now + 100), 429)
  }
  board.cleanup(45000)
  assert.equal(post(report, 'same', 45000), 429)
  assert.equal(post(report, 'other', 45000), 201)
  assert.equal(post({ ...report, area:'draynor' }, 'same', 60001), 201)
  board.cleanup(400000)
  for (const table of ['reports', 'writes', 'flags'])
    assert.equal(db.prepare('SELECT count(*) n FROM ' + table).get().n, 0)
})

test('distributed bursts are bounded and the board remains readable', t => {
  const { board, post } = setup(t)
  const next = i => ({ ...report, area: 'g' + (20+i) + '-75-0' })
  for (let i = 0; i < 40; i++) assert.equal(post(next(i), String(i), Math.floor(i/8)*10000), 201)
  assert.equal(post(next(41), 'other', 50000), 429)
  assert.equal(board.list(50000).length, 40)
  assert.equal(post(next(41), 'other', 60000), 201)
})

test('a single network cannot flag more than five reports per minute', t => {
  const { board, post } = setup(t)
  for (let i = 0; i < 8; i++) assert.equal(post({ ...report, area:'g'+(20+i)+'-75-0' }, String(i)), 201)
  assert.equal(post(report, 'extra'), 429)
  const rows = board.list(0)
  for (const {id} of rows.slice(0,5)) assert.equal(board.flag(id, 'visitor', 0), 202)
  assert.equal(board.flag(rows[5].id, 'visitor', 1), 429)
  assert.equal(board.flag(rows[5].id, 'visitor', 60001), 202)
})

test('conditional reads avoid scanning the board and invalidate on every visible change', t => {
  const { board, post } = setup(t)
  const empty = board.snapshot(0)
  assert.deepEqual(empty.rows, [])
  assert.equal(board.snapshot(1, empty.tag).rows, null)
  assert.equal(post(loot), 201)
  const first = board.snapshot(2, empty.tag)
  assert.equal(first.rows.length, 1)
  assert.equal(first.tag.length, 40)
  const reloaded = new Board(board.sql, board.places)
  assert.equal(reloaded.snapshot(9000, first.tag).rows, null)
  assert.equal(board.snapshot(9999, first.tag).rows, null)
  const expired = board.snapshot(10000, first.tag)
  assert.deepEqual(expired.rows, [])
  assert.equal(post(report, 'b', 11000), 201)
  const second = board.snapshot(11001, expired.tag)
  for (const network of ['c','d','e']) board.flag(second.rows[0].id, network, 11002)
  assert.deepEqual(board.snapshot(11003, second.tag).rows, [])
})

test('two suppressed reports pause the author until the first expires', t => {
  const { board, post } = setup(t)
  for (const [entry,now] of [[report, 0], [loot, 5000]]) {
    assert.equal(post(entry, 'a', now), 201)
    const [{ id }] = board.list(now)
    for (const peer of ['b','c','d']) board.flag(id, peer, now)
  }
  const other = { ...report, area: 'draynor' }
  assert.equal(post(other, 'a', 10000), 429)
  assert.equal(post(other, 'a', 15000), 201)
})
