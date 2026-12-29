// Run the Java clients against a fresh, ephemeral feed. Never touch a running community.
import { spawn } from 'node:child_process'
import { once } from 'node:events'
import { fileURLToPath } from 'node:url'
import { createFeed } from './feed.mjs'

const server = createFeed().listen(0, '127.0.0.1')
await once(server, 'listening')
try {
  const win = process.platform === 'win32'
  const child = spawn(win ? 'cmd.exe' : 'sh', win
    ? ['/d', '/c', 'gradlew.bat clean build']
    : ['gradlew', 'clean', 'build'], {
    cwd: fileURLToPath(new URL('../', import.meta.url)),
    env: { ...process.env, SITED_TEST_PORT: String(server.address().port) },
    stdio: 'inherit', windowsHide: true
  })
  const [code] = await once(child, 'exit')
  process.exitCode = code ?? 1
} finally {
  server.close()
}
