import { test } from 'node:test'
import assert from 'node:assert/strict'
import { once } from 'node:events'
import { createFeed } from './feed.mjs'

const impling = { kind: 'dragon', tier: 0, area: 'draynor', dir: 'E', world: 420 }
const star = { kind: 'star', tier: 6, area: 'minew', dir: 'near', world: 330 }

async function fixture(t) {
  let now = 0
  const server = createFeed(() => now).listen(0, '127.0.0.1')
  await once(server, 'listening')
  t.after(() => server.close())
  const url = 'http://127.0.0.1:' + server.address().port + '/v1/sightings'
  const read = async () => (await fetch(url)).json()
  const write = async (report, headers = {}) => (await fetch(url, {
    method: 'POST', headers: { 'Content-Type': 'application/json', ...headers },
    body: typeof report === 'string' ? report : JSON.stringify(report)
  })).status
  const pets = async body => {
    const response = await fetch(url.replace('/sightings', '/pets'), {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body)
    })
    return [response.status, await response.json()]
  }
  return { read, write, pets, at: ms => { now = ms } }
}

test('world and area stay separate, latest first, no duplicate age reset', async t => {
  const { read, write, at } = await fixture(t)
  assert.deepEqual(await read(), [])
  assert.equal(await write(impling), 201)
  at(9000)
  assert.equal(await write({ ...impling, dir: 'N' }), 200)
  assert.deepEqual(await read(), [{ ...impling, ageMs: 9000 }])
  assert.equal(await write({ ...impling, world: 421 }), 201)
  assert.equal(await write({ ...impling, area: 'var' }), 201)
  at(10000)
  assert.equal(await write({ ...impling, dir: 'W' }), 201)
  const rows = await read()
  assert.equal(rows.length, 3)
  assert.deepEqual(rows[0], { ...impling, dir: 'W', ageMs: 0 })
})

test('exact age cutoffs and latest star tier', async t => {
  const { read, write, at } = await fixture(t)
  await write(impling)
  await write(star)
  at(89999)
  assert.equal((await read()).length, 2)
  at(90000)
  assert.deepEqual(await read(), [{ ...star, ageMs: 90000 }])
  await write({ ...star, tier: 5 })
  at(389999)
  assert.deepEqual(await read(), [{ ...star, tier: 5, ageMs: 299999 }])
  at(390000)
  assert.deepEqual(await read(), [])
})

test('rejects invalid, oversized, cross-origin and identifying submissions', async t => {
  const { read, write } = await fixture(t)
  for (const patch of [{ kind: 'player' }, { name: 'abc' }, { world: 0 }, { dir: 'somewhere' },
    { area: 'other' }, { ageMs: 10 }, { tier: 1 }, { kind: 'star' }])
    assert.equal(await write({ ...impling, ...patch }), 400)
  assert.equal(await write('{'), 400)
  assert.equal(await write('x'.repeat(513)), 413)
  assert.equal(await write(impling, { Origin: 'https://example.org' }), 403)
  assert.equal(await write(impling, { 'Content-Type': 'text/plain' }), 415)
  assert.deepEqual(await read(), [])
})

test('limits writes for a minute without blocking reads', async t => {
  const { read, write, at } = await fixture(t)
  for (let i = 0; i < 12; i++) assert.equal(await write({ ...star, world: 310 + i }), 201)
  assert.equal(await write(impling), 429)
  assert.equal((await read()).length, 12)
  at(60000)
  assert.equal(await write(impling), 201)
})

test('only rare targets and qualifying public loot have a wire format', async t => {
  const { read, write, at } = await fixture(t)
  const loot = { ...impling, kind: 'item:995', quantity: 12000, value: 12000, ttlMs: 18000, area: 'g96-101-1', dir: 'near' }
  assert.equal(await write(loot), 201)
  for (const kind of ['npc:1', 'object:1', 'item:1', 'player:1'])
    assert.equal(await write({ ...impling, kind }), 400)
  for (const patch of [{ value: 9999 }, { ttlMs: 46000 }, { ttlMs: 0 }, { area: 'g96-110-0' }, { quantity: 1 }])
    assert.equal(await write({ ...loot, ...patch }), 400)
  assert.equal((await read()).length, 1)
  at(18000)
  assert.equal((await read()).length, 0)
})

test('pet shares expire after 30 days, cannot be listed and never touch sightings', async t => {
  const { pets, read, at } = await fixture(t)
  const id = '1'.repeat(64)
  const token = 'a'.repeat(64)
  const share = { op: 'share', id, token, count: 123 }
  const lookup = { op: 'lookup', id }
  assert.deepEqual(await pets(share), [200, 123])
  assert.deepEqual(await read(), [])
  assert.deepEqual(await pets({ ...share, token: 'b'.repeat(64), count: 456 }), [409, {}])
  assert.deepEqual(await pets({ op: 'remove', id, token: 'b'.repeat(64) }), [409, {}])
  at(30 * 86400000 - 1)
  assert.deepEqual(await pets(lookup), [200, 123])
  at(30 * 86400000)
  assert.deepEqual(await pets(lookup), [200, 0])
  assert.deepEqual(await pets({ ...share, token: 'b'.repeat(64) }), [200, 123])
})

test('pet endpoint rejects raw names, extra fields, invalid counts and missing credentials', async t => {
  const { pets } = await fixture(t)
  const id = '1'.repeat(64)
  const share = { op: 'share', id, token: 'a'.repeat(64), count: 123 }
  for (const bad of [{ op: 'lookup' }, { op: 'lookup', id, name: 'Example' }, { ...share, id: 'Example' },
    { ...share, count: -1 }, { ...share, count: '456' }, { ...share, count: 1e9 }, { ...share, world: 330 },
    { op: 'remove', id }, { ...share, token: null }, null])
    assert.deepEqual(await pets(bad), [400, {}])
  assert.deepEqual(await pets({ op: 'lookup', id }), [200, 0])
})
