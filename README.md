# Sighted

Right-click a dragon, lucky or ninja impling, crashed star or valuable public loot stack and choose **Share sighting**. Everyone on the feed sees the world, approximate location and age. Sighted never picks up loot or hops worlds.

![A winged messenger delivers a dragon impling sighting](docs/sighted-alert.gif)

**Playtest build.** Sighted has not yet been published on the Plugin Hub. The community feed is optional and off by default. Reports come from other players and can be inaccurate. Never bring valuables to an unfamiliar location on the strength of a report.

## In-game playtest

1. Run `.\sighted.cmd client` or use **Start Sighted.cmd** in the extracted tester ZIP. Follow [RuneLite's Jagex Accounts guide](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts) to sign in yourself.
2. Type `::sighted` to preview the top-left banner and chat alert. Right-click a tree and choose **Test sighting** for a private chat check. Both work offline.
3. Type `::sightedfeed` and choose **Enable live feed**. The first real share also offers a join prompt. No server address or browser is needed.
4. Ask another tester on a different world to join. The latest three reports appear with `::sightedfeed`. New sightings appear in game chat by default. **Chat alerts** can be limited to your world or rare targets, or switched off. The sidebar has an independent **My world** filter.

## Incoming alerts

New reports follow **Chat alerts**. The **Sighting banner** setting offers **Animated**, **Static** or **Off**. The newest matching report appears for up to 4.8 seconds. A badge counts additional arrivals in the same refresh. Your own posts, expired sightings and the first batch after connecting stay quiet. Select **All worlds** in the sidebar to see reports outside your world.

The **Live** badge means the public playtest service responded. **Custom** indicates a different server, including localhost. **Offline** means the last read failed. Earlier builds used the name Sited. The old commands `::sited` and `::sitedfeed` still work. The internal settings group and service address are unchanged.

## Pet info

Right-click a pet and select **Pet info** for the acquisition method, odds and any known count at the drop. The [owner card](docs/pet-owner.png) has controls for saving and sharing your own count.

- **New drops.** Sighted watches local game messages while enabled. For a supported encounter, it pairs the kill or completion count with the matching new collection-log entry, or a first-pet message and a matching new follower. Keep kill count and collection log chat notifications enabled. Conflicting signals, duplicate notifications and later drops cannot replace a saved count.
- **Existing pets.** Take out your pet and select **Enter count** on its card. Enter the number at acquisition in the private prompt. **Edit count** replaces the record with a manual entry. **Clear count** asks for confirmation. Sighted never estimates a drop count from current totals or odds.
- **Share once.** Choose **Share on Sighted** on your own pet and confirm. Other players can look it up for 30 days. Choose **Stop sharing** to remove the public copy early. Do this before editing the count or changing character names. Re-share after editing. Your saved count stays private until you choose to share it.
- **Inspect a pet.** Right-click → **Pet info** → [Enable pet lookup](docs/pet.png) and confirm once. Future inspections automatically check for a [shared count](docs/pet-reported.png) if the game identifies the owner. No party or chat is required. Disable **Look up pet counts** in Sighted settings to stop future lookups.

A saved record belongs to the current character in RuneLite profile configuration. Normal RuneLite profile sync settings apply. Forms grouped together in the catalogue share a record. The [supported encounters](src/main/java/dev/sited/PetDrops.java) include Kraken, Zulrah, Vorkath and the Gauntlet. Automatic capture needs matching evidence within four game ticks. Some pets, including many skilling pets, have no usable count message. Missed or historical drops stay **Unknown** until entered.

Your own record is labeled **Auto-captured** or **Entered by you**. Other players see **Shared count · Unverified**. Sighted cannot authenticate a RuneScape display name, validate a claimed count or follow a rename. An incorrect first claim or reused name may produce a misleading result. A separate random removal key saved with that character protects an existing share from changes by other clients. If you lose the profile, the share will expire. If a request times out, use **Stop sharing** to remove any public copy before trying again. Already displayed counts and local chat lines can remain visible.

The optional pet service always uses the Sighted playtest server, independently of the community feed and any custom feed server. It sees your IP. A lookup sends only the operation and a SHA-256 digest of the normalized name and pet family via HTTPS POST to `/v1/pets`. Anyone who knows the name and pet can compute this digest. Publishing adds the count and a random management key. Removal sends the digest and key. The service stores the digest, count, hash of the key and expiry. It provides no list of players. Sighted never sends chat, world or location to the pet service. It ignores public and party chat when reading counts.

The catalogue is adapted from [Pet Info](https://github.com/microtavor5/PetInfoPlugin) under its [BSD license](src/main/resources/dev/sited/PET-DATA-LICENSE.txt). **Open OSRS Wiki** sends the pet ID to the Wiki through your browser. Pet counts never appear on the sightings feed.

[Sidebar preview](docs/sited.png) · [Landmarks](src/main/resources/dev/sited/places.csv) · [Public playtest viewer](https://sited-test-1dd011e640.kieran-ai.workers.dev/) · [Release checklist](docs/release.md)

## Community service

The Sighted playtest runs on Cloudflare at `https://sited-test-1dd011e640.kieran-ai.workers.dev/v1/sightings` with no sign-in or membership check. Disable **Community feed** to stop requests. Selecting a custom server while connected directs requests to that operator. Anyone who knows it can read or post. The service receives IP addresses for rate limiting. The database stores only sightings and times. Expired sightings are excluded immediately and a scheduled cleanup removes old rows. The service uses a dedicated Cloudflare Worker and one SQLite-backed Durable Object. The public feed does not relay the local feed.

## Try it on Windows

From the project directory, run `.\sighted.cmd` or double-click **sighted.cmd** to open the actual sidebar with sample data. Try **My world** to see just W420. Close and reopen the preview to reset the sample ages. This mode needs no game login and makes no requests to the feed.

For an isolated local test, run `.\sighted.cmd server`. In Sighted settings, set **Feed server** to `http://127.0.0.1:8787` and enable **Community feed** there. The in-game join prompt selects the live playtest server.

Each launch uses a separate client JAR in `.gradle/sited-sessions`. This keeps the loaded classes consistent even when a clean build runs during a session. Restart the client to load changes.

The local build uses JDK 17 and targets Java 11 bytecode against RuneLite’s latest release. Node 22 or newer runs the local server and integration tests. No npm install is required. The Windows launcher can use an existing local JDK path saved in the ignored Gradle directory. If that temporary JDK is cleared, set JAVA_HOME to a JDK 17 installation. On other platforms use `sh gradlew preview`, `node server/feed.mjs` and `sh gradlew run`. The wrapper downloads Gradle and dependencies on first use.

## What appears

- Rare implings expire after 90 seconds. Crashed stars retain their reported tier for five minutes. Tradeable public ground loot must be worth at least 10,000 gp in total and have at least ten seconds of usable time remaining. The client checks the price locally and caps the report lifetime at 45 seconds.
- Players, followers, inventory items, maze implings, instances, Wilderness and special worlds are excluded. Use ordinary members, free or skill-total worlds. Sighted supports the main surface map and upper floors. Underground and other outlying map areas are excluded.
- On the ground floor the nearest of 59 landmarks within 64 tiles is shown, with a direction beyond 12 tiles. Elsewhere a tilde marks the centre of a 32-by-32 tile square. F1–F3 indicate upper floors.
- The feed keeps up to 100 entries. A repeat report with the same type, world and landmark refreshes that row after a ten-second duplicate window. Two separate implings of the same type near the same landmark can be combined. A moving impling crossing a landmark boundary can produce two rows.
- The feed refreshes every five seconds with the panel open or with chat alerts enabled while playing. During an outage it shows the last successful update, retries reads every ten seconds and keeps expiring stale rows. Failed posts are never queued for later.

## Privacy and hosting

The community feed is off by default. It uses a GET for the full feed and a POST only on an explicit sighting share. The destination sees your IP. A report contains a category and game ID or special target code, world, landmark or coarse map square, compass direction and tier. Loot also includes quantity, estimated value and a time limit. Names come from local game definitions. A sighting can reveal your approximate whereabouts. Use a server you trust.

The Node service binds to loopback. For a private group, run one instance behind a trusted HTTPS reverse proxy, route `/v1/sightings` to it, and configure the same HTTPS origin in each client. The prototype uses a single in-memory board and drops it on restart. A network peer is limited to 12 write attempts per minute. A reverse proxy counts as one peer, so configure per-client limits at the edge and adapt the aggregate limit before scaling. The server stores no player profiles and keeps rate-limit entries in memory for about a minute. Check proxy logging separately.

Sighted is in playtest and has no Plugin Hub release. Reports are unverified. A custom client can fabricate plausible sightings. Wider rollout needs stronger abuse controls, review of landmark coverage and in-game testing. Check [Jagex guidelines](https://secure.runescape.com/m=news/third-party-client-guidelines?oldschool=1) and [RuneLite's template guidance](https://github.com/runelite/example-plugin/blob/master/AGENTS.md) before seeking Hub review. The build JAR is a development artifact.

## Verify

Run `.\sighted.cmd verify` or run `node --test server/feed.test.mjs` followed by `node server/verify.mjs`. The latter starts an isolated feed on a random loopback port, runs a clean Gradle build with two Java clients, then closes the listener. Plain Gradle tests skip the integration case when that port is absent.

To regenerate the sample image, run `gradlew.bat preview --args=docs/sited.png`. The preview renders Swing components with test data and a standard Java theme. RuneLite's theme may differ.

## Support and license

Use this repository’s Issues tab for feedback and privacy questions. Please omit account names, precise locations and private logs. For a suspected vulnerability, contact the repository owner privately before posting details.

Sighted is available under the [BSD 2-Clause license](LICENSE). The original pet data attribution is bundled with the plugin.
