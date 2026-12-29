const directions = new Set(['near', 'N', 'NE', 'E', 'SE', 'S', 'SW', 'W', 'NW'])
const kinds = new Set(['dragon', 'lucky', 'ninja', 'star'])

function validTarget(r) {
  if (Object.keys(r).some(key => !/^[a-zA-Z]+$/.test(key))) return false
  const keys = Object.keys(r).sort().join()
  if (kinds.has(r.kind)) return keys === 'area,dir,kind,tier,world' &&
    (r.kind === 'star' ? r.tier >= 1 && r.tier <= 9 : r.tier === 0)
  if (keys !== 'area,dir,kind,quantity,tier,ttlMs,value,world' || typeof r.kind !== 'string') return false
  const item = /^item:([1-9][0-9]{0,4})$/.exec(r.kind)
  return item && Number(item[1]) < 40000 && r.tier === 0 &&
    Number.isInteger(r.quantity) && r.quantity > 0 && r.quantity <= 2147483647 &&
    Number.isSafeInteger(r.value) && r.value >= 10000 && r.value <= 2147483647 && (item[1] !== '995' || r.value === r.quantity) &&
    Number.isInteger(r.ttlMs) && r.ttlMs >= 10000 && r.ttlMs <= 45000
}

function validArea(area, dir, places) {
  if (places.has(area)) return true
  const grid = typeof area === 'string' && /^g([1-9]\d{0,2})-([1-9]\d{0,2})-[0-3]$/.exec(area)
  if (!grid || dir !== 'near') return false
  const x = Number(grid[1]), y = Number(grid[2])
  return x >= 16 && x < 128 && y >= 64 && y < 128 && !(x >= 92 && x < 106 && y >= 110)
}

export function valid(r, places) {
  return r && typeof r === 'object' && !Array.isArray(r) && validTarget(r) &&
    Number.isInteger(r.world) && r.world >= 301 && r.world <= 999 &&
    validArea(r.area, r.dir, places) && directions.has(r.dir) && Number.isInteger(r.tier)
}

export const keyOf = r => [r.world, r.kind, r.area].join('/')
export const lifetime = r => r.ttlMs ?? (r.kind === 'star' ? 300000 : 90000)
export const duplicateWindow = 10000
export const maxRows = 100
