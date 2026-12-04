# container-v0.1.1 (Container Master 0.1.1, versionCode 2): regression report

Container Master's first published release. Commit rule 3 asks for at least four devices. 0.1.1
differs from 0.1.0, whose four-device report is
[`container-v0.1.0.md`](container-v0.1.0.md), only in what a release build carries:
`BuildConfig.GIT_COMMIT` is now empty outside debug builds, so F-Droid can reproduce the APK, and
Settings' App version row reads "Version 0.1.1 (2)" in release. The debug build the E2E installs
behaves exactly as before. This report adds the runs on 0.1.1's code to the 0.1.0 runs.

## Why 0.1.1

`container-v0.1.0` was tagged on `9fa2c8c`. F-Droid's pipeline for the inclusion MR (fdroiddata
!60421) rebuilt it and found `classes.dex` and `assets/dexopt/baseline.prof` different from our
signed APK. Container Master stamped the short commit, plus `-dirty` when the tree had changes,
into every build, and F-Droid edits the tree before building. Nothing was published from 0.1.0:
no Play upload, and the F-Droid MR was not merged.

## Runs on 0.1.1's code

The full container E2E on `9727ae8`, the head of #271 (`9479b39` on main, which adds only #269's privacy policy and store short description), with `CM_SAMPLES` set:

| Device | Android | Passed | Failed | Skipped |
|---|---|---|---|---|
| Emulator (OTG_Test_Device) | 14 | 62 | 0 | 1 |
| OnePlus 7 (GM1901), LineageOS 23.2 | 16 | 60 | 1 | 2 |
| Pixel 7 Pro | 17 | 61 | 0 | 2 |

- **Skipped:**
  - `otg_drive` on all three, because the SanDisk stick is no longer attached to the OnePlus. It
    passed on the OnePlus in 0.1.0's run, and 0.1.1 does not change the code it exercises.
  - `remember_password` on the phones, because it runs only on an emulator.
- **OnePlus `idle_lock` ❌ FAILED:** "no grant on 681766bfb6". The saf-probe step that asks for a
  folder grant found no "Use this folder" button, before the idle lock is exercised. Rerun alone
  on the same `9727ae8`, it passed.
- **The release build itself** was installed on the OnePlus 7: the build of `69b1842`, signed
  with the debug key so it would install. Settings showed "Version 0.1.1 (2)" with no commit, and
  that screen is the store's `3_settings` shot.
- **OTG Master's E2E** on `9727ae8`: 174 of 174 passed, with one flaky case (`report_issue`,
  GitHub search lag; it passed on retry).

The Redmi 4, the fourth phone of 0.1.0's report, was on its lock screen and did not run 0.1.1.
Four devices ran the full suite on the same app code in [0.1.0's report](container-v0.1.0.md),
and 0.1.1 changes only the build stamp and the version row's text in release builds.

## Reproducibility

Two clones of `69b1842` were built with `:container-app:assembleRelease` at different paths, one
with its tree edited as F-Droid's prebuild edits it. The unsigned APKs' contents were identical:
`classes.dex` `3bf5f6b3…8c08` and `baseline.prof` `62eccbf2…e122` in both.
