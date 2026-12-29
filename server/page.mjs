function location(row, places) {
  if (places.has(row.area)) return (row.dir === 'near' ? '' : row.dir + ' of ') + places.get(row.area)
  const [x, y, floor] = row.area.slice(1).split('-').map(Number)
  return '~' + (32 * x + 16) + ', ' + (32 * y + 16) + (floor ? ' · F' + floor : '')
}

function label(row) {
  if (row.tier) return 'Crashed star · T' + row.tier
  if (!row.kind.includes(':')) return row.kind[0].toUpperCase() + row.kind.slice(1) + ' impling'
  const id = row.kind.split(':')[1]
  const name = id === '995' ? 'Coins' : 'Item #' + id
  return row.quantity.toLocaleString('en-US') + ' × ' + name
}

export function page(rows, places) {
  const cards = rows.map(r => `<article>
    <div><b>W${r.world}</b><span>${Math.floor(r.ageMs / 1000)}s ago</span></div>
    <h2>${label(r)}</h2>${location(r, places)}</article>`).join('')
  return `<!doctype html><html lang="en"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta http-equiv="refresh" content="5"><title>Sighted · All worlds</title>
<style>
body{background:#202225;color:#c4cbd3;font:16px/1.5 system-ui;margin:0 auto;max-width:540px;padding:32px 20px}
h1{color:#ffca72;font-size:32px;margin:0}h2{color:#f3efe6;font-size:19px;margin:6px 0 0}
header,div{display:flex;justify-content:space-between;align-items:center}
header{margin-bottom:24px}article,section{padding:16px 20px;border-radius:10px;background:#303338;margin:10px 0}
div,footer{font-size:14px}b{color:#83dfbf}footer{margin-top:24px}strong{color:#f3efe6}
</style><header><h1>✦ Sighted</h1>All worlds</header><main>
${cards || '<section><strong>No recent sightings</strong><br>In RuneLite, share a rare impling, a crashed star or valuable public loot.</section>'}
</main><footer>Reports refresh every 5 seconds. Stars stay listed for 5 minutes, rare implings for 90 seconds and loot for up to 45 seconds.
<p>Type <strong>::sightedfeed</strong> in RuneLite to connect. Right-click a tree and choose <strong>Test sighting</strong> for a private practice message.</p>
Anyone with the address can read or submit a report. Sharing reveals a world and approximate location.</footer></html>`
}
