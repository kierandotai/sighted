import { cpSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('../', import.meta.url))
const out = resolve(root, 'build/testers/Sighted')
const origin = 'https://sighted.kieran-ai.workers.dev'
mkdirSync(out, { recursive: true })
for (const path of [
  'LICENSE', 'gradlew', 'gradlew.bat', 'gradle/wrapper', 'settings.gradle', 'runelite-plugin.properties',
  'src/main', 'src/test/java/dev/sited/DevClient.java'
]) cpSync(resolve(root, path), resolve(out, path), { recursive: true })
const gradle = readFileSync(resolve(root, 'build.gradle'), 'utf8')
  .split("tasks.register('preview'")[0].replace(/^ +testImplementation '(?:junit|org.mockito).*\n/gm, '')
writeFileSync(resolve(out, 'build.gradle'), gradle)
writeFileSync(resolve(out, 'Start Sighted.cmd'), '@echo off\r\ncd /d "%~dp0"\r\ncall gradlew.bat run\r\nif errorlevel 1 pause\r\n')
writeFileSync(resolve(out, 'START HERE.txt'), `Sighted | Cross-world playtest

To report in RuneLite
1. Extract the whole ZIP. Review the source and only run code you trust.
2. Install JDK 17 if needed. Set JAVA_HOME to its installation directory.
3. On Windows double-click Start Sighted.cmd. On macOS or Linux run sh gradlew run.
   The Gradle wrapper downloads the build tools and RuneLite dependencies.
4. In the developer client use the Jagex Accounts sidebar to sign in yourself.
   https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts
5. Type ::sighted for a private preview of the flying alert. This never posts a report.
6. Type ::sightedfeed in game and choose Enable live feed. You can also join on first share.
   Rejoin once if you used the old playtest service. No browser setup is needed.
7. Right-click a dragon, lucky or ninja impling, crashed star or public loot stack worth
   at least 10,000 gp and choose Share sighting. Confirm the public report in game.
   Friends can use ::sightedfeed from any world. Right-click a report to flag it as misleading.
   Select All worlds in the Sighted sidebar to see other worlds. Chat filters are separate.
   The Sighting banner setting lets you choose Animated, Static or Off for incoming chat alerts.
8. Right-click a pet and choose Pet info to see its name, how to obtain it and the drop odds.
   This works offline. Open OSRS Wiki opens the pet entry in your browser.

The feed is public and unverified. Never bring valuables based on a report.
The server sees your IP. Temporary network hashes limit abuse and duplicate flags.
Flags send only the report ID. Reports reveal a world, target and approximate
location. Reports expire after 90 seconds for implings, five minutes for stars and at most
45 seconds for loot. Turn off Community feed to disconnect from ${origin}.
`)
console.log(out)
