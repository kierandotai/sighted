// Refresh independently of player traffic. Only public RuneLite data is requested.
const base = 'https://api.runelite.net/runelite-1.13.10/'
const minute = 60000
export const sources = {
  worlds: { path: 'worlds.js', interval: 10 * minute, maxAge: 60 * minute },
  prices: { path: 'item/prices.js', interval: 60 * minute, maxAge: 24 * 60 * minute }
}

export function eligibleWorlds(data) {
  const result = new Set()
  for (const w of data.worlds) {
    if (Number.isInteger(w.id) && w.id >= 301 && w.id <= 999 && Number.isInteger(w.players) &&
        w.players >= 0 && w.players <= 2000 && Array.isArray(w.types) &&
        w.types.every(type => type === 'MEMBERS' || type === 'SKILL_TOTAL')) result.add(w.id)
  }
  return result
}

export function itemPrices(data) {
  const result = new Map()
  for (const { id, price } of data) {
    if (Number.isInteger(id) && id > 0 && id < 40000 && Number.isSafeInteger(price) && price > 0 &&
        price <= 2147483647) result.set(id, price)
  }
  return result
}

export async function download(name) {
  const response = await fetch(base + sources[name].path, {
    redirect: 'manual', signal: AbortSignal.timeout(8000),
    headers: { 'User-Agent': 'Sighted/1.0 (sighted.kieran-ai.workers.dev)' }
  })
  if (!response.ok) throw new Error('HTTP ' + response.status)
  const json = await response.json()
  const records = name === 'worlds' ? eligibleWorlds(json) : itemPrices(json)
  if (records.size < (name === 'worlds' ? 100 : 2000)) throw new Error('Incomplete catalogue')
  return [...records]
}

// A missing or stale source suspends only the writes that need it.
export function checked(report, worlds, prices) {
  if (!worlds) return { status: 503 }
  if (!worlds.has(report.world)) return { status: 422 }
  if (!report.kind.startsWith('item:')) return { report }
  const id = Number(report.kind.slice(5))
  if (id !== 995 && !prices) return { status: 503 }
  const unit = id === 995 ? 1 : prices.get(id)
  const value = unit * report.quantity
  if (!unit || !Number.isSafeInteger(value) || value < 10000 || value > 2147483647) return { status: 422 }
  return { report: { ...report, value } }
}
