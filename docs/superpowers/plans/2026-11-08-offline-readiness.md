# Offline readiness audit plan

> **For agentic workers:** Execute inline with the executing-plans workflow. No commits or publication are authorized.

**Goal:** Establish observed offline behavior of unpublished XennMap 1.0.5/code 7 and fix reproducible local-feature defects.

**Architecture:** Preserve the existing MapLibre/Room/session design. Use a new isolated signed AVD for a genuinely fresh offline launch and a separate debug AVD for instrumented lifecycle/persistence checks. Treat source inspection, rendered coverage, real Android provider callbacks and isolated fixtures as distinct evidence.

**Tech Stack:** Android API 37 emulator available; scoped JDK 17; existing platform instrumentation; production signing identity.

**Spec:** User's offline-readiness audit request in this conversation.

## Global constraints

- Version 1.0.5/code 7, existing dependencies, assets and signing identity retained.
- Never clear existing app data, delete original records, commit, push, tag or publish.
- Keep download UI absent; do not introduce providers or map datasets.
- Restore connectivity/settings; finish with no active sessions.

## Review focus

- Empty cache versus persistent offline packs: inventory native storage independently of Room region metadata.
- Missing glyphs/sprites may hide labels or markers even when local geometry exists.
- Android network toggles require active-network/probe confirmation, not just airplane-mode UI.
- Interruption must retain point IDs/timestamps and separate segments without gap distance.
- Screen-off simulation does not prove physical satellite acquisition or OEM reliability.

### Task 1: Source/APK and baseline audit

- [x] Inspect applicable instructions, dirty tree, style URLs/assets, network status, provisioning, local storage and signed metadata.
- [x] Capture original signed-instance data/settings read-only; preserve all preexisting dirty work.

### Task 2: Map coverage experiment

- [x] Fresh signed install offline before any launch: Sipalay/Negros, Bantayan/Cebu and unvisited Basco at zooms 6/9/12/16, both themes.
- [x] Visit only chosen Sipalay/Bantayan views online, inventory fetched/cache resources, return offline.
- [x] Repeat visited/unvisited poses, cold starts and theme/style reloads; capture rendered roads/place labels and screenshots.
- [x] Report missing resources and persistent-pack/cache distinctions without adding data.

### Task 3: Offline local features and lifecycle

- [x] On an isolated debug AVD, confirm no Android internet, run numeric/unit/PAR/measurement/saved-place/delete/migration regressions.
- [x] Test actual GPS-provider movement, guidance/recording combinations, permissions/GPS loss, pause/independent stop, reopening and point persistence.
- [x] Run an extended secure-lock movement check; force-stop/recover and verify segment IDs/totals without gap bridges.
- [x] Reproduce defects first, add focused failing regression, implement the smallest fix, rerun checks.

### Task 4: Handoff

- [x] Update README, release notes and offline-readiness table with executed conditions, duration, gaps and unverified behavior.
- [x] Scoped-JDK builds/lint/migration regressions; rebuild/reverify signed APK if code changes and regenerate checksum.
- [x] Review final diff, restore devices/settings, leave app open with Current Location expanded and no session.

## Execution ledger

- Ruling: Work directly in the user-requested clone and preserve its preexisting dirty v1.0.5 implementation; no worktree migration or commits.
- Ruling: No new map dataset/provider will be introduced. Missing coverage is reported as a limitation; any local-feature fix must have fresh reproduction evidence.

- Task 1 complete: source and APK inspected, no AGENTS.md found, HEAD unchanged; original signed database captured read-only. Fresh signed launch with no Android default network and IP probe failure rendered zero roads/place labels at 24 requested poses.
- Task 3 ruling: Source-query emptiness was not assumed to mean missing samples. Fresh debug tests confirmed generated depth samples but zero rendered labels, and correctly placed measurement-model A/B with zero loaded marker features. Both share an uncached remote-font dependency.
- Task 3 implementation: local Android Canvas text images in existing MapLibre symbol layers; same sampling, cached elevations, units, colors, halos and collision settings. No new map/font datasets retained. Remote-loader URL redirection was experimentally unsuitable and removed.
- Test review improvements: assert actual requested style name; extended-lock test requires timestamp coverage, bounded fix gaps and a fresh ending fix, not only aggregate point count.

- Task 2 complete: 88 signed matching views plus targeted Dark Bantayan missing-glyph probe; fresh base maps blank, visited cache partial, unvisited Basco blank. Original native regions independently zero. No new provider/dataset.
- Task 3 complete: offline local features, real gestures, CRUD, migrations, permissions, provider movement, five-minute secure lock, process/reboot recovery and signed smoke executed. Host-suspend and harness precondition failures distinguished from passes.
- Task 4 complete: current docs/artifact updated; same-certificate update preserved five original saved places and exact pre/post preferences/native inventory. One passive-history row was already missing on AVD restart before installation; documented separately, not silently repaired. No original rows were deleted by audit commands. Scoped JDK checks passed, NO-SOURCE reported honestly.
