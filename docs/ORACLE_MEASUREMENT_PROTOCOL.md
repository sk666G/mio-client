# ORACLE: reproducible performance measurements

## Definitions and limitations

- Frame P50/P95/P99: nearest rank of positive intervals whose end timestamp is within one second of the latest recorded frame, bounded to 65,536 intervals. Cache refresh at most every 250 ms in ordinary steady state. Equal timestamp readings count toward rendered frames, but cannot supply a duration. Live P99-derived FPS is not the average of the slowest 1%.
- Hitch: strictly more than 50 ms, for both live and benchmark capture. One long pause is one hitch, not its duration divided by the threshold. Report foreground/background state and exclude unintended pauses by repeating the run, not by dropping slow frames.
- Benchmark capture: bounded to 30 seconds or 120,000 intervals; starts after the first boundary frame, excludes intervals ending at or after deadline. Saved duration is the sum of accepted intervals, not guaranteed wall-clock duration. Timeline gaps are unknown, not zero. Saved schema remains unchanged (P99 only).
- Server TPS: arrival interval of time-update packets, assumes 20 ticks per update. It is not client tick execution time or server MSPT. Arithmetic mean of capped packet-rate samples is not an aggregate rate; e.g. 1s and 2s intervals report mean 15 TPS vs 40/3 = 13.33 TPS. Existing gameplay consumers use this estimate; coordinate before altering it.
- JVM heap is a single heap MXBean usage snapshot; not process RSS or VRAM. GC count and time are cumulative JVM counters; incomplete totals are unavailable. GC time is not necessarily stop-the-world pause time. Collect deltas only when both endpoint totals are known, monotonic and from the same JVM.
- Event profiler measures inclusive callback wall time (including nested dispatch, scheduling and GC), not exclusive CPU work. Network callbacks may overlap render work. Stop profiling before reading final rankings; let in-flight callbacks finish. Do not sum module/HUD/callback totals into frame time.
- Scan counters measure work volume and elapsed slice time. A large cumulative total may mean frequent work rather than a single slow slice. Check average, maximum and cells alongside it.

## Target-machine protocol

1. Record commit SHA, exact jar hash, Java version/flags, Minecraft/Fabric/mod versions, resolution, GUI scale, render/simulation distances, graphics settings, FPS cap, VSync, GPU assignment, power mode and AC status. Use the same Windows 11 / Prism instance for A and B; backup saves.
2. Run an offline fixed-seed world with a pre-generated route, same camera path and identical module state. Warm up at least 120 seconds. Record temperature, CPU/GPU utilization and clocks; avoid comparing different thermal states. Separate idle, movement, GUI interaction and chunk-loading scenarios.
3. For each scenario run at least five 30-second captures per condition, alternate A/B order and restart between paired runs if testing a jar change. Keep the profiler off for baseline captures. Do a separate matched profiler-on capture with reset counters and compare its overhead.
4. Save frame count, measured duration, mean, P99, maximum, hitches and per-second timeline; collect live P50/P95/P99 separately with sampling interval and sample count noted. Never average rolling percentiles to approximate a whole-run percentile. Report each run and median of run summaries; if raw samples are available, calculate full-run ranks directly.
5. Collect GC deltas, heap at start/end, callback/module/HUD rankings and scan pressure for the diagnostic pass. Use JFR/OS traces for client tick work, thread CPU time, GC pauses and GPU/CPU attribution. Do not infer bottleneck from one metric alone.

## Component overhead microbenchmark (JDK 21+)

From the repository root, create an output directory outside tracked source, then compile and run:

```text
javac -d build/oracle tools/OracleDiagnosticsBenchmark.java src/main/java/dev/schizo/client/profiling/FrameStatistics.java src/main/java/dev/schizo/client/profiling/BenchmarkCapture.java src/main/java/dev/schizo/client/profiling/BenchmarkSession.java
java -cp build/oracle OracleDiagnosticsBenchmark
```

Run in at least three fresh JVMs. Output is per-operation min/median/max across nine warmed batches; no timing threshold is used as a correctness test. Capture measurement includes the epoch read and submission, not frame-timer bookkeeping or event dispatch. The rank measurement excludes sorting/copying. The idle path may be optimized by the JIT in this synthetic loop. Use in-game matched runs for actual diagnostic overhead.

## Prioritization handoff

| Evidence | Likely investigation, not automatic attribution |
|---|---|
| High P99/hitches, high GPU utilization, low CPU thread load | Render workload, resolution, shaders, GPU saturation |
| High P99/hitches with low GPU utilization and saturated render thread | CPU work, callbacks, chunk processing, allocation |
| GC pause events overlap hitches | Allocation source and heap/collector configuration |
| High callback total with low maximum | Frequency and cumulative cost; confirm thread and call count |
| High callback maximum and repeatable hitch correlation | Inspect slow path with JFR or targeted trace |
| Stale or biased packet TPS | Network/update cadence; do not conclude server MSPT |

No target laptop benchmark or module bottleneck is established by this document.
