# OTG Master: working agreements

Read by every coding agent. `CLAUDE.md` only imports this file, so Claude Code
loads it too; edit the rules here.

## Commit rules

These apply to every commit, without being asked.

1. **Update the Fastlane changelog with each commit.** The file is
   `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, where
   `versionCode` is the current value in `otg-app/build.gradle.kts`. It accumulates
   **all user-facing changes since the last tagged commit**, not just the change
   being committed, so each commit rewrites the whole file rather than appending
   one line. Check `git log <last-tag>..HEAD` to rebuild it.

   **The versionCode must be bumped immediately after a tag**, so that value always
   names an *unreleased* build. This rule was followed literally while the version
   still said 44 after `v0.3.11` had shipped at 44, and a changelog describing
   unreleased work was written into the released version's file, where F-Droid and
   Play would have shown it against a build that did not contain any of it. Before
   editing a changelog, confirm the current `versionCode` is higher than the one the
   last tag was built with:
   `git show $(git describe --tags --abbrev=0 --match 'v[0-9]*'):otg-app/build.gradle.kts | grep versionCode`
   (a tag made before the module moved to `otg-app/` has it at `app/build.gradle.kts`; in git,
   `app` is now a symlink, which `git show` does not follow).
   The `--match` keeps the lookup on OTG Master's own `vX.Y.Z` tags once another
   product's tags share the repository.

   The `versionName` may keep the last release's name until just before the next
   tag, and is renamed once then (decided 2026-10-29: `0.4.2` (49) while 0.5.0 is
   built). Test builds still differ from the release by their versionCode, which
   is why that, not the name, is the one that moves at once.

   Keep the established voice: `•` bullets, `New:` / `Fixed:` prefixes, phrased
   for an end user. Internal work (CI, refactors, benchmarks, docs) does not
   appear there.

   **Length Limits:** Both F-Droid and Google Play cap changelogs at **500 characters**.
   F-Droid reads the Fastlane changelog (`<versionCode>.txt`), while Google Play reads
   the condensed file at `distribution/whatsnew/whatsnew-en-US`. 
   **Both files must be ≤ 500 characters**, otherwise F-Droid will silently truncate it 
   mid-sentence and Google Play will reject the upload! Use `wc -c` to verify lengths.
   Also, if the commit adds major user-facing features (e.g. new
   filesystems, encryption formats), you **MUST update the main Play Store description** 
   at `fastlane/metadata/android/en-US/full_description.txt` to advertise the new capabilities.

2. **Every commit message carries a summary of changes.** A subject line alone is
   not enough. State what changed, and why, including the reasoning or evidence
   that justified it, so the commit stands on its own later.

3. **A tagging commit must attach a regression test report covering at least three
   devices.** No tag ships without it. Reports live in `docs/test-reports/` as
   `<tag>.md`, and each must name the device, Android version, filesystem, and the
   measurements or checks that were run.

4. **A commit that changes visible UI updates the store screenshots.** They live
   in `fastlane/metadata/android/en-US/images/phoneScreenshots/` and are what
   F-Droid and Play show; a screenshot of a screen that no longer looks like that
   is a false listing. Retake every shot the change affects, in the same commit
   or the one straight after it, before the next tag. The 0.4.0 set shipped 0.3.x
   shots for a release that added partition tags, a read-only switch and a new
   setting, and was only caught while preparing the tag.

   The current set, 1080×2340 (a OnePlus 7 matches that size):
   `1_light` the unlock form in light theme · `2_dark` the unlock form in dark
   theme · `3_settings` the Settings drawer · `4_mounted` mounted drive cards ·
   `5_actions` a card's More actions menu (Format…, Encrypt…) ·
   `6_disconnected` a drive's card after it was pulled while mounted.
   Keep the names and the size; add a shot rather than overloading one.

   How to take them without clutter:
   - Status bar in demo mode: `adb shell settings put global
     sysui_demo_allowed 1`, then `am broadcast -a com.android.systemui.demo -e
     command enter`, `… clock -e hhmm 1200`, `… battery -e level 100 -e plugged
     false`, `… notifications -e visible false`; `-e command exit` afterwards.
   - Theme and per-partition choices can be set in `shared_prefs/
     otgmaster_prefs.xml` via `run-as` (force-stop first). Save the file before
     and write it back after, so the device is left as it was.
   - The fingerprint prompt (auto mount, quick unlock) is a secure window and
     screenshots come out black while it is up: dismiss it with Back.
   - Check both themes whenever colours are involved: the dark-on-dark status bar
     fixed in `d19f5b7` was visible only in the dark shots.

   The 7″ and 10″ tablet sets (`sevenInchScreenshots/`, `tenInchScreenshots/`)
   need a tablet or an emulator at those sizes; if they cannot be retaken, say so
   in the commit rather than leaving them silently stale.

5. **MUST validate that the github.io page content is up to date with each
   commit, and if it is not, update it.** The site is
   https://moylali.github.io/OTGMaster/, served by GitHub Pages from
   `docs/` on `main`; its home page is `docs/index.html`. That page mirrors
   `README.md` from the top through **Roadmap**, plus **Support**, in the
   README's own wording. So a commit that edits any of those README sections,
   or changes a fact they state (supported formats, roadmap items, store or
   download links), makes the same edit to `docs/index.html` in the same
   commit. Every file in `docs/` is publicly served. Keep
   `docs/privacy-policy.html` at that URL, because store listings link to it.

6. **Every PR carries the results of a parallel E2E run on its head commit.**
   Run `scripts/run_e2e_parallel.sh` on the PR's final commit, with a clean tree.
   Paste the merged report's header and Summary tables into the PR description,
   plus every Results row that is not a plain ✅ PASSED. The report files are
   gitignored, so the PR description is the only lasting record.

   The report must support the claim it is pasted under:
   - **The Commit row names the PR's head commit, with no `-dirty`.** The commit
     is read before the APKs are built, so `-dirty` means the APK held
     uncommitted work that no commit names. A `Commit at end` row means the tree
     changed during the run. Either way, run it again.
   - **FLAKY, FAILED and `Not run, by name` rows appear as they are**, never
     rounded up to a pass and never left out (the same principle as
     `BENCHMARK_RUNS.md`). A run with failures is still a result. Say what was
     done about each failure, or why the PR goes ahead anyway.
   - **Results from an earlier commit do not count.** If the head commit changes,
     run it again. Fold small follow-up fixes into the PR before running, rather
     than after.

   **The release build is R8-minified; the default E2E run is not.** A PR that changes
   `proguard-rules.pro`, the release build type, a dependency, or anything native code
   reaches by name (`external fun`, a class JNI constructs, a callback it looks up)
   also runs `E2E_BUILD_TYPE=minified scripts/run_e2e_parallel.sh` and pastes that
   report too. A missing keep rule passes every debug test and fails on the first
   mount of that format in the release.

   **A docs-only PR merges without E2E or device testing.** Docs-only means
   every changed file is documentation: `docs/` (the site included),
   `README.md`, `AGENTS.md`, and store metadata (`fastlane/metadata/`,
   `distribution/whatsnew/`). Such a PR says `E2E not run: docs only` in its
   description, and merges once CI passes.

   Any other change runs the tests: the E2E run above, plus the physical-device
   rule under "Benchmarking and verification" where it applies. That covers
   app code (`otg-app/src/main`, native code, Gradle and ProGuard files), test
   code (unit tests, `androidTest`, the `scripts/run_e2e_*.sh` runners, CI
   workflows), test data and the scripts that make it, and benchmark code
   (`otg-app/src/debug/…/bench/`, `scripts/run_benchmark.sh`). One code file in an
   otherwise docs-only PR means the whole PR runs the tests. Decide from
   `git diff --name-only origin/main...HEAD`, not from memory of what changed.

7. **Every user-facing string goes through the humanizer skill before it is
   committed.** That covers `strings.xml`, text hardcoded in Kotlin that reaches
   the screen, a notification or the app log, the store listing and the changelogs,
   the README and the site. Run `/humanizer:humanizer` on new or changed text, keep
   its meaning, placeholders and technical terms, and say in the commit that it was
   done. Wording the owner dictated stays as dictated.

## Two apps

The repository builds two apps from shared modules: **OTG Master** (`:app`,
`app.fayaz.otgmaster`) and **Container Master** (`:container-app`,
`app.fayaz.containermaster`). `docs/ENGINE_SPLIT.md` maps the modules. Each app
has its own version, release notes, listing and tags:

| | OTG Master | Container Master |
|---|---|---|
| Version | `otg-app/build.gradle.kts` | `container-app/build.gradle.kts` |
| Fastlane (F-Droid) | `fastlane/metadata/android/en-US/` | `container-app/fastlane/metadata/android/en-US/` |
| Play notes | `distribution/whatsnew/whatsnew-en-US` | `container-app/distribution/whatsnew/whatsnew-en-US` |
| Release tags | `vX.Y.Z` | `container-vX.Y.Z` |
| Release workflow | `release.yml` | `container-release.yml` |
| Last release | `git describe --tags --abbrev=0 --match 'v[0-9]*'` | `git describe --tags --abbrev=0 --match 'container-v[0-9]*'` |
| Bump | `scripts/bump-version.sh X.Y.Z` | `scripts/bump-version.sh --container X.Y.Z` |

Commit rule 1 applies to each app separately. **A change to a shared module
(`:mount-core`, `:disk-engine`, `:saf-provider`, `:file-formats`, `:app-common`)
is weighed for both apps' release notes**: a fix users of either app would
notice goes in both changelogs, each under that app's current `versionCode`.
Both files stay at or under 500 characters. Container Master has no release
yet, so until its first tag its changelog describes the first release as a
whole. Its E2E suite is `scripts/run_container_e2e.sh` (commit rule 6 applies
to a PR that touches it or Container Master's code).

## Tags

**Only a real release may be named `vX.Y.Z` (OTG Master) or `container-vX.Y.Z`
(Container Master), and every other tag is named `test-*`.** F-Droid reads this repo's tags, and nothing in the app shows it:
fdroiddata's entry is `UpdateCheckMode: Tags ^v[0-9]+\.[0-9]+\.[0-9]+$`, so
`fdroid checkupdates` walks the five most recent tags whose *name* matches that
pattern, reads `versionCode` out of each tagged tree, and auto-generates a build
entry pinned to the highest one. `main` always carries an unreleased
`versionCode` (the bump happens straight after a tag), so any tag landing on
mainline work hands F-Droid a version that was never released.

Test builds shared with issue reporters go out as GitHub pre-releases, and a
release needs a tag of its own; that is fine and expected. Name them `test-*`
(`test-usbfix-6bd4eb1`, `test-diag-7148f3c`) and the pattern cannot match them.

**A `vX.Y.Z` tag's tree must carry `versionName X.Y.Z`.** fdroiddata's
`Binaries:` URL substitutes `%v` with `versionName` to find the reference APK,
so a tag whose tree disagrees with its name sends F-Droid to a release holding
an APK built from some other commit. Run `scripts/bump-version.sh <name>` first
and tag the bump commit, never a later one.

`.github/workflows/tag-guard.yml` checks both of these on every tag push. It
cannot block the push (GitHub has no server-side hook for that), so it fails
on the tag instead, while deleting and re-pushing still costs nothing.

This is issue #103. Two `test-*` pre-release tags were pushed at commits
carrying `versionCode 49` / `versionName 0.4.2`, while the real `v0.4.2` tag
carries `versionCode 48`. fdroiddata had a bare `UpdateCheckMode: Tags` with no
pattern at the time, so checkupdates took `versionCode 49` off a test tag,
pinned the build to that commit, and diffed it against the v0.4.2 release APK,
built from the v0.4.2 commit. The reproducible build failed on `classes.dex`,
both baseline profiles and all four `libveracrypt-native.so`, which reads like
non-determinism in the NDK output and was nothing of the kind: the two trees
simply were not the same tree. `META-INF/version-control-info.textproto` said
so outright, naming both commits, and that is the line to read first next time a
reproducible build fails.

## Benchmarking and verification

**To run a benchmark, follow "Standard procedure" at the top of
`docs/RUNNING_BENCHMARKS.md`**: host check and baseline, build and install,
device preparation, start, monitor, collect, host verification, record. Each
step is there because skipping it produced a wrong or unusable result.

Before changing anything in the I/O path (the block cache, the crypto layer, libaums,
libexfat, or the DocumentsProvider) read these:

- `docs/RUNNING_BENCHMARKS.md`: how to trigger runs by both paths, how reports are
  retrieved, and what makes a result trustworthy.
- `docs/BENCHMARK_RESULTS.md`: reference figures across four devices and both
  filesystems, what to validate, and the comparison rules.
- `docs/IO_PERFORMANCE.md`: the narrative, including three retracted claims and why
  each was wrong.

**A fix is not verified until a test that fails on the old code passes on the new one,
on hardware.** Build success and green unit tests are not sufficient for anything
touching the I/O path: several suites in this project have passed while real data
corruption sat in the code, every time because of the test's shape rather than its
logic.

**Any I/O path change must be validated on at least one physical device before the
commit is pushed to the remote.** "Validated" means a relevant E2E test or manual
exercise completes successfully on a real device with a real (or emulator-backed)
filesystem, not just a clean build and install. Do not push until this is done.

**Benchmark runs must cover at least three devices before a release is tagged.**
Commit rule 3 (the tagging regression report) is the gate; this reinforces it:
the three-device bar applies to benchmark figures, not just smoke checks. (It was
four until 0.4.1, which was tagged on three (OnePlus 7, Pixel 7 Pro, Samsung M30) with
the Huawei P20 Lite's partial run kept in the report but not counted.)

**Every benchmark run records how long each partition took to unlock, and a run
fails if any partition's median unlock time is 5% or more slower than the baseline.** The baseline is the
figure from the last tagged release on the same phone, the same partition and the
same build type. Compare the median for each partition across all of a drive's runs,
because every run unlocks every partition and one reading is too noisy for a 5%
limit: two runs of the same 0.5.0 build on one drive took 65.9 s and 69.8 s for the
same 10 unlocks, a 5.7% difference with no code change. Debug builds compile native code without optimisation (Argon2 took
32.79 s unoptimised and 4.89 s optimised at 1 GiB on a Pixel 7 Pro), so a debug
figure is never compared with a release figure.

This exists because 0.5.0 roughly doubled LUKS2 unlock time and every test passed,
since nothing measured time. On a Pixel 7 Pro with the same drive, the build before
it took 4.9 s, 0.5.0 took 10.5 s, and the fix took 5.3 s. Customers found it first.
A failed unlock-time check is a failed run: record it in `BENCHMARK_RUNS.md` with
the figures, as any other failure.

**A content hash does not verify a filesystem write: run the filesystem's own
checker.** A write path must leave the volume structurally valid, and SHA-256 over
the bytes just written cannot see otherwise. The ext4 write support reported
`write verify: ALL PASSED` with matching hashes on all three passes (cached,
cache-dropped, remounted) while it was destroying the volume: the checksum seed was
read from the wrong superblock offset, so every superblock, inode, bitmap, group
descriptor and directory checksum it wrote was invalid. The drive ended up so
damaged that `blkid` could not identify it as ext4, and the only visible symptom
was one fixture directory reading back as a regular file.

So for any filesystem write change:

- keep a host-side test that drives the real write code against a loopback image
  and asserts the checker is clean: `Ext4WriteFsckTest` does this with
  `mkfs.ext4` + `e2fsck -fn`, and it reproduced in seconds what cost a drive;
- **after every device run, re-check that volume from the host**: not just after
  a run that looked wrong, and not just for ext4.
  `scripts/verify_volume.sh /dev/sdX1` opens whatever container is
  there (LUKS, VeraCrypt or plain), asks `blkid` what is inside, and runs that
  filesystem's own checker read-only. Hash-clean is not fsck-clean, and the
  device path goes through the crypto layer that host tests cannot cover.

  This is not optional diligence, it is the only check that can see the failure.
  **The app never verifies a checksum it reads**: `Ext4Crc` appears throughout
  the ext4 code and every use computes a value to *write*; there is no
  comparison anywhere. So a volume whose every superblock, inode, bitmap, group
  descriptor and directory checksum is invalid reads back perfectly through the
  app, passes `write verify` on all three passes, and passes `fixtures` against
  host-computed hashes. That is exactly the state the drive was in when it was
  destroyed. No amount of on-device checking can substitute, and the run log
  records for each run whether this was done;
- **baseline the drive before a run and compare after it.**
  `scripts/volume_baseline.sh snapshot /dev/sdX1` once, while the volume is
  believed good; `… compare /dev/sdX1` after each run. This is the only check
  that covers *every* file rather than a sample, and the only one that can diff
  an allocation table against a known-good copy.

  It exists because the two checks above both have blind spots that a real
  corruption walked straight through. `fsck` validates structure, not contents:
  no filesystem here carries data checksums, so a cluster holding the wrong bytes
  inside a valid chain is invisible to `e2fsck`, `fsck.exfat` and `fsck.vfat`
  alike. `fixtures` validates contents, but only for manifest entries: 14 files of
  20,096 on the exFAT drive. The FAT32 damage sat in that gap, in a `FILL/` file
  no entry named, which is why that drive reported `fixtures: ALL 16 MATCHED`
  while wrecked.

  What the comparison looks like when it is working, measured the same day on the
  same tool:

  | | exFAT, healthy | FAT32, corrupted |
  |---|---|---|
  | FAT bytes changed | 7 of 60,817,408 | 526,547 of 60,453,376 |
  | entries changed | ~1 | ~131,636 |
  | unexplained file changes | none | `FILL/fill_0023.bin` |

  Four orders of magnitude, from a check that takes minutes. Use
  `--metadata-only` for a quick pass after routine runs; it diffs the allocation
  tables in seconds and is the half that catches damage of that shape.

  Take the baseline when you have reason to believe the volume is good: freshly
  prepared, or just checked. A baseline taken over damage records the damage as
  normal, and the tool then passes forever. It refuses to overwrite an existing
  baseline for that reason.

- assert both: the content matches *and* the filesystem still validates.

Keep a second prepared drive untouched by the change. Drive C staying clean is what
proved the damage came from this code and not from the preparation script.

**Every benchmark run gets recorded in `docs/BENCHMARK_RUNS.md`, in the same commit
as the work it validates.** A run that exists only in logcat and on the drive did not
happen as far as the repo is concerned: logcat is cleared between runs, the on-drive
`BENCH/reports/` travels with the drive rather than the code, and neither can be
diffed against the commit it was meant to justify. One row per run, and the row names
the device, Android version, container, filesystem, the commit the APK was built from,
the sections that ran, and each verdict.

**Commit the code before building the APK you benchmark.** The report stamps itself
with `git describe` at build time, so an APK built from a dirty tree is labelled with
the commit it is *not*: it carries uncommitted work the label does not name. This
happened on the first day the log existed: a run was recorded against `6d33f88` while
the APK it measured contained the changes committed afterwards as `654ceda`, which
would have sent a later reader to the wrong diff to explain the numbers. A run whose
report ends in `-dirty` cannot be traced to a tree, so commit first, build, install,
then run. If a dirty run happens anyway, the row states what the APK actually
contained rather than repeating the label.

**Install the current build on the device before every run.** Not "if it looks
out of date": before every run, and confirm it from the report's own `commit`
line rather than from memory of having installed it.

A device left on an older APK still produces a complete, plausible-looking row.
Nothing in the output says "this measured code you replaced an hour ago"; the
only tell is the commit, and by then the run has cost its full wall-clock. Two
separate hours were lost to this in one session: a fix was committed as
`d7c8fcd` but never rebuilt, so the APK installed to "verify" it was the build
from before it, and the run faithfully reproduced the bug it was meant to prove
fixed. Later, four devices sat on three different commits at once, which makes
their rows uncomparable with each other for any figure at all.

The sequence is: commit, build, install, check the reported commit, run. It costs
a minute; skipping it costs a run and, worse, produces a row that has to be
withdrawn later rather than one that obviously failed.

**A run that did not complete can be dropped; a run that completed must be recorded.**
If the drive stopped responding, the USB handle died, the app crashed or the run was
interrupted, there is no result and nothing to log: delete it and start again. The
exemption is for runs that produced no result, **not** for runs that produced an
unwelcome one. A completed run with bad numbers, a `FAILED` section, a `PARTIAL`
verdict or a `*** CONTAMINATED ***` flag is a result and goes in the log with that
flag intact. Silently dropping those is how a log stops being evidence and starts
being a highlight reel, and it is the failure mode this file is most exposed to,
because the person deciding what counts as "didn't complete" is the same one whose
change is being judged.

Three things the row must be honest about, because each has produced a false result
before:

- **Which sections ran.** Omitting `--es tests` runs the read-only sections only and
  skips the five write sections silently. A row that does not say what ran cannot be
  distinguished from a row where the write path was never exercised.
- **`PARTIAL` and `NOT VERIFIED` are recorded as themselves**, never rounded up to a
  pass and never left out. They mean the suite could not support a verdict, which is
  information, not a gap to tidy away.
- **Whether the host `e2fsck` was run afterwards, and its result.** Hash-clean is not
  fsck-clean.

`BENCHMARK_RESULTS.md` stays what it is: the curated reference figures and the rules
for comparing them. `BENCHMARK_RUNS.md` is the raw append-only log every one of those
figures can be traced back to.

## Test media and test data

`docs/TEST_DATA.md` is the **single reference for preparing every kind of test media**:
the E2E emulator volume images, the scripted VeraCrypt benchmark drive, and the three
LUKS drives (4-partition LUKS1/2 × FAT32/exFAT, plus LUKS1+ext4 and LUKS2+ext4). It
covers the per-case file contract, how to add a cipher, hash, filesystem or container
format, the fixture tree and what each fixture stresses, and the host-computed manifest.

Preparation commands belong in that file and nowhere else. They were previously
duplicated between it and `docs/LUKS_SUPPORT.md`, which is how a stale `cryptsetup`
invocation gets pasted; `LUKS_SUPPORT.md` now holds the design evaluation only.

## Constraints

- **Do not push to mainline** unless explicitly asked. Commit to the working
  branch.
- Unless a tag is created, nothing reaches F-Droid or Google Play, so landing
  fixes on `main` is safe; tagging is the gate, and every tag goes through it,
  test builds included, so see "Tags" before pushing one.

## Destructive commands

Never hand the user a destructive command bundled with a read-only one, and never
in the same code block. `scripts/prepare_test_usb.sh` repartitions a disk; keep it
visually separated from `verify`/`clean`, and prefer running it yourself over
giving it to the user to paste.

One exception: a matrix-drive restore chained to its own read-back,
`write_matrix_drive.sh … --only LABEL,… && read_matrix_drive.sh …` on the same
drive. The read-back is the restore's next step, not an unrelated read, and
chaining it lets the verification run without a person waiting at the terminal.
Label the block destructive, resolve both device paths from the drive's serial,
and leave out `--yes` so the restore still asks for its typed confirmation.

## Vendored code

`docs/VENDOR_FIXES.md` is the registry of every vendored dependency. Nothing is
vendored without an entry there.

**Adding a library.** Before the vendoring commit lands, add a section recording:

- the upstream repository URL;
- the exact upstream commit pinned, full SHA, not a tag or a branch;
- the date pinned, and the upstream version if it has one;
- **why** it is vendored rather than consumed as a dependency: this is the part
  that gets lost, and without it a later maintainer cannot judge whether the reason
  still holds;
- the licence, and whether it is compatible with this project's GPL-3.0-or-later
  grant (the licence table in `README.md` is the authoritative list: add the new
  entry there, and reference it from the registry rather than restating it);
- an empty patch table, ready for the first local change.

The commit that brings the code in states the same pin in its message, so the
pairing is visible from `git log` alone without opening the doc.

**Patching a vendored library.** Record it in that library's patch table (what,
why, and the commit), and mark the code itself:

```kotlin
// LOCAL PATCH (docs/VENDOR_FIXES.md V3): one line on what upstream does wrong.
```

The in-file marker matters more than it looks: it is what stops a future upstream
merge from silently reverting a fix. A patch with no marker will be lost.

**Pulling upstream.** Follow the shape of `b03705d`: name the old and new commits,
summarise the source changes that affect this project, and state explicitly
for each local patch whether it still applies, was absorbed upstream, or had to be
re-applied. Update the pin in the registry in the same commit.
