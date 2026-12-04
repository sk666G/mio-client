# TITAN integrated stability and regression checkpoint

Baseline: `4048d337484010bfc19787d9d3f7071b09613006` on
`lunyx/runtime-remove-minigame-panel`. This is a test-only branch; no production,
palette, loading assets, module behavior, or CI policy changes are intended.

## Coverage and ownership

The baseline contains 352 Java unit-test files and four Java GameTest files.
Reviewed the existing module lifecycle, event bus lifecycle, JSON transaction,
configuration backup/writer, runtime GameTest and restart workflow coverage.
Existing coverage includes single resource reload, two worlds, restart
persistence, and optional 25 HUD Editor/Crosshair cycles. The new tests extend
rather than replace those checks:

- Module stress: 128 alternating two-module configuration transitions, duplicate
  state application, exact dispatch counts, and 16 activation-failure/retry cycles.
- Configuration stress: 48 revisions, 12 injected backup failures, eight oldest
  backup restores, actual bounded UTF-8 reads/writes, exact newest-first retention
  oracle, and staging cleanup. All files are confined to JUnit temporary storage.
- Opt-in runtime stress: 12 ClickGUI/Performance Center cycles, three additional
  resource reloads, transition and overlay completion, category-only panels, and
  unchanged event-failure count. Existing opt-in HUD cycles remain unchanged.

Shared-file overlap: one invocation in SchizoClientGameTest.java, inside its
existing SCHIZO_STABILITY_SMOKE block. Coordinate that invocation with the
GUI/GameTest owner when integrating. The helper is independent. The dated
specialist integration stack now has an explicit pull_request branch filter in
client-gametest.yml; the workflow sets SCHIZO_STABILITY_SMOKE=1 for PRs targeting
schizo-agent/*-integration-20261204. Keep that trigger and opt-in condition
together, or the stress helper will not execute on PRs. Check parallel-agent
work before merging.

## Failure triage

- Baseline push build 47068891579 / job 144122917933: Maven Central HTTP 429
  resolving Gradle classpath dependencies. Infrastructure failure, not evidence
  of a Java defect. PR build 47068899918 passed on its merge commit.
- Prior revision 2e3bd9b54fe3f2bd5f692fdfd340806dcc62bb91, GameTest
  47068333145 / job 144121008486: Gradle completed successfully; evidence
  verification exited 1 after the pre-start marker check. Baseline moved marker
  creation into the initialized client directory and checks an explicit log
  marker; baseline GameTest 47068891558 passed. Evidence/fixture failure, not
  proof of a client crash.
- Baseline launch/restart logs contain Linux flite/OpenAL warnings. Runtime
  smoke passed; investigate only if reproduced with a real client or accessibility
  behavior fails. Do not equate headless warnings with Windows regressions.
- Restart workflow retry classification is broader than GameTest's: a test
  failure containing an unrelated transient-network signature could be retried.
  CI owner should review the classifier; no confirmed masked failure yet.
- Agent branches are not included in the existing push filters for build and
  runtime jobs. PR build is automatic; CI owner must arrange exact-revision
  dispatch or coordinated trigger expansion. Default runtime branch runs may
  have SCHIZO_STABILITY_SMOKE=0; a normal pass is not stress verification.

## Execution

Use a disposable checkout, Java 25 Gradle runtime and Java 21 toolchain as in
the existing CI. Do not use a real user's configuration or remote servers.

```bash
./gradlew --no-daemon test --tests '*TitanModuleLifecycleStressTest' --tests '*TitanConfigurationStressTest'
SCHIZO_STABILITY_SMOKE=1 JAVA_TOOL_OPTIONS=-Dfabric.client.gametest.disableNetworkSynchronizer=true ./gradlew --no-daemon runClientGameTest
```

Record the exact SHA, OS, Java versions, seed/config, exit code, JUnit XML,
Gradle output, latest.log and screenshots for every attempt. For opt-in runtime
verification require both the existing 25-cycle log line and
`TITAN completed 12 ClickGUI/Performance Center cycles and 3 resource reloads.`
Never rerun assertion failures until green and report that as a pass.

## Longer-session protocol (not yet executed)

Run on a disposable Prism instance on the target ASUS UX463FL, Minecraft
1.21.11/Fabric, with a local singleplayer world and fixed graphics settings.
Record a five-minute warmup then a 60-minute and a four-hour session. At
five-minute intervals record process working set, JVM heap after normal GC,
GC pause data, FPS and frame-time percentiles (p50/p95/p99), plus event failures.
Record active modules, resolution, power mode and GPU selection. Alternate GUI
open/close, benign local settings changes, world exit/rejoin and periodic
resource reload; repeat the same scenario after restart. Preserve logs and
configuration snapshots in separate evidence folders. Never force GC to
manufacture a favorable result; do not claim a memory leak from working set
alone. Stop on crash, failed reload, incorrect state, persistent input capture,
or increasing event failures, and attach the shortest reproduction to the
responsible subsystem owner. Compare runs against the same verified baseline
before setting performance thresholds. No measured improvement is claimed.

## Pull-request stress gate

For pull requests targeting dated `schizo-agent/*-integration-20261204` branches, the client GameTest workflow sets `SCHIZO_STABILITY_SMOKE=1`. The verification step requires both the existing 25-cycle HUD/Crosshair marker and the TITAN 12-cycle ClickGUI/Performance Center plus three-resource-reload marker. A normal GameTest run without both markers is not accepted as stress verification.
