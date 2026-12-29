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

Right-click a pet and select **Pet info** to see how to get it and its drop odds. With your pet out, type `pet 123` in public chat to share that it took 123 attempts. Replace 123 with your count. This is a public statement, and entering it does not retrieve a kill count. `pet123` and `pet 1,234` work too. The owner can use an ordinary game client. Anyone nearby can read the message.

Sighted matches the speaker to a single visible follower. You can open the [pet card](docs/pet.png) before or after the reply while that follower remains nearby. The card shows **Unknown** until there is a matching reply. A [reported count](docs/pet-reported.png) is the owner’s own statement of how many attempts it took to get the pet. Sighted never infers it from odds or current totals. Owners using Sighted get a private confirmation after a successful match. The plugin forgets the cached reply when the follower despawns or you log out, hop worlds or disable the plugin. A card already on screen can still show the last count. The public chat message remains subject to normal game chat behavior.

The catalogue is adapted from [Pet Info](https://github.com/microtavor5/PetInfoPlugin) under its [BSD license](src/main/resources/dev/sited/PET-DATA-LICENSE.txt). **Open OSRS Wiki** sends the pet ID to the Wiki through your browser. The community service receives no pet details, names or chat text from Sighted.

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

Sharing is off by default. The plugin sends a GET for the full feed and a POST only on an explicit share. The destination sees your IP. A report contains a category and game ID or special target code, world, landmark or coarse map square, compass direction and tier. Loot also includes quantity, estimated value and a time limit. Names come from local game definitions. A sighting can reveal your approximate whereabouts. Use a server you trust.

The Node service binds to loopback. For a private group, run one instance behind a trusted HTTPS reverse proxy, route `/v1/sightings` to it, and configure the same HTTPS origin in each client. The prototype uses a single in-memory board and drops it on restart. A network peer is limited to 12 write attempts per minute. A reverse proxy counts as one peer, so configure per-client limits at the edge and adapt the aggregate limit before scaling. The server stores no player profiles and keeps rate-limit entries in memory for about a minute. Check proxy logging separately.

Sighted is in playtest and has no Plugin Hub release. Reports are unverified. A custom client can fabricate plausible sightings. Wider rollout needs stronger abuse controls, review of landmark coverage and in-game testing. Check [Jagex guidelines](https://secure.runescape.com/m=news/third-party-client-guidelines?oldschool=1) and [RuneLite's template guidance](https://github.com/runelite/example-plugin/blob/master/AGENTS.md) before seeking Hub review. The build JAR is a development artifact.

## Verify

Run `.\sighted.cmd verify` or run `node --test server/feed.test.mjs` followed by `node server/verify.mjs`. The latter starts an isolated feed on a random loopback port, runs a clean Gradle build with two Java clients, then closes the listener. Plain Gradle tests skip the integration case when that port is absent.

To regenerate the sample image, run `gradlew.bat preview --args=docs/sited.png`. The preview renders Swing components with test data and a standard Java theme. RuneLite's theme may differ.

## Support and license

Use this repository’s Issues tab for feedback and privacy questions. Please omit account names, precise locations and private logs. For a suspected vulnerability, contact the repository owner privately before posting details.

Sighted is available under the [BSD 2-Clause license](LICENSE). The original pet data attribution is bundled with the plugin.
