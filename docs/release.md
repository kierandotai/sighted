# Sighted release checklist

## Test with a friend

Use the same Sighted playtest package on both machines. Each tester needs JDK 17 for the development launcher. Extract the ZIP, read START HERE.txt and launch the developer client. Complete sign-in personally.

1. Join different ordinary worlds. Each tester types `::sightedfeed`, enables the public feed if prompted, selects **All worlds** in the sidebar and checks for **Live**. Set chat alerts to **All worlds** too.
2. Let the first refresh finish before sharing. Existing reports appear in the panel without triggering a new chat alert.
3. Find an actual crashed star and right-click **Share sighting**. Confirm the prompt after checking the target. It lasts five minutes, leaving more time to compare screens than an impling or loot. Check for a share confirmation on the sender and one animated banner plus the matching world, tier and area in the receiver's chat and sidebar on the next update. No world hop is needed.
4. Select **My world** on the receiver. Check the other-world count, switch back and check expiry. Reverse sender and receiver. Confirm trees have no Sighted menu. Keep synthetic reports off the shared feed.
5. Repeat with eligible public ground loot and a rare impling when available. Record approximate delivery delay and whether enough time remained to act. Avoid recording names, precise player positions or account details.
6. Use `::sighted` without the feed. Check the **TEST** badge, animated and static display, and the Off setting. Confirm that your own shares do not trigger a banner.
7. Inspect your own pet and another player’s pet with the feed off. Check the name, method and odds in the panel and local chat. Check the Wiki link and **Back to sightings**.

## Before opening the feed to a wider audience

- [ ] Review the manual share menu with RuneLite maintainers, especially loot. Explain that a share posts to Sighted and performs no game action. Keep player and pet identity out of the feed. Preserve the disabled default and make the in-game consent path as explicit as the configuration warning. Review the public data and retention disclosures with testers.
- [x] Check world eligibility and recompute loot values server-side. Verify duplicate handling, per-network and global quotas, flag voting, write suspension and expiry.
- [x] Isolate the community service from the playtest. Require fresh consent for the new origin. Exercise streaming, fallback and the 100-reader test. See [operations](operations.md).
- [x] Verify conditional reads, local expiry and a temporary pause for repeated misleading reports. Rehearse a compatible code rollback on an isolated SQLite board with active and hidden reports.
- [ ] Check request volume, latency and capacity during a limited rollout. Run the production probe and review scheduled refreshes and errors in the Worker dashboard.
- [ ] Run the checks above on two independent machines. Exercise world changes, logout, rejoining, disabling the feed, slow connections, outages, request throttling and a clean RuneLite profile. Verify opting out stops reads and writes. Check the effect of chat filters and the pet panel on new alerts.

## Plugin Hub submission

- [x] Include the BSD 2-Clause license, preserve the existing pet data attribution and add an original 48 × 48 icon.
- [x] Set `build=standard`, target Java 11 and use RuneLite’s latest release. Build locally with the standard template and check the packaged resources. The Hub runs its own checks after submission.
- [x] Document opt-in, the public service, manual shares, offline pet inspection and optional Wiki links.
- [ ] Publish the reviewed commit to a public GitHub repository and verify the support channel.
- [x] Review the local candidate against [Jagex's guidelines](https://secure.runescape.com/m=news/third-party-client-guidelines?oldschool=1), [RuneLite's feature restrictions](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features) and [template guidance](https://github.com/runelite/example-plugin/blob/master/AGENTS.md). The draft describes external requests, safeguards and AI assistance. The share menu opens a local prompt. Confirming sends an external report without sending a game action. Maintainer review is still outstanding.
- [ ] Follow the [Plugin Hub instructions](https://github.com/runelite/plugin-hub#submitting-a-plugin). Submit a manifest in `plugins/sighted` pointing to the repository and full commit hash. Resolve automated checks and reviewer comments. After merge and publication, verify installation from a clean standard RuneLite client and repeat the cross-world test.
