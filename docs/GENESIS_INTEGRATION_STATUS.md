# GENESIS integration checkpoint 1

Status: HOLD — no agent branches integrated, no release authorization.

## Baselines

- Last full six-gate pass: a68470c6806a8e74543606b8ad16c83a799990fb (PR #410).
- Common agent base: 4048d337484010bfc19787d9d3f7071b09613006 (PR #410). Two commits ahead of verified base; only GameTest and its workflow changed.
- Shared base: five gates passed; push Build run 47068891579 failed on Maven Central HTTP 429 before compilation. Retry attempt 2 requested, in progress at last inspection.
- Verified GameTest run 47068891558 confirms startup Zio Red, legacy red preservation, legacy purple migration, ignored Games preference, ignored obsolete unlock marker, and loading renderer evidence.
- This coordination-only branch starts from the fully green base. Adopt the common agent base only after its retry succeeds; no production changes in this checkpoint.

## Pinned agent inventory

Snapshot of moving refs, not an acceptance list. All listed agent change branches were compared against the common base; each was ahead with that merge base and no behind commits when inspected. Refresh on each checkpoint; a green check on an older head does not qualify a newer one. File counts represent compared paths. Pending means not yet accepted. Agent branches mostly have only a PR build; missing runtime gates must be supplied before integration.

| Agent | Pinned head | PR | Changed paths | Observed checks |
|---|---|---|---:|---|
| OMEGA | b98f2ba913d9899fae38eaa47ce06f1e9e36ee97 | 411 | 8 | build pending |
| VELOCITY | not discovered | — | — | unknown |
| GHOST | f9210550d2697ad4cabbde0fbf106c0bff244719 | 412 | 3 | build passed |
| CRIMSON | 400b223eb7ddbf57e764d4577d9e53c70aacb344 | 413 | 3 | build passed |
| VISION | f04a3e0e12fa00c2de0274d27ba7940ed719315c | 415 | 8 | build pending |
| FLUX | 8016e93d3c7d8e710d3d5a5ac003cf19f5241c12 | 422 | 14 | build pending |
| PULSE | a2b5161d28282fdfb4a3b5821e445d4a99c12c23 | 416 | 4 | build pending |
| ATLAS | ef666b47fd63e8f2100f3d2fa5e957edb8208e3f | 421 | 10 | build pending |
| VAULT | bdb18c1259e13c7c508e029a091b3375397fb958 | 420 | 11 | build pending |
| SENTINEL | 66aa4117596bcaeab8e5c38a1b721edde2a010ea | 417 | 2 | build passed |
| NEXUS | d5691a04f7487dbbdae51f0dc653fd456d238172 | — | 4 | no exact-head run observed |
| CHRONOS | 1deeb4509c26b31a4bd2232957336cd846eb50f4 | 414 | 4 | build passed |
| FORGE | a478c79fc41960704503f9cea1d481b45dbe73c8 | 418 | 7 | six checks pending |
| PRISM | 48e9a8edd9636b22645bc161017827c3f1e78a20 | 425 | 7 | build and display evidence pending |
| PHANTOM | c6c07c4dbd21c5fad431ff91a662915acdc73683 | 419 | 5 | build pending |
| HORIZON | 40a7b6385682a11cf664a6eefc3a0346d4f67676 | 423 | 4 | build pending |
| ORACLE | 9a612cb77ba2834f37a9c297cc52cc9e45e2d176 | — | 10 | no exact-head run observed |
| TITAN | 5b41d2467c2da659b8d8eabdb3c1bc357ad9497f | 424 | 5 | build pending |
| AEGIS | 5afd5afb62cb4075c1a56aa0041702ff82aa45f9 | 426 | 8 | build pending |

Extra branch schizo-agent/8cord points to the fully green baseline, no independent changes relative to the common base.

## Changed-file ownership and integration order (provisional)

1. FORGE: retry classifier, build and four runtime/storage workflows, retry tests. Review fail-closed classifier and ensure exact-head runtime verification without removing required gates. Coordinate with TITAN and PRISM.
2. OMEGA: bootstrap InitializationPhase/MixinModuleRegistry, EventBus/EventFailureTracker/MethodEventListener plus tests. SENTINEL: Module.java, ModuleLifecycleTest. CHRONOS: TaskScheduler/BoundedCountdownTaskQueue and tests. Review shared lifecycle and callback contracts; then verify the combination.
3. VAULT: BackedUpConfigWriter, ConfigJson, ConfigPathGuard, ConfigurationBackupManager, LegacySocialMigration, ModulePresetCodec, ConfigurationManager, PresetRegistry and tests. AEGIS: SensitiveCommandInput, CommandRegistry, WebhookManager, BoundedWebhookResponse, ChatComponentMixin and tests/audit. Review configuration failure and secret handling interactions.
4. NEXUS: ReconnectTarget, ConnectScreenMixin, DisconnectedScreenMixin, test. GHOST: EntityLifetimeCache, MovementPredictionManager, test. HORIZON: WaypointRenderWorkload, WaypointsModule and tests. ORACLE: BenchmarkCapture, FrameStatistics, JvmMemorySnapshot, FrameTiming, tests, benchmark and protocol. VELOCITY: not yet discovered. Review lifecycle/cache invalidation and diagnostic behavior; no unmeasured speed claims.
5. FLUX: shader passes, draw/state/uniform abstractions, RenderStateManager, GlCommandEncoderMixin, shader acceptance and test. PRISM: FontRenderer, FormattedTextWidth, MipmapFontTexture, font acceptance, GameTest, workflow and unit test. PULSE: UiMotionPolicy, FloatAnimation, InterpolatedFloat and test. ATLAS: text/numeric/color/keybind settings controls and tests. PHANTOM: input ownership, KeyUtils, keyboard/mouse mixins and test. CRIMSON: ClickGuiScreen, FloatingGuiBar and test. VISION: HUD layout store, editor/preview, anchors/positions, HUD acceptance and tests. Integrate and verify shared rendering, keyboard ownership, layout, animation and resource reload contracts; preserve visual baseline.
6. TITAN: stress protocol, SchizoClientGameTest, TitanGuiLifecycleStress and storage/module stress tests. Merge test intent only after all required individual gates pass.

Confirmed shared path: PRISM and TITAN both change src/gametest/java/dev/schizo/client/gametest/SchizoClientGameTest.java. Preserve both additions and all existing baseline assertions. This is a path overlap, not yet proof of a textual merge conflict. No other shared path found in the pinned comparisons. Recalculate before each integration wave.

Semantic dependencies above are review priorities, not proof of required compile-time dependencies. Individual build success does not establish integration compatibility. Do not integrate unverified branches. No main merge or release publication.

## Artifact and visual evidence (common base, not integrated release)

- Artifact 15700128123 from Build run 47068899918. Downloaded ZIP SHA-256 verified against GitHub: da1ee4075d5bd3063090b868e0ba964ca426ad78ece5023e9d75b8bf4077a511.
- COMMIT_SHA.txt = 4048d337484010bfc19787d9d3f7071b09613006. BUILD_COMMIT_SHA.txt = 903a7ab099029c7bff1d06542eee8aac6dc6ac15, confirmed GitHub PR merge commit parents 2f0d56347757a3edcc95bd4f3b13c58a6cb628be and 4048d337484010bfc19787d9d3f7071b09613006.
- schizo-0.1.0.jar SHA-256 verified against enclosed SHA256SUMS.txt: 410ef7dc5743d151686af845fedc8b97ce0b0cf59c2df4a208c5a72fdbf3aee5. ZIP/JAR CRC checks passed.
- Bundled red_g.png SHA-256: 2f1d579900476a60ddffc60a40fc3bebd874e83b87251b944cb08f26d9c75c9d, matches approved logo digest.
- GameTest evidence artifact 15701201336 downloaded and SHA-256 matched GitHub: 8d37967ad9f25fb2e6aca0f3363b98fbbfc32f8f3c8925c231794798f706ffee.
- Actual startup screenshot visually inspected: seven columns, red text/indicators, translucent dark surfaces, no game panel. Tooltip/chat behind translucent GUI visible; assess readability locally. Loading renderer half-progress screenshot inspected: red raster on black, pink bar. This test renders the production loader at a controlled progress value, not live boot timing.
- Dormant GamePanel and Tetris implementation classes remain packaged. Runtime entry points/settings are removed, and GameTest confirms the obsolete unlock marker is ignored; full dead-code removal is a separate task, not claimed.
- Fabric metadata: Minecraft 1.21.11, Java >=21, Fabric Loader >=0.19.5, Fabric API required.

## Certification requirements

Freeze exact heads, review diffs and tests, resolve overlaps, verify full individual gates then each integration wave. Final candidate must pass two builds, launch smoke, GameTest, restart smoke and Windows storage plus targeted font/shader/HUD/lifecycle tests. Verify config migrations, no unexpected mini-game panels, seven columns, exact colors, loading branding, compatibility and artifact provenance/checksum on the integrated SHA. Keep all test failure signatures enabled.

Hardware validation still required on ASUS UX463FL/MX250 with Windows and Prism: install only one candidate JAR; backup configs, test clean and existing config startup; open/close GUI, scroll, settings, HUD, resize and resource reload; repeat restarts and local world transitions; capture frame-time percentiles and heap/GC metrics under repeatable settings; extended session soak with no persistent growth or crashes. Do not equate headless CI with laptop FPS or full long-session certification.

No agent integration performed. No release certification. No production source changed in this checkpoint.
