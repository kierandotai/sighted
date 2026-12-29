# Sighted release checklist

## Test with a friend

Use the same Sighted playtest package on both machines. Each tester needs JDK 17 for the development launcher. Extract the ZIP, read START HERE.txt and launch the developer client. Complete sign-in personally.

1. Join different ordinary worlds. Each tester types `::sightedfeed`, enables the public feed if prompted, selects **All worlds** in the sidebar and checks for **Live**. Set chat alerts to **All worlds** too.
2. Let the first refresh finish before sharing. Existing reports appear in the panel without triggering a new chat alert.
3. Find an actual crashed star and right-click **Share sighting**. It lasts five minutes, leaving more time to compare screens than an impling or loot. Check for a share confirmation on the sender and one animated banner plus the matching world, tier and area in the receiver's chat and sidebar on the next refresh. No world hop is needed.
4. Select **My world** on the receiver. Check the other-world count, switch back and check expiry. Reverse sender and receiver. Confirm a tree test stays private. Keep synthetic reports off the shared feed.
5. Repeat with eligible public ground loot and a rare impling when available. Record approximate delivery delay and whether enough time remained to act. Avoid recording names, precise player positions or account details.

6. Use `::sighted` without the feed. Check the **TEST** badge, animated and static display, and the Off setting. Confirm that your own shares do not trigger a banner.
7. Inspect a pet with the feed off. Enable pet lookup once. An unshared pet should show no count. Public chat and party chat must have no effect.
8. On the owner’s profile, save a real existing count. Reopen after a hop and confirm it survives. A different character must have a separate record. Verify nothing was published.
9. With the owner’s consent, choose **Share on Sighted** and confirm. From the second client, inspect that pet without joining a party. Check the shared count and unverified label. Choose **Stop sharing** and inspect again. Confirm the public result is gone and the local count remains. Check name changes, delayed replies and lookup opt-out.
10. On a supported first drop, compare the count to the game message and verify the saved record. Leave the entry unknown when there is no matching evidence.

## Before opening the feed to a wider audience

- [ ] Review opt-in pet lookups with RuneLite maintainers. Assess first-claim abuse, name reuse, hash guessability and lost removal keys. Retain the unverified label and offer a dispute path before broader rollout.

- [ ] Review the manual share menu with RuneLite maintainers, especially loot. Explain that a share posts to Sighted and performs no game action. Keep player and pet identity out of the feed. Preserve the disabled default and make the in-game consent path as explicit as the configuration warning. Review the public data and retention disclosures with testers.
- [ ] Treat reports as unverified. The server accepts a range of world numbers and client-declared loot values. Validate current world eligibility and item data independently, add a way to flag misleading reports and provide an operator control to suspend writes. Test spam from multiple sources and shared networks.
- [ ] Separate staging from the public service, choose a stable address and define a migration that respects existing opt-ins. Measure Worker and database traffic with synthetic clients on staging. At five-second intervals, 100 continuously active readers generate about 1.73 million reads per day, all hitting one board. Check capacity, costs, response times and failure recovery. Add aggregate error and latency monitoring, budget alerts and a rollback drill.
- [ ] Run the checks above on two independent machines. Exercise world changes, logout, rejoining, disabling the feed, slow connections, outages, request throttling and a clean RuneLite profile. Verify opting out stops reads and writes. Check the effect of chat filters and the pet panel on new alerts.

## Plugin Hub submission

- [x] Include the BSD 2-Clause license, preserve the existing pet data attribution and add an original 48 × 48 icon.
- [x] Set `build=standard`, target Java 11 and use RuneLite’s latest release. Build locally with the standard template and check the packaged resources. The Hub runs its own checks after submission.
- [x] Document opt-in, the public service, manual shares, owner-reported earned counts and optional Wiki links.
- [ ] Publish the reviewed commit to a public GitHub repository and verify the support channel.
- [ ] Review the final diff against [Jagex's guidelines](https://secure.runescape.com/m=news/third-party-client-guidelines?oldschool=1), [RuneLite's feature restrictions](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features) and [template guidance](https://github.com/runelite/example-plugin/blob/master/AGENTS.md). Describe external requests, safeguards and AI assistance in the submission.
- [ ] Follow the [Plugin Hub instructions](https://github.com/runelite/plugin-hub#submitting-a-plugin). Submit a manifest in `plugins/sighted` pointing to the repository and full commit hash. Resolve automated checks and reviewer comments. After merge and publication, verify installation from a clean standard RuneLite client and repeat the cross-world test.
