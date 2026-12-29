export const petLifetime = 30 * 86400000
export const maxPets = 50000

// A single opt-in record per name/pet digest. Never offer a directory or return the edit credential.
export async function petRequest(input) {
  if (!input || typeof input !== 'object' || Array.isArray(input)) return null
  const { op, id, token, count } = input
  const fields = Object.keys(input).length
  if (typeof id !== 'string' || !/^[a-f0-9]{64}$/.test(id)) return null
  if (op === 'lookup' && fields === 2) return { op, id }
  if (typeof token !== 'string' || !/^[a-f0-9]{64}$/.test(token)) return null
  if (!(op === 'remove' && fields === 3) &&
      !(op === 'share' && fields === 4 && Number.isInteger(count) && count >= 1 && count <= 999999999)) return null
  const bytes = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(token))
  const owner = Array.from(new Uint8Array(bytes), b => b.toString(16).padStart(2, '0')).join('')
  return { op, id, owner, count }
}

export function petAction(request, previous, full, now) {
  const { op, owner, count } = request
  if (op === 'lookup') return { status: 200, value: previous?.count ?? 0 }
  if (previous && previous.owner !== owner) return { status: 409 }
  if (op === 'remove') return { status: 200, value: 0, remove: true }
  if (!previous && full) return { status: 503 }
  return { status: 200, value: count, save: { owner, count, expires: now + petLifetime } }
}
