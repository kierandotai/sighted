# Sighted

Right-click a dragon, lucky or ninja impling, crashed star or valuable public loot stack and choose **Share sighting**. Check the prompt and confirm in game. Everyone on the feed sees the world, approximate location and age. Sighted never picks up loot or hops worlds.

![A winged messenger delivers a dragon impling sighting](docs/sighted-alert.gif)

**Release candidate.** Sighted has not yet been published on the Plugin Hub. The community feed is optional and off by default. Reports come from other players and can be inaccurate. Never bring valuables to an unfamiliar location on the strength of a report.

## In-game playtest

1. Run `.\sighted.cmd client` or use **Start Sighted.cmd** in the extracted tester ZIP. Follow [RuneLite's Jagex Accounts guide](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts) to sign in yourself.
2. Type `::sighted` to preview the top-left banner and chat alert. This works offline and never submits a report.
3. Type `::sightedfeed` and choose **Enable live feed**. The first real share also offers a join prompt. Rejoin once if you used the old playtest service. No server address or browser is needed.
4. Ask another tester on a different world to join. The latest three reports appear with `::sightedfeed`. New sightings appear in game chat by default. **Chat alerts** can be limited to your world or rare targets, or switched off. The sidebar has an independent **My world** filter.

## Incoming alerts

New reports follow **Chat alerts**. The **Sighting banner** setting offers **Animated**, **Static** or **Off**. The newest matching report appears for up to 4.8 seconds. A badge counts additional arrivals in the same refresh. Your own posts, expired sightings and the first batch after connecting stay quiet. Select **All worlds** in the sidebar to see reports outside your world.

**Live** means Sighted has a read-only connection to the community feed. **Polling** indicates HTTP fallback. **Custom** indicates a separate server. **Offline** means the latest fallback read failed. **Paused** appears while signed out.

Right-click a misleading entry in the community panel and select **Flag misleading report**. Only the report ID is submitted. Three distinct networks can hide a listing for the rest of its original lifetime. Repeated votes and votes from the reporting network do not count. If two or more reports from the same network are hidden at once, new submissions from that network pause until fewer than two remain hidden. This can affect people sharing an internet connection for up to five minutes. The panel still lists eligible sightings when a burst of messages is condensed in chat. Sighted shows at most three detailed alerts and one summary per ten-second window.

## Pet info

Right-click a pet and choose **Pet info**. The [pet card](docs/pet.png) and a private chat line show its name, how to obtain it and the drop odds when known. Inspection uses a bundled catalogue and works with the community feed off. It requires no owner setup or player lookup.

The catalogue is adapted from [Pet Info](https://github.com/microtavor5/PetInfoPlugin) under its [BSD license](src/main/resources/dev/sited/PET-DATA-LICENSE.txt). **Open OSRS Wiki** sends the pet ID to the Wiki through your browser.

[Sidebar preview](docs/sited.png) · [Landmarks](src/main/resources/dev/sited/places.csv) · [Public feed](https://sighted.kieran-ai.workers.dev/) · [Release checklist](docs/release.md)

## Community service

The [operations guide](docs/operations.md) describes monitoring and deployment. The default service is `https://sighted.kieran-ai.workers.dev`. No account is needed. Disable **Community feed** to disconnect. Changing **Feed server** redirects reads and future submissions to that operator. Existing custom servers keep their own data and policies.

The server accepts ordinary and skill-total worlds from RuneLite’s world list. It values coins directly and uses RuneLite’s price catalogue for other loot. Missing or outdated data pauses affected writes. The server cannot confirm that a sighting exists or verify a claimed quantity. Each network can submit up to four accepted reports per minute, at least four seconds apart. Reports are also subject to global limits.

## Try it on Windows

From the project directory, run `.\sighted.cmd` or double-click **sighted.cmd** to open the actual sidebar with sample data. Try **My world** to see just W420. Close and reopen the preview to reset the sample ages. This mode needs no game login and makes no requests to the feed.

For an isolated local test, run `.\sighted.cmd server`. In Sighted settings, set **Feed server** to `http://127.0.0.1:8787` and enable **Community feed** there. The in-game join prompt selects the community server.

Each launch uses a separate client JAR in `.gradle/sited-sessions`. This keeps the loaded classes consistent even when a clean build runs during a session. Restart the client to load changes.

The local build uses JDK 17 and targets Java 11 bytecode against RuneLite’s latest release. Node 24 or newer runs the local server and integration tests. No npm install is required. The Windows launcher can use an existing local JDK path saved in the ignored Gradle directory. If that temporary JDK is cleared, set JAVA_HOME to a JDK 17 installation. On other platforms use `sh gradlew preview`, `node server/feed.mjs` and `sh gradlew run`. The wrapper downloads Gradle and dependencies on first use.

## What appears

- Rare implings expire after 90 seconds. Crashed stars retain their reported tier for five minutes. Tradeable public ground loot must be worth at least 10,000 gp in total and have at least ten seconds of usable time remaining. The client checks the price locally and caps the report lifetime at 45 seconds.
- Players, followers, inventory items, maze implings, instances, Wilderness and special worlds are excluded. Use ordinary members, free or skill-total worlds. Sighted supports the main surface map and upper floors. Underground and other outlying map areas are excluded.
- On the ground floor the nearest of 59 landmarks within 64 tiles is shown, with a direction beyond 12 tiles. Elsewhere a tilde marks the centre of a 32-by-32 tile square. F1–F3 indicate upper floors.
- The public feed keeps up to 100 active entries. The same target, world and area cannot refresh a listing until it expires. Two nearby implings of the same type may be combined.
- While signed in, the stream runs with the board visible or chat alerts enabled. If it disconnects, the client retries with increasing delays. HTTP fallback polls every eight seconds with active reports, then every 10, 20 and 40 seconds on empty results. The community server skips the response body when nothing has changed. Repeated failures slow retries to about two minutes. Old reports expire locally. Failed writes are never replayed.

## Privacy and hosting

The default feed is off until you opt in. The operator and Cloudflare see your IP. Sighted uses a salted network hash for anti-abuse checks, grouping IPv6 addresses by /64. The service uses it as a connection tag while connected. The database keeps report, vote and rate-limit records for up to five minutes plus cleanup delay. There are no player names, account IDs, chat text or precise player tiles in the feed.

The client receives snapshots over `/v1/live` and uses GET `/v1/sightings` as a fallback. Confirming a share posts the target, world, approximate area, compass direction and tier. Loot includes quantity, estimated value and time remaining. A sighting can reveal your approximate whereabouts. Flags use POST `/v1/flags`. Custom servers use HTTP polling and manual sharing only. The bundled Node service is a loopback development fixture with simpler validation. Keep it private.

## Verify

Run `.\sighted.cmd verify` or run `node --test server/feed.test.mjs server/board.test.mjs` followed by `node server/verify.mjs`. The latter starts an isolated feed on a random loopback port, runs a clean Gradle build with two Java clients, then closes the listener. Plain Gradle tests skip the integration case when that port is absent.

To regenerate the sample image, run `gradlew.bat preview --args=docs/sited.png`. The preview renders Swing components with test data and a standard Java theme. RuneLite's theme may differ.

## Support and license

Use this repository’s Issues tab for feedback and privacy questions. Please omit account names, precise locations and private logs. For a suspected vulnerability, contact the repository owner privately before posting details.

Sighted is available under the [BSD 2-Clause license](LICENSE). The original pet data attribution is bundled with the plugin.
