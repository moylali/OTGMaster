# Benchmark run log

Append-only. One row per run, newest first. Required by `AGENTS.md` — a run that
exists only in logcat and on the drive did not happen as far as the repo is
concerned.

This file is the raw record. `BENCHMARK_RESULTS.md` holds the curated reference
figures and the rules for comparing them; every figure there should be traceable
to a row here.

## How to read a row

- **Sections** is what `--es tests` actually named. Omitting it runs the read-only
  sections only and skips the five write sections **silently**, so a row that does
  not say what ran proves nothing about the write path.
- **`PARTIAL` / `NOT VERIFIED`** are recorded as themselves. They mean the suite
  declined to claim a verdict it could not support — most often because no remount
  was performed. They are never rounded up to a pass.
- **`e2fsck`** is the host-side check after the run, on the mapped/decrypted device.
  Hash-clean is not fsck-clean. `n/a` means the filesystem is not ext4.
- **Every completed run is here.** A run that did not complete — dead drive, dead USB
  handle, crash, interruption — produced no result and is not logged. A run that
  completed is logged whatever it says, including `FAILED` sections, `PARTIAL`
  verdicts and `*** CONTAMINATED ***` flags. If a row looks bad, that is the point.
- Figures from different devices, different sessions, or with a differing
  block-layer control are **not** comparable. See `BENCHMARK_RESULTS.md`.
- **Commit** is the tree the APK was actually built from. The report stamps itself
  from `git describe` at build time, so a `-dirty` label names a commit the APK is
  *not* — it carries uncommitted work the label does not mention. Commit before
  building. Where a run below was made from a dirty tree, the row says what the APK
  really contained and gives its sha256, because the label alone would send a reader
  to the wrong diff.

---

## Commit hashes after the merge of #313

Rebase-merged, one commit, on top of #312. The PR was tested at `1489e99` on `9aabacd`; the rebase added only #312's commit, which touches none of the same files.

| In the PR | On `main` | |
|---|---|---|
| `1489e99` | `dee4819` | probe: log why a partition with no recognised filesystem is offered for unlock |

## Commit hashes after the merge of #312

Rebase-merged, one commit.

| In the PR | On `main` | |
|---|---|---|
| `566a7ac` | `eeae63e` | libaums: name INQUIRY, TEST UNIT READY, READ CAPACITY and REQUEST SENSE in the log |

## Commit hashes after the merge of #302

Rebase-merged, four commits: three verifier fixes and the hash table for #301.

| In the PR | On `main` | |
|---|---|---|
| `59ae72f` | `4c53c99` | verify_matrix_drive: mount APFS under /run/user, not beside the images |
| `3b2398e` | `b4f3fc5` | volume_baseline: write the compare capture beside the baselines, and remove it |
| `7a6d30a` | `db96238` | verify_matrix_drive: report a vold superblock touch on plain ext2/ext3 as an Android mount |
| `5f0f1e9` | `9aabacd` | docs: hash table for #301 |

## Commit hashes after the merge of #301

Rebase-merged, one commit: the version bump after the v0.5.5 tag.

| In the PR | On `main` | |
|---|---|---|
| `275cc50` | `6d6d4a1` | chore: bump to 0.5.6 (55) after the v0.5.5 tag |

## Commit hashes after the merge of #300

Rebase-merged, one commit: the v0.5.5 regression report and the 0.5.5 matrix runs. `v0.5.5` is tagged on `5cc8cea`.

| In the PR | On `main` | |
|---|---|---|
| `8cd654c` | `5cc8cea` | docs: v0.5.5 regression report and the 0.5.5 matrix runs (tagged `v0.5.5`) |

## Commit hashes after the merge of #293

Rebase-merged, one commit: the hash tables for #277 and #290. `acc6b13` is the commit the 0.5.5 matrix below ran.

| In the PR | On `main` | |
|---|---|---|
| `d2d2ced` | `acc6b13` | docs: hash tables for #277 and #290 |

## 2026-12-13 to 12-18: 0.5.5 on the Galaxy Tab A9+, the OnePlus 7 and the Pixel 7 Pro, all five drives

Benchmark build `0.5.5-bench (54) commit acc6b13` (`main`; its app tree is `106cfe3`'s, the head of #290) on every run: Galaxy Tab A9+ (SM-X210, Android 16, SDK 36), OnePlus 7 (GM1901, LineageOS 23.2, Android 16, SDK 36, `KEEP_AWAKE=1`) and Pixel 7 Pro (Android 17, SDK 37). Sections: free, block, dir, path, seq, random, opens, write, unaligned, correct, bigwrite, fixtures, one partition per run via `sequence_runs.sh`, which leaves bigwrite out on D5's FMT and ENC_TO partitions. `Started` is the phone's clock. Drive 2 is 2/2 (…EF451). The OnePlus ran Drive 5/1 (…EF449); the Tab and the Pixel ran 5/2 (…EF455). Every sequence ended with the app's Eject.

The Tab logged USB resets and recovered from each: 44 in tab-055a (up to 9 in one run, D1FAT32 and D4BLEXFAT) and 11 in tab-055b. The OnePlus and the Pixel logged none.

1. **tab-055a, D2/2.** D2VCFAT32's report came back from the Tab as an empty file. Its logcat holds the whole run, `=== benchmark finished ===` included, so the row is taken from there. The next partition, D2VCEXFAT, showed no app activity after about 21:59 and was stopped by the sequence's 3-hour timeout at 00:44, with no result and no confirmed Eject. It is not logged. The laptop check that followed was ALL CLEAN, and the whole drive ran again as tab-055b with every partition passing. The cause of the stall is not identified; none of the other 152 runs stalled.
2. **px-055a, D3EXT2.** The Pixel was locked when the D3 sequence started, and the sequence gave up after 3 hours. The queued run then started on its own when the phone was unlocked at 06:59 and completed, so it is logged here from its logcat. D3 then ran again in full as px-055b. Two other Pixel starts produced nothing: px-055a's D2/2 sequence stopped before its first partition when the phone dropped off the network, and the D2/2 runs are px-055b's.

Host check, each drive read back on the laptop after each phone (`read_matrix_drive.sh` + `verify_matrix_drive.py`, or `verify_d5.sh` for D5):
- Before the round, on 12-14, D3L1EXFAT, D3EXT2 and D3EXT3 were restored from their build images. D3L1EXFAT had 2098 MiB allocated with no file owning it (a leak left from the 0.5.4 round, invisible to `fsck.exfat`), and D3EXT2/EXT3 had the superblock Android's mount wrote in that round. The pre-round D1 check failed all four APFS partitions without reading them: with the read-backs on the otgdata drive, AppArmor refused `fusermount3` there. The verifier now mounts APFS under `/run/user` (`94b3880`), and D1 was then ALL CLEAN.
- D1 after the Tab (`matrix/d1-after-tab-055a.md`), the OnePlus (`d1-after-op-055a.md`) and the Pixel (`d1-after-px-055a.md`): **ALL CLEAN** each time.
- D2/2 after tab-055a (`d2copy-after-tab-055a-v2.md`), tab-055b, the OnePlus and px-055b: **ALL CLEAN** each time. One earlier attempt after tab-055a stopped when the laptop's disk filled (`d2copy-after-tab-055a-diskfull.md`); that is the laptop's failure, and the rerun on otgdata was clean.
- D3 after the Tab (`d3-after-tab-055a.md`): **ALL CLEAN**. After the OnePlus (`d3-after-op-055a.md`): **8 of 10 clean**. D3EXT2 and D3EXT3 each had 10 superblock bytes changed: s_mtime and s_wtime (12-17 13:35:45, the minute of the app's Eject), s_mnt_count 0 to 1, and s_kbytes_written 0 to 8. The sequence log shows Android unmounting both partitions right after the Eject, so Android's vold mounted them once the app let go. `e2fsck` was clean and every fixture matched. The owner accepted the cell on 12-18. `verify_matrix_drive.py` now reports exactly that change as "Android mount" and still fails any other byte (`5c7986c`). These verifier commits are on `fix/verify-apfs-mountpoint`, not yet on `main`. After px-055b (`d3-after-px-055b.md`): **ALL CLEAN**, and both superblocks are byte-identical to the post-OnePlus copies, so the Pixel did not write them.
- D4 after the Tab, the OnePlus and the Pixel (`d4-after-px-055a.md`): **ALL CLEAN** each time. The eight read-only ext2 and ext3 partitions are unchanged byte for byte.
- D5/1 after the OnePlus (`d5-laptopcheck-op-055a.out`): **10/10 clean**, every manifest file matched.
- D5/2 after the Pixel (`d5b-laptopcheck-px-055a.out`): **10/10 clean**. After the Tab, the first check flagged 17 fixture files on each of p7 to p10. The host-side manifests and baselines for those four partitions predated their refill on 11-14; the drive's own `BENCH/MANIFEST.txt` matched every file. With manifests and baselines from the refilled partitions, the recheck (`d5b-laptopcheck-tab-055a-recheck.out`) was **10/10 clean** and p7 to p10 showed NO CHANGE.

### Galaxy Tab A9+

| Run | Partition | Started | Write verify | bigwrite | Drive list during bigwrite | Fixtures |
|---|---|---|---|---|---|---|
| tab-055a-d2blfat32 | D2BLFAT32 | 12-13 21:06 | ALL PASSED | 2.2 GB at 5.34 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 14.33 MB/s | 552, slowest 524 ms, 0 over 1 s | ALL 20974 MATCHED |
| tab-055a-d2vcfat32 | D2VCFAT32 | 12-13 21:23 | ALL PASSED | 2.2 GB at 5.13 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 12.99 MB/s | 583, slowest 532 ms, 0 over 1 s | ALL 20958 MATCHED (from logcat¹) |
| tab-055b-d2blfat32 | D2BLFAT32 | 12-14 21:03 | ALL PASSED | 2.2 GB at 5.37 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 14.83 MB/s | 539, slowest 532 ms, 0 over 1 s | ALL 20974 MATCHED |
| tab-055b-d2vcfat32 | D2VCFAT32 | 12-14 21:19 | ALL PASSED | 2.2 GB at 5.32 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 13.43 MB/s | 560, slowest 525 ms, 0 over 1 s | ALL 20958 MATCHED |
| tab-055b-d2vcexfat | D2VCEXFAT | 12-14 21:36 | ALL PASSED | 2.2 GB at 5.01 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 12.33 MB/s | 518, slowest 525 ms, 0 over 1 s | ALL 20974 MATCHED |
| tab-055b-d2vcntfs | D2VCNTFS | 12-14 21:56 | ALL PASSED | 2.2 GB at 2.31 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 15.09 MB/s | 819, slowest 532 ms, 0 over 1 s | ALL 20919 MATCHED |
| tab-055b-d2vcext4 | D2VCEXT4 | 12-14 22:21 | ALL PASSED | 2.2 GB at 4.00 MB/s; tree skipped, 467 MB free, needs 697 MB; read back 11.12 MB/s | 627, slowest 525 ms, 0 over 1 s | ALL 21071 MATCHED |
| tab-055b-d2l1fat32 | D2L1FAT32 | 12-14 22:42 | ALL PASSED | 2.2 GB at 5.30 MB/s; tree skipped, 569 MB free, needs 697 MB; read back 13.26 MB/s | 562, slowest 524 ms, 0 over 1 s | ALL 20953 MATCHED |
| tab-055b-d2l1ext4 | D2L1EXT4 | 12-14 23:00 | ALL PASSED | 2.2 GB at 4.11 MB/s; tree skipped, 465 MB free, needs 697 MB; read back 11.02 MB/s | 622, slowest 536 ms, 0 over 1 s | ALL 21024 MATCHED |
| tab-055b-d2l2exfat | D2L2EXFAT | 12-14 23:21 | ALL PASSED | 2.2 GB at 4.76 MB/s; tree skipped, 557 MB free, needs 696 MB; read back 11.10 MB/s | 546, slowest 524 ms, 0 over 1 s | ALL 20942 MATCHED |
| tab-055b-d2l4ext4 | D2L4EXT4 | 12-14 23:41 | ALL PASSED | 2.2 GB at 3.77 MB/s; tree skipped, 451 MB free, needs 697 MB; read back 11.09 MB/s | 653, slowest 534 ms, 0 over 1 s | ALL 20888 MATCHED |
| tab-055b-d2l4ntfs | D2L4NTFS | 12-15 00:03 | ALL PASSED | 2.2 GB at 2.26 MB/s; tree skipped, 592 MB free, needs 697 MB; read back 15.06 MB/s | 831, slowest 535 ms, 0 over 1 s | ALL 20927 MATCHED |
| tab-055a-d3ext2 | D3EXT2 | 12-15 09:04 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21821 MATCHED |
| tab-055a-d3ext3 | D3EXT3 | 12-15 09:10 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21883 MATCHED |
| tab-055a-d3l1exfat | D3L1EXFAT | 12-15 09:16 | ALL PASSED | 2.2 GB at 5.44 MB/s; tree skipped, 572 MB free, needs 696 MB; read back 12.41 MB/s | 501, slowest 520 ms, 0 over 1 s | ALL 20929 MATCHED |
| tab-055a-d3l1ntfs | D3L1NTFS | 12-15 09:35 | ALL PASSED | 2.2 GB at 2.12 MB/s; tree skipped, 606 MB free, needs 697 MB; read back 14.17 MB/s | 887, slowest 532 ms, 0 over 1 s | ALL 20920 MATCHED |
| tab-055a-d3l2fat32 | D3L2FAT32 | 12-15 10:02 | ALL PASSED | 2.2 GB at 5.00 MB/s; tree skipped, 554 MB free, needs 697 MB; read back 13.06 MB/s | 593, slowest 534 ms, 0 over 1 s | ALL 20913 MATCHED |
| tab-055a-d3l2ntfs | D3L2NTFS | 12-15 10:21 | ALL PASSED | 2.2 GB at 2.25 MB/s; tree skipped, 592 MB free, needs 697 MB; read back 14.79 MB/s | 835, slowest 536 ms, 0 over 1 s | ALL 20925 MATCHED |
| tab-055a-d3l2ext4 | D3L2EXT4 | 12-15 10:47 | ALL PASSED | 2.2 GB at 3.90 MB/s; tree skipped, 451 MB free, needs 697 MB; read back 12.13 MB/s | 625, slowest 532 ms, 0 over 1 s | ALL 20939 MATCHED |
| tab-055a-d3l4fat32 | D3L4FAT32 | 12-15 11:09 | ALL PASSED | 2.2 GB at 3.42 MB/s; tree skipped, 554 MB free, needs 697 MB; read back 12.63 MB/s | 805, slowest 524 ms, 0 over 1 s | ALL 20972 MATCHED |
| tab-055a-d3l4exfat | D3L4EXFAT | 12-15 11:31 | ALL PASSED | 2.2 GB at 3.41 MB/s; tree skipped, 557 MB free, needs 696 MB; read back 12.32 MB/s | 668, slowest 526 ms, 0 over 1 s | ALL 20910 MATCHED |
| tab-055a-d3blntfs | D3BLNTFS | 12-15 11:55 | ALL PASSED | 2.2 GB at 2.17 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 14.61 MB/s | 863, slowest 541 ms, 0 over 1 s | ALL 21023 MATCHED |
| tab-055a-vc_ats_argon_pim0 | VC_ATS_ARGON_PIM0 | 12-16 10:40 | ALL PASSED | 2.2 GB at 4.86 MB/s; read back 9.67 MB/s; 251 tree files verified after remount | 771, slowest 506 ms, 0 over 1 s | ALL 20902 MATCHED |
| tab-055a-vc_sta_argon_pim1 | VC_STA_ARGON_PIM1 | 12-16 11:03 | ALL PASSED | 2.2 GB at 4.41 MB/s; read back 9.74 MB/s; 245 tree files verified after remount | 693, slowest 505 ms, 0 over 1 s | ALL 20965 MATCHED |
| tab-055a-vc_two_sha512_pim0 | VC_TWO_SHA512_PIM0 | 12-16 11:27 | ALL PASSED | 2.2 GB at 2.19 MB/s; read back 15.29 MB/s; 251 tree files verified after remount | 1629, slowest 510 ms, 0 over 1 s | ALL 20962 MATCHED |
| tab-055a-vc_at_argon_pim1 | VC_AT_ARGON_PIM1 | 12-16 12:11 | ALL PASSED | 2.2 GB at 4.39 MB/s; read back 10.66 MB/s; 245 tree files verified after remount | 660, slowest 506 ms, 0 over 1 s | ALL 20950 MATCHED |
| tab-055a-vc_sa_sha512_pim1 | VC_SA_SHA512_PIM1 | 12-16 12:38 | ALL PASSED | 2.2 GB at 4.01 MB/s; read back 10.35 MB/s; 251 tree files verified after remount | 856, slowest 506 ms, 0 over 1 s | ALL 20915 MATCHED |
| tab-055a-vc_ts_argon_pim31 | VC_TS_ARGON_PIM31 | 12-16 13:00 | ALL PASSED | 2.2 GB at 4.69 MB/s; read back 10.40 MB/s; 245 tree files verified after remount | 768, slowest 507 ms, 0 over 1 s | ALL 20984 MATCHED |
| tab-055a-fmt_exfat | FMT_EXFAT | 12-16 13:33 | ALL PASSED | not run | no bigwrite | ALL 20027 MATCHED |
| tab-055a-fmt_fat32 | FMT_FAT32 | 12-16 13:38 | ALL PASSED | not run | no bigwrite | ALL 20027 MATCHED |
| tab-055a-enc_to_exfat | ENC_TO_EXFAT | 12-16 13:43 | ALL PASSED | not run | no bigwrite | ALL 20027 MATCHED |
| tab-055a-enc_to_fat32 | ENC_TO_FAT32 | 12-16 13:47 | ALL PASSED | not run | no bigwrite | ALL 20027 MATCHED |
| tab-055a-d1fat32 | D1FAT32 | 12-16 21:14 | ALL PASSED | 2.2 GB at 5.90 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 18.52 MB/s | 474, slowest 526 ms, 0 over 1 s | ALL 20995 MATCHED |
| tab-055a-d1exfat | D1EXFAT | 12-16 21:28 | ALL PASSED | 2.2 GB at 6.07 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 18.32 MB/s | 395, slowest 524 ms, 0 over 1 s | ALL 20963 MATCHED |
| tab-055a-d1ntfs | D1NTFS | 12-16 21:43 | ALL PASSED | 2.2 GB at 2.16 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 18.88 MB/s | 822, slowest 547 ms, 0 over 1 s | ALL 21052 MATCHED |
| tab-055a-d1ext4 | D1EXT4 | 12-16 22:06 | ALL PASSED | 2.2 GB at 3.97 MB/s; tree skipped, 468 MB free, needs 697 MB; read back 15.71 MB/s | 562, slowest 534 ms, 0 over 1 s | ALL 20854 MATCHED |
| tab-055a-d1blexfat | D1BLEXFAT | 12-16 22:25 | ALL PASSED | 2.2 GB at 4.71 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 10.84 MB/s | 547, slowest 530 ms, 0 over 1 s | ALL 20898 MATCHED |
| tab-055a-d1blntfs | D1BLNTFS | 12-16 22:44 | ALL PASSED | 2.2 GB at 2.11 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 14.59 MB/s | 870, slowest 540 ms, 0 over 1 s | ALL 20905 MATCHED |
| tab-055a-d1apfsci | D1APFSCI | 12-16 23:10 | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | no bigwrite | ALL 22129 MATCHED |
| tab-055a-d1apfscs | D1APFSCS | 12-16 23:23 | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | no bigwrite | ALL 22024 MATCHED |
| tab-055a-d1apfseci | D1APFSECI | 12-16 23:35 | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | no bigwrite | ALL 21777 MATCHED |
| tab-055a-d1apfsecs | D1APFSECS | 12-16 23:49 | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | no bigwrite | ALL 21911 MATCHED |
| tab-055a-d4vcext2 | D4VCEXT2 | 12-17 06:51 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21948 MATCHED |
| tab-055a-d4vcext3 | D4VCEXT3 | 12-17 06:59 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21956 MATCHED |
| tab-055a-d4l1ext2 | D4L1EXT2 | 12-17 07:06 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21870 MATCHED |
| tab-055a-d4l1ext3 | D4L1EXT3 | 12-17 07:14 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21875 MATCHED |
| tab-055a-d4l2ext2 | D4L2EXT2 | 12-17 07:21 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21678 MATCHED |
| tab-055a-d4l2ext3 | D4L2EXT3 | 12-17 07:29 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21971 MATCHED |
| tab-055a-d4l4ext2 | D4L4EXT2 | 12-17 07:37 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21916 MATCHED |
| tab-055a-d4l4ext3 | D4L4EXT3 | 12-17 07:44 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21846 MATCHED |
| tab-055a-d4blfat32 | D4BLFAT32 | 12-17 07:52 | ALL PASSED | 2.2 GB at 5.16 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 13.47 MB/s | 573, slowest 522 ms, 0 over 1 s | ALL 20918 MATCHED |
| tab-055a-d4blexfat | D4BLEXFAT | 12-17 08:10 | ALL PASSED | 2.2 GB at 4.93 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 13.39 MB/s | 518, slowest 514 ms, 0 over 1 s | ALL 21073 MATCHED |

### OnePlus 7

| Run | Partition | Started | Write verify | bigwrite | Drive list during bigwrite | Fixtures |
|---|---|---|---|---|---|---|
| op-055a-vc_ats_argon_pim0 | VC_ATS_ARGON_PIM0 | 12-17 08:38 | ALL PASSED | 2.2 GB at 6.04 MB/s; read back 20.91 MB/s; 251 tree files verified after remount | 544, slowest 505 ms, 0 over 1 s | ALL 20902 MATCHED |
| op-055a-vc_sta_argon_pim1 | VC_STA_ARGON_PIM1 | 12-17 08:53 | ALL PASSED | 2.2 GB at 6.54 MB/s; read back 21.04 MB/s; 245 tree files verified after remount | 429, slowest 503 ms, 0 over 1 s | ALL 20965 MATCHED |
| op-055a-vc_two_sha512_pim0 | VC_TWO_SHA512_PIM0 | 12-17 09:08 | ALL PASSED | 2.2 GB at 3.06 MB/s; read back 33.41 MB/s; 251 tree files verified after remount | 1182, slowest 503 ms, 0 over 1 s | ALL 20962 MATCHED |
| op-055a-vc_at_argon_pim1 | VC_AT_ARGON_PIM1 | 12-17 09:40 | ALL PASSED | 2.2 GB at 7.24 MB/s; read back 28.22 MB/s; 245 tree files verified after remount | 369, slowest 503 ms, 0 over 1 s | ALL 20950 MATCHED |
| op-055a-vc_sa_sha512_pim1 | VC_SA_SHA512_PIM1 | 12-17 09:54 | ALL PASSED | 2.2 GB at 6.42 MB/s; read back 24.61 MB/s; 251 tree files verified after remount | 480, slowest 502 ms, 0 over 1 s | ALL 20027 MATCHED |
| op-055a-vc_ts_argon_pim31 | VC_TS_ARGON_PIM31 | 12-17 10:08 | ALL PASSED | 2.2 GB at 8.14 MB/s; read back 25.01 MB/s; 245 tree files verified after remount | 468, slowest 502 ms, 0 over 1 s | ALL 20984 MATCHED |
| op-055a-fmt_exfat | FMT_EXFAT | 12-17 10:30 | ALL PASSED | not run | no bigwrite | ALL 20027 MATCHED |
| op-055a-fmt_fat32 | FMT_FAT32 | 12-17 10:34 | ALL PASSED | not run | no bigwrite | ALL 20027 MATCHED |
| op-055a-enc_to_exfat | ENC_TO_EXFAT | 12-17 10:39 | ALL PASSED | not run | no bigwrite | ALL 20027 MATCHED |
| op-055a-enc_to_fat32 | ENC_TO_FAT32 | 12-17 10:42 | ALL PASSED | not run | no bigwrite | ALL 20027 MATCHED |
| op-055a-d3ext2 | D3EXT2 | 12-17 11:32 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21821 MATCHED |
| op-055a-d3ext3 | D3EXT3 | 12-17 11:36 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21883 MATCHED |
| op-055a-d3l1exfat | D3L1EXFAT | 12-17 11:40 | ALL PASSED | 2.2 GB at 9.57 MB/s; tree skipped, 572 MB free, needs 696 MB; read back 32.23 MB/s | 272, slowest 863 ms, 0 over 1 s | ALL 20929 MATCHED |
| op-055a-d3l1ntfs | D3L1NTFS | 12-17 11:51 | ALL PASSED | 2.2 GB at 3.18 MB/s; tree skipped, 606 MB free, needs 697 MB; read back 33.36 MB/s | 573, slowest 524 ms, 0 over 1 s | ALL 20920 MATCHED |
| op-055a-d3l2fat32 | D3L2FAT32 | 12-17 12:09 | ALL PASSED | 2.2 GB at 8.24 MB/s; tree skipped, 554 MB free, needs 697 MB; read back 31.62 MB/s | 340, slowest 520 ms, 0 over 1 s | ALL 20913 MATCHED |
| op-055a-d3l2ntfs | D3L2NTFS | 12-17 12:20 | ALL PASSED | 2.2 GB at 3.22 MB/s; tree skipped, 592 MB free, needs 697 MB; read back 31.65 MB/s | 573, slowest 521 ms, 0 over 1 s | ALL 20925 MATCHED |
| op-055a-d3l2ext4 | D3L2EXT4 | 12-17 12:38 | ALL PASSED | 2.2 GB at 5.86 MB/s; tree skipped, 451 MB free, needs 697 MB; read back 32.14 MB/s | 383, slowest 521 ms, 0 over 1 s | ALL 20939 MATCHED |
| op-055a-d3l4fat32 | D3L4FAT32 | 12-17 12:51 | ALL PASSED | 2.2 GB at 5.68 MB/s; tree skipped, 554 MB free, needs 697 MB; read back 32.26 MB/s | 449, slowest 511 ms, 0 over 1 s | ALL 20972 MATCHED |
| op-055a-d3l4exfat | D3L4EXFAT | 12-17 13:04 | ALL PASSED | 2.2 GB at 5.82 MB/s; tree skipped, 557 MB free, needs 696 MB; read back 31.87 MB/s | 378, slowest 512 ms, 0 over 1 s | ALL 20910 MATCHED |
| op-055a-d3blntfs | D3BLNTFS | 12-17 13:19 | ALL PASSED | 2.2 GB at 3.07 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 34.80 MB/s | 577, slowest 1016 ms, 18 over 1 s | ALL 21023 MATCHED |
| op-055a-d1fat32 | D1FAT32 | 12-17 18:22 | ALL PASSED | 2.2 GB at 9.50 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 45.22 MB/s | 270, slowest 518 ms, 0 over 1 s | ALL 20995 MATCHED |
| op-055a-d1exfat | D1EXFAT | 12-17 18:31 | ALL PASSED | 2.2 GB at 12.72 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 49.75 MB/s | 182, slowest 512 ms, 0 over 1 s | ALL 20963 MATCHED |
| op-055a-d1ntfs | D1NTFS | 12-17 18:39 | ALL PASSED | 2.2 GB at 3.30 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 46.04 MB/s | 521, slowest 520 ms, 0 over 1 s | ALL 21052 MATCHED |
| op-055a-d1ext4 | D1EXT4 | 12-17 18:54 | ALL PASSED | 2.2 GB at 6.82 MB/s; tree skipped, 468 MB free, needs 697 MB; read back 51.33 MB/s | 296, slowest 520 ms, 0 over 1 s | ALL 20854 MATCHED |
| op-055a-d1blexfat | D1BLEXFAT | 12-17 19:04 | ALL PASSED | 2.2 GB at 9.31 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 36.04 MB/s | 254, slowest 511 ms, 0 over 1 s | ALL 20898 MATCHED |
| op-055a-d1blntfs | D1BLNTFS | 12-17 19:14 | ALL PASSED | 2.2 GB at 3.10 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 34.39 MB/s | 567, slowest 522 ms, 0 over 1 s | ALL 20905 MATCHED |
| op-055a-d1apfsci | D1APFSCI | 12-17 19:30 | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | no bigwrite | ALL 22129 MATCHED |
| op-055a-d1apfscs | D1APFSCS | 12-17 19:37 | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | no bigwrite | ALL 22024 MATCHED |
| op-055a-d1apfseci | D1APFSECI | 12-17 19:43 | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | no bigwrite | ALL 21777 MATCHED |
| op-055a-d1apfsecs | D1APFSECS | 12-17 19:51 | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | no bigwrite | ALL 21911 MATCHED |
| op-055a-d4vcext2 | D4VCEXT2 | 12-17 21:12 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21948 MATCHED |
| op-055a-d4vcext3 | D4VCEXT3 | 12-17 21:16 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21956 MATCHED |
| op-055a-d4l1ext2 | D4L1EXT2 | 12-17 21:20 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21870 MATCHED |
| op-055a-d4l1ext3 | D4L1EXT3 | 12-17 21:25 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21875 MATCHED |
| op-055a-d4l2ext2 | D4L2EXT2 | 12-17 21:29 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21678 MATCHED |
| op-055a-d4l2ext3 | D4L2EXT3 | 12-17 21:33 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21971 MATCHED |
| op-055a-d4l4ext2 | D4L4EXT2 | 12-17 21:38 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21916 MATCHED |
| op-055a-d4l4ext3 | D4L4EXT3 | 12-17 21:42 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21846 MATCHED |
| op-055a-d4blfat32 | D4BLFAT32 | 12-17 21:46 | ALL PASSED | 2.2 GB at 7.46 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 30.87 MB/s | 366, slowest 511 ms, 0 over 1 s | ALL 20918 MATCHED |
| op-055a-d4blexfat | D4BLEXFAT | 12-17 21:58 | ALL PASSED | 2.2 GB at 9.58 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 32.98 MB/s | 264, slowest 502 ms, 0 over 1 s | ALL 21073 MATCHED |
| op-055a-d2blfat32 | D2BLFAT32 | 12-18 07:02 | ALL PASSED | 2.2 GB at 7.94 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 33.89 MB/s | 340, slowest 520 ms, 0 over 1 s | ALL 20974 MATCHED |
| op-055a-d2vcfat32 | D2VCFAT32 | 12-18 07:14 | ALL PASSED | 2.2 GB at 8.29 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 31.64 MB/s | 331, slowest 521 ms, 0 over 1 s | ALL 20958 MATCHED |
| op-055a-d2vcexfat | D2VCEXFAT | 12-18 07:24 | ALL PASSED | 2.2 GB at 9.32 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 32.60 MB/s | 271, slowest 512 ms, 0 over 1 s | ALL 20974 MATCHED |
| op-055a-d2vcntfs | D2VCNTFS | 12-18 07:36 | ALL PASSED | 2.2 GB at 3.20 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 32.53 MB/s | 574, slowest 521 ms, 0 over 1 s | ALL 20919 MATCHED |
| op-055a-d2vcext4 | D2VCEXT4 | 12-18 07:53 | ALL PASSED | 2.2 GB at 6.38 MB/s; tree skipped, 467 MB free, needs 697 MB; read back 33.79 MB/s | 355, slowest 522 ms, 0 over 1 s | ALL 21071 MATCHED |
| op-055a-d2l1fat32 | D2L1FAT32 | 12-18 08:05 | ALL PASSED | 2.2 GB at 8.70 MB/s; tree skipped, 569 MB free, needs 697 MB; read back 32.43 MB/s | 320, slowest 519 ms, 0 over 1 s | ALL 20953 MATCHED |
| op-055a-d2l1ext4 | D2L1EXT4 | 12-18 08:16 | ALL PASSED | 2.2 GB at 6.45 MB/s; tree skipped, 465 MB free, needs 697 MB; read back 33.59 MB/s | 353, slowest 521 ms, 0 over 1 s | ALL 21024 MATCHED |
| op-055a-d2l2exfat | D2L2EXFAT | 12-18 08:28 | ALL PASSED | 2.2 GB at 9.32 MB/s; tree skipped, 557 MB free, needs 696 MB; read back 32.28 MB/s | 269, slowest 516 ms, 0 over 1 s | ALL 20942 MATCHED |
| op-055a-d2l4ext4 | D2L4EXT4 | 12-18 08:39 | ALL PASSED | 2.2 GB at 6.11 MB/s; tree skipped, 451 MB free, needs 697 MB; read back 32.64 MB/s | 368, slowest 521 ms, 0 over 1 s | ALL 20888 MATCHED |
| op-055a-d2l4ntfs | D2L4NTFS | 12-18 08:51 | ALL PASSED | 2.2 GB at 3.19 MB/s; tree skipped, 592 MB free, needs 697 MB; read back 31.16 MB/s | 575, slowest 521 ms, 0 over 1 s | ALL 20927 MATCHED |

### Pixel 7 Pro

| Run | Partition | Started | Write verify | bigwrite | Drive list during bigwrite | Fixtures |
|---|---|---|---|---|---|---|
| px-055a-d1fat32 | D1FAT32 | 12-17 08:44 | ALL PASSED | 2.2 GB at 8.67 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 37.27 MB/s | 296, slowest 524 ms, 0 over 1 s | ALL 20995 MATCHED |
| px-055a-d1exfat | D1EXFAT | 12-17 09:00 | ALL PASSED | 2.2 GB at 10.50 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 47.30 MB/s | 208, slowest 546 ms, 0 over 1 s | ALL 20963 MATCHED |
| px-055a-d1ntfs | D1NTFS | 12-17 09:09 | ALL PASSED | 2.2 GB at 3.03 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 31.15 MB/s | 561, slowest 586 ms, 0 over 1 s | ALL 21052 MATCHED |
| px-055a-d1ext4 | D1EXT4 | 12-17 09:26 | ALL PASSED | 2.2 GB at 5.99 MB/s; tree skipped, 468 MB free, needs 697 MB; read back 45.19 MB/s | 333, slowest 569 ms, 0 over 1 s | ALL 20854 MATCHED |
| px-055a-d1blexfat | D1BLEXFAT | 12-17 09:37 | ALL PASSED | 2.2 GB at 7.52 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 40.28 MB/s | 286, slowest 545 ms, 0 over 1 s | ALL 20898 MATCHED |
| px-055a-d1blntfs | D1BLNTFS | 12-17 09:48 | ALL PASSED | 2.2 GB at 2.79 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 28.52 MB/s | 616, slowest 569 ms, 0 over 1 s | ALL 20905 MATCHED |
| px-055a-d1apfsci | D1APFSCI | 12-17 10:06 | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | no bigwrite | ALL 22129 MATCHED |
| px-055a-d1apfscs | D1APFSCS | 12-17 10:16 | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | no bigwrite | ALL 22024 MATCHED |
| px-055a-d1apfseci | D1APFSECI | 12-17 10:26 | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | no bigwrite | ALL 21777 MATCHED |
| px-055a-d1apfsecs | D1APFSECS | 12-17 10:35 | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | SKIPPED — read-only: OTG Master reads APFS but cannot write to it | no bigwrite | ALL 21911 MATCHED |
| px-055b-d2blfat32 | D2BLFAT32 | 12-17 12:54 | ALL PASSED | 2.2 GB at 6.08 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 35.23 MB/s | 403, slowest 570 ms, 0 over 1 s | ALL 20974 MATCHED |
| px-055b-d2vcfat32 | D2VCFAT32 | 12-17 13:06 | ALL PASSED | 2.2 GB at 7.14 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 34.46 MB/s | 357, slowest 569 ms, 0 over 1 s | ALL 20958 MATCHED |
| px-055b-d2vcexfat | D2VCEXFAT | 12-17 13:18 | ALL PASSED | 2.2 GB at 7.09 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 35.49 MB/s | 318, slowest 545 ms, 0 over 1 s | ALL 20974 MATCHED |
| px-055b-d2vcntfs | D2VCNTFS | 12-17 13:30 | ALL PASSED | 2.2 GB at 2.88 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 21.92 MB/s | 635, slowest 574 ms, 0 over 1 s | ALL 20919 MATCHED |
| px-055b-d2vcext4 | D2VCEXT4 | 12-17 13:49 | ALL PASSED | 2.2 GB at 5.37 MB/s; tree skipped, 467 MB free, needs 697 MB; read back 35.55 MB/s | 395, slowest 579 ms, 0 over 1 s | ALL 21071 MATCHED |
| px-055b-d2l1fat32 | D2L1FAT32 | 12-17 14:02 | ALL PASSED | 2.2 GB at 6.89 MB/s; tree skipped, 569 MB free, needs 697 MB; read back 34.81 MB/s | 366, slowest 573 ms, 0 over 1 s | ALL 20953 MATCHED |
| px-055b-d2l1ext4 | D2L1EXT4 | 12-17 14:13 | ALL PASSED | 2.2 GB at 5.38 MB/s; tree skipped, 465 MB free, needs 697 MB; read back 35.39 MB/s | 398, slowest 575 ms, 0 over 1 s | ALL 21024 MATCHED |
| px-055b-d2l2exfat | D2L2EXFAT | 12-17 14:26 | ALL PASSED | 2.2 GB at 7.36 MB/s; tree skipped, 557 MB free, needs 696 MB; read back 34.72 MB/s | 309, slowest 544 ms, 0 over 1 s | ALL 20942 MATCHED |
| px-055b-d2l4ext4 | D2L4EXT4 | 12-17 14:38 | ALL PASSED | 2.2 GB at 5.21 MB/s; tree skipped, 451 MB free, needs 697 MB; read back 34.44 MB/s | 408, slowest 570 ms, 0 over 1 s | ALL 20888 MATCHED |
| px-055b-d2l4ntfs | D2L4NTFS | 12-17 14:51 | ALL PASSED | 2.2 GB at 2.85 MB/s; tree skipped, 592 MB free, needs 697 MB; read back 24.80 MB/s | 630, slowest 576 ms, 0 over 1 s | ALL 20927 MATCHED |
| px-055a-vc_ats_argon_pim0 | VC_ATS_ARGON_PIM0 | 12-17 18:25 | ALL PASSED | 2.2 GB at 4.78 MB/s; read back 25.83 MB/s; 251 tree files verified after remount | 643, slowest 520 ms, 0 over 1 s | ALL 20902 MATCHED |
| px-055a-vc_sta_argon_pim1 | VC_STA_ARGON_PIM1 | 12-17 18:43 | ALL PASSED | 2.2 GB at 6.39 MB/s; read back 27.19 MB/s; 245 tree files verified after remount | 418, slowest 513 ms, 0 over 1 s | ALL 20965 MATCHED |
| px-055a-vc_two_sha512_pim0 | VC_TWO_SHA512_PIM0 | 12-17 18:57 | ALL PASSED | 2.2 GB at 2.55 MB/s; read back 20.07 MB/s; 251 tree files verified after remount | 1351, slowest 528 ms, 0 over 1 s | ALL 20962 MATCHED |
| px-055a-vc_at_argon_pim1 | VC_AT_ARGON_PIM1 | 12-17 19:34 | ALL PASSED | 2.2 GB at 5.71 MB/s; read back 31.01 MB/s; 245 tree files verified after remount | 438, slowest 518 ms, 0 over 1 s | ALL 20950 MATCHED |
| px-055a-vc_sa_sha512_pim1 | VC_SA_SHA512_PIM1 | 12-17 19:50 | ALL PASSED | 2.2 GB at 4.74 MB/s; read back 28.19 MB/s; 251 tree files verified after remount | 590, slowest 513 ms, 0 over 1 s | ALL 20915 MATCHED |
| px-055a-vc_ts_argon_pim31 | VC_TS_ARGON_PIM31 | 12-17 20:06 | ALL PASSED | 2.2 GB at 7.10 MB/s; read back 30.53 MB/s; 245 tree files verified after remount | 484, slowest 514 ms, 0 over 1 s | ALL 20984 MATCHED |
| px-055a-fmt_exfat | FMT_EXFAT | 12-17 20:27 | ALL PASSED | not run | no bigwrite | ALL 20027 MATCHED |
| px-055a-fmt_fat32 | FMT_FAT32 | 12-17 20:31 | ALL PASSED | not run | no bigwrite | ALL 20027 MATCHED |
| px-055a-enc_to_exfat | ENC_TO_EXFAT | 12-17 20:36 | ALL PASSED | not run | no bigwrite | ALL 20027 MATCHED |
| px-055a-enc_to_fat32 | ENC_TO_FAT32 | 12-17 20:40 | ALL PASSED | not run | no bigwrite | ALL 20027 MATCHED |
| px-055a-d3ext2 | D3EXT2 | 12-18 07:00 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21821 MATCHED (from logcat²) |
| px-055b-d3ext2 | D3EXT2 | 12-18 07:16 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21821 MATCHED |
| px-055b-d3ext3 | D3EXT3 | 12-18 07:20 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21883 MATCHED |
| px-055b-d3l1exfat | D3L1EXFAT | 12-18 07:24 | ALL PASSED | 2.2 GB at 7.39 MB/s; tree skipped, 572 MB free, needs 696 MB; read back 35.22 MB/s | 312, slowest 543 ms, 0 over 1 s | ALL 20929 MATCHED |
| px-055b-d3l1ntfs | D3L1NTFS | 12-18 07:36 | ALL PASSED | 2.2 GB at 2.83 MB/s; tree skipped, 606 MB free, needs 697 MB; read back 21.93 MB/s | 646, slowest 574 ms, 0 over 1 s | ALL 20920 MATCHED |
| px-055b-d3l2fat32 | D3L2FAT32 | 12-18 07:56 | ALL PASSED | 2.2 GB at 6.65 MB/s; tree skipped, 554 MB free, needs 697 MB; read back 34.48 MB/s | 377, slowest 575 ms, 0 over 1 s | ALL 20913 MATCHED |
| px-055b-d3l2ntfs | D3L2NTFS | 12-18 08:07 | ALL PASSED | 2.2 GB at 2.85 MB/s; tree skipped, 592 MB free, needs 697 MB; read back 20.96 MB/s | 647, slowest 594 ms, 0 over 1 s | ALL 20925 MATCHED |
| px-055b-d3l2ext4 | D3L2EXT4 | 12-18 08:26 | ALL PASSED | 2.2 GB at 4.92 MB/s; tree skipped, 451 MB free, needs 697 MB; read back 33.86 MB/s | 426, slowest 571 ms, 0 over 1 s | ALL 20939 MATCHED |
| px-055b-d3l4fat32 | D3L4FAT32 | 12-18 08:41 | ALL PASSED | 2.2 GB at 4.58 MB/s; tree skipped, 554 MB free, needs 697 MB; read back 34.00 MB/s | 521, slowest 579 ms, 0 over 1 s | ALL 20972 MATCHED |
| px-055b-d3l4exfat | D3L4EXFAT | 12-18 08:55 | ALL PASSED | 2.2 GB at 4.37 MB/s; tree skipped, 557 MB free, needs 696 MB; read back 34.89 MB/s | 459, slowest 549 ms, 0 over 1 s | ALL 20910 MATCHED |
| px-055b-d3blntfs | D3BLNTFS | 12-18 09:12 | ALL PASSED | 2.2 GB at 2.75 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 22.14 MB/s | 658, slowest 588 ms, 0 over 1 s | ALL 21023 MATCHED |
| px-055a-d4vcext2 | D4VCEXT2 | 12-18 13:11 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21948 MATCHED |
| px-055a-d4vcext3 | D4VCEXT3 | 12-18 13:15 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21956 MATCHED |
| px-055a-d4l1ext2 | D4L1EXT2 | 12-18 13:19 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21870 MATCHED |
| px-055a-d4l1ext3 | D4L1EXT3 | 12-18 13:24 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21875 MATCHED |
| px-055a-d4l2ext2 | D4L2EXT2 | 12-18 13:28 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21678 MATCHED |
| px-055a-d4l2ext3 | D4L2EXT3 | 12-18 13:33 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21971 MATCHED |
| px-055a-d4l4ext2 | D4L4EXT2 | 12-18 13:37 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21916 MATCHED |
| px-055a-d4l4ext3 | D4L4EXT3 | 12-18 13:41 | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | SKIPPED — read-only: it is ext2/ext3 (no extents), which this app reads but cannot yet write without creating files Linux would report as damaged. | no bigwrite | ALL 21846 MATCHED |
| px-055a-d4blfat32 | D4BLFAT32 | 12-18 13:46 | ALL PASSED | 2.2 GB at 6.11 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 32.85 MB/s | 415, slowest 544 ms, 0 over 1 s | ALL 20918 MATCHED |
| px-055a-d4blexfat | D4BLEXFAT | 12-18 13:58 | ALL PASSED | 2.2 GB at 7.86 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 34.86 MB/s | 295, slowest 518 ms, 0 over 1 s | ALL 21073 MATCHED |

## Commit hashes after the merge of #290

Rebase-merged, three commits: card readers try every slot, write-protected and empty volumes say so, a crash is logged at the next start, and long status messages stay up longer. The E2E in the PR ran on `19f06d3`, whose tree is `106cfe3`'s. The test build `test-cardreader-19f06d3` is tagged on `19f06d3`.

| In the PR | On `main` | |
|---|---|---|
| `6fe71f6` | `453fba0` | fix: card readers try every slot; write-protected and empty volumes say so |
| `90be95e` | `037d56c` | feat: a crash is logged at the next start, for Report issue |
| `19f06d3` | `106cfe3` | fix: a long status message stays up long enough to read |

## Commit hashes after the merge of #277

Rebase-merged, four commits: Container Master's form centred in landscape, its tablet screenshots, and the hash tables for #272 and #276.

| In the PR | On `main` | |
|---|---|---|
| `4290a2b` | `497541f` | Container Master: centre the form in landscape, as OTG Master does |
| `58675f7` | `8c676e2` | store: Container Master's first 7-inch tablet screenshots |
| `75adb92` | `b8a461e` | docs: hash tables for #272 and #276 |
| `14b8498` | `aa414f7` | store: 16:9 tablet screenshots, 7-inch retaken and 10-inch added |

## Commit hashes after the merge of #276

Rebase-merged, one commit: the GitHub Pages page for Container Master.

| In the PR | On `main` | |
|---|---|---|
| `4fbf2fb` | `3d6c371` | docs: a GitHub Pages page for Container Master |

## Commit hashes after the merge of #272

Rebase-merged, two commits; `container-v0.1.1` is tagged on `fcac40c`.

| In the PR | On `main` | |
|---|---|---|
| `1ebdf9c` | `ef372aa` | docs: container-v0.1.1 regression report; hash tables for #269 and #271 |
| `5d660a6` | `fcac40c` | docs: the 0.1.1 report names what main adds to the tested tree |

## Commit hashes after the merges of #269 and #271

Both were rebase-merged. #269 (the privacy policy covers Container Master) is one commit. #271
(release builds F-Droid can reproduce; 0.1.1) was rebased onto #269, which touches none of its
files; its E2E reports name `9727ae8`.

| In the PR | On `main` | |
|---|---|---|
| `505402f` | `1a5242d` | docs: the privacy policy covers Container Master; its short description drops "read-only" |
| `69b1842` | `451216c` | fix(container): release builds carry no git commit, so F-Droid can reproduce them; 0.1.1 (2) |
| `8345ecf` | `bbe319d` | store: Container Master's Settings screenshot shows the release build's version row |
| `9727ae8` | `9479b39` | docs: #268's hash table |

## Commit hashes after the merge of #268

#268 (hash tables for #263, #265 and #267; the container-v0.1.0 report's note on main) was
rebase-merged; the tree at `9fa2c8c` is the PR head's.

| In the PR | On `main` | |
|---|---|---|
| `59d189e` | `9fa2c8c` | docs: hash tables for #263, #265 and #267; container-v0.1.0 report notes main's changes since |

## Commit hashes after the merges of #263, #265 and #267

Each was rebase-merged. #263's tree at `84bbc4a` is its PR head's. #265's tree at `bf47177` is
its PR head's. #267 was rebased onto #265, which it does not touch (#265 changed only the two
container E2E scripts); its E2E reports name `2d5a56b`.

| In the PR | On `main` | |
|---|---|---|
| `e1c9645` | `84bbc4a` | docs: container-v0.1.0 regression report on four devices; #262's hash table |
| `f137ed4` | `bf47177` | test(container): every folder the E2E pushes is media-scanned |
| `2d5a56b` | `46a3880` | refactor: OTG Master's module moves to otg-app/, with app as a symlink to it |

## Commit hashes after the merge of #262

#262 (Container Master store screenshots, #261's hash table) was rebase-merged; the tree at
`e1c4a75` is the PR head's. The emulator run in `docs/test-reports/container-v0.1.0.md` names
`5675c07`.

| In the PR | On `main` | |
|---|---|---|
| `6ce9e9c` | `4bd8754` | docs: #261's hash table |
| `5675c07` | `e1c4a75` | store: Container Master's first phone screenshots |

## Commit hashes after the merge of #261

#261 (new icons, Container Master's one-button UI and VeraCrypt parity) was rebase-merged; the
tree at `48ea90a` is the PR head's. Its E2E reports name `ec704ff`.

| In the PR | On `main` | |
|---|---|---|
| `1d995df` | `5a92026` | feat: new icons for both apps on OTG Master's purple, without the padlock |
| `02647ff` | `6145202` | feat(container): one Choose a file button, and Settings as OTG Master's rows and dialogs |
| `0fa80e3` | `01d417c` | fix(container): .tgz files offer Container Master under Open with |
| `aa03115` | `91dccb0` | feat(container): an info icon beside Choose a file lists what opens, and which file to choose in a backup folder |
| `991b864` | `21f3d97` | feat(container): VeraCrypt in Container Master at parity with OTG Master: ciphers, hashes, keyfiles, hidden volumes, protection, backup header |
| `0b47493` | `3cb2556` | test(container): every kind of container opens from a USB drive OTG Master has unlocked |
| `7126447` | `5a29ccf` | fix(container): Report issue only above the log, as in OTG Master |
| `a9c0b62` | `29d02b3` | fix(container): the Donate dialog is OTG Master's |
| `dc07820` | `912d98a` | fix: the HFS+ merge's changelog under 500 characters; mac_samples picks a sparse bundle by its Info.plist |
| `d068ca6` | `23aee2b` | docs: #253's hash table |
| `c83ba9a` | `2037f01` | test(container): pick_folder opens Downloads only when it is not there; a picker left open is closed |
| `2057f14` | `d05ae16` | fix(container): a backup chosen from Downloads opens the folder picker in Download |
| `29a526a` | `331a354` | test(container): pick_folder navigates unless the folder itself is on screen |
| `de5bad7` | `961b947` | test(container): the picker's List View button is found in either case; pushed sparse bundles are media-scanned |
| `cd6ed10` | `e2429ee` | test(container): picks scroll back to Choose a file; an unlock waits for the Open containers panel |
| `ec704ff` | `48ea90a` | test(container): await_result scrolls down to a message below the screen |

## Commit hashes after the merge of #253

#253 (HFS+ and HFSX, read-only, in both apps) was rebase-merged; the tree at `c237c1c` is the PR
head's. Its E2E reports name `14d2eb1`.

| In the PR | On `main` | |
|---|---|---|
| `135bddf` | `5ed9cf5` | vendor: libfshfs ccf175d (release 20260922), read-only HFS+ and HFSX |
| `29d623b` | `d184dde` | feat: Mac drives and disk images formatted HFS+ open read-only |
| `efdfebe` | `8d46667` | fix(hfs): HFS+'s own folders are hidden at the root, as Finder hides them |
| `56e1bde` | `14307fd` | fix(hfs): a disk image is taken for HFS+ only on a plausible volume header; the Mac samples as an E2E case |
| `d079be5` | `857f784` | docs: #250's hash table |
| `65b894f` | `82a698d` | test(container): the E2E picker searches from Downloads, scrolls by the screen's height, and reads all of the Mac samples' checksums |
| `1cb06b1` | `93b5f04` | test(container): the picker goes to Downloads only when it is not there already |
| `4bcab46` | `416280d` | test(container): the picker helpers work on the Pixel 7 Pro's and the Redmi 4's pickers alike |
| `14d2eb1` | `c237c1c` | test(container): swipe_up scrolls inside the Settings panel on wide screens |

## Commit hashes after the merge of #250

#250 (raw disk images in Container Master, F20) was rebase-merged; the tree at `4acd931` is the
PR head's.

| In the PR | On `main` | |
|---|---|---|
| `5c8f339` | `ec89729` | docs: #247's hash table |
| `d8f7701` | `4acd931` | feat(container): raw disk images open read-only, one root per partition (F20) |

## Commit hashes after the merge of #247

#247 (F3 step 2, direct dispatch; the pt-BR store listing from #194) was rebase-merged; the
tree at `2014909` is the PR head's.

| In the PR | On `main` | |
|---|---|---|
| `669d6d0` | `cd772b1` | feat(engine): mount by direct dispatch over the raw device (F3, step 2) |
| `2ab2e18` | `f0f96c1` | docs: #241's hash table |
| `9ef4121` | `7244f90` | Add Brazilian Portuguese (pt-BR) store listing |
| `7230cda` | `011ba5d` | fix(store): the pt-BR listing in plain text, a short description that fits, and Play can create it |
| `341aed9` | `04e6fc5` | fix(i18n): pt-BR plurals, the count in "one" and the "many" form |
| `abcfb22` | `81513bd` | test(e2e): findVisible asks the app again on every retry, not the cached tree |
| `6ca9b10` | `2014909` | docs: record F3 direct dispatch on the OnePlus 7 with Drive 2/2, host-checked CLEAN |

The F3 run below names `669d6d0`, the APK it measured. On `main` that commit is `cd772b1`.

## 2026-11-29: F3 step 2, direct dispatch over the raw device, OnePlus 7, Drive 2/2

`arch/f3-direct-dispatch` at `669d6d0`: DiskMounter hands exFAT, ext, NTFS and APFS the cached
raw device, instead of raw → libaums byte device → raw through FileSystemFactory. FAT32 keeps
libaums' byte adapter. The host evidence is in the commit (DirectDispatchParityTest: both routes
read the same blocks and see the same files on every filesystem, at 512- and 4096-byte blocks).

OnePlus 7 (GM1901, Android 16), **benchmark** build `669d6d0` (SHA-256 `9270b580…`, matched on the
phone), Drive 2/2 (`…EF451`). Every section, `tests=free,block,dir,path,seq,random,opens,write,
unaligned,correct,bigwrite,fixtures`, on AC power at 100%. Every run mounted all 10 of the drive's
partitions through the new route: FAT32, exFAT, NTFS and ext4 inside VeraCrypt, LUKS1, LUKS2,
LUKS2-4K and BitLocker.

| Partition | Write sections | bigwrite (2.2 GB) | Fixtures | Seq read 512 KiB | Cold list dense_short |
|---|---|---|---|---|---|
| D2VCEXFAT (VeraCrypt, exFAT) | write verify, unaligned A and B, correctness: ALL PASSED | 9.32 MB/s; after remount matches; tree SKIPPED (574 MB free) | **ALL 20974 MATCHED** | 33.21 MB/s | 644.1 ms |
| D2VCNTFS (VeraCrypt, NTFS) | ALL PASSED | 3.25 MB/s; matches; tree SKIPPED | **ALL 20919 MATCHED** | 41.36 MB/s | 1334.4 ms |
| D2VCEXT4 (VeraCrypt, ext4) | ALL PASSED | 6.30 MB/s; matches; tree SKIPPED | **ALL 21071 MATCHED** | 38.14 MB/s | 233.1 ms |
| D2L4EXT4 (LUKS2 4K, ext4) | ALL PASSED | 6.16 MB/s; matches; tree SKIPPED | **ALL 20888 MATCHED** | 37.04 MB/s | 262.3 ms |
| D2VCFAT32 (VeraCrypt, FAT32) | ALL PASSED | 8.46 MB/s; matches; tree SKIPPED | **ALL 20958 MATCHED** | 31.64 MB/s | 153.3 ms |

Against the same phone and partitions before the change, the 0.5.3 benchmark build (`20b582c`,
`matrix/op-053b-*`), as bigwrite / seq read 512 KiB / cold list dense_short:

| Partition | 0.5.3 (`20b582c`) | F3 (`669d6d0`) |
|---|---|---|
| D2VCEXFAT | 8.30 / 33.96 MB/s / 638.6 ms | 9.32 / 33.21 MB/s / 644.1 ms |
| D2VCNTFS | 3.12 / 39.82 MB/s / 1379.6 ms | 3.25 / 41.36 MB/s / 1334.4 ms |
| D2VCEXT4 | 6.39 / 33.89 MB/s / 264.3 ms | 6.30 / 38.14 MB/s / 233.1 ms |
| D2VCFAT32 | 7.84 / 31.57 MB/s / 163.6 ms | 8.46 / 31.64 MB/s / 153.3 ms |

D2L4EXT4's bigwrite on `fc67086`, the LUKS fix, earlier the same day: 6.22 MB/s (F3: 6.16).

**Written to the drive:** a 2.2 GB `BENCH_BIG/big.bin` on each of the five partitions, replacing
the one there, and the reports. Ejected at 22:46. **Host check (11-30, laptop read-back, `verify_matrix_drive.py`): Drive 2/2 ALL CLEAN.**
All 10 partitions passed their filesystem checker, and every fixture on each one matched the
manifest. Each `big.bin` (2,200,000,000 B) matched its recipe, including the five F3 wrote.

## Commit hashes after the merge of #241

#241 (LUKS2 with 4096-byte sectors used the wrong XTS tweak) was rebase-merged; the tree at
`6165356` is the PR head's.

| In the PR | On `main` | |
|---|---|---|
| `070b08f` | `3ae7ded` | fix(luks): LUKS2 with 4096-byte sectors used the wrong XTS tweak |
| `a66c116` | `4af9e7a` | docs: record the LUKS2 4K tweak fix on Drives 4 and 2/2, and both host checks |
| `095b300` | `2ab90a6` | docs: #227's hash table; slice 6's D2L2EXFAT writes are host-checked CLEAN |
| `423e9b8` | `6165356` | test(e2e): rebuild the LUKS2-4K images once per checkout, with the dm-crypt tweak |

The hardware rows above name `fc67086`, the fix before it was rebased onto #227; it is
`070b08f` here and `3ae7ded` on `main`.

## Commit hashes after the merge of #227

#227 (slice 6: the screens run in ":ui") was rebase-merged; the tree at `11f6ce1` is the PR
head's.

| In the PR | On `main` | |
|---|---|---|
| `5d70d15` | `9e85806` | feat(arch): the screens run in ":ui", apart from the engine (2b step 2, slice 6) |
| `3d5828c` | `6bcde8b` | docs: record the OnePlus check of the screens in ":ui" (slice 6) |
| `cfcf183` | `7d78168` | docs: record the acceptance test, a copy survives the screen's process dying (slice 6) |
| `07121bf` | `aadc331` | docs: #224's hash table |
| `ceed1c0` | `b8d8070` | fix(e2e): unmount_after_destroy kills the screens' process (slice 6) |
| `33e28b8` | `a7103aa` | fix(e2e): the Cancel unmount and Cancel eject cases look past a stale accessibility cache |
| `9b33e25` | `5699cfc` | fix(arch): an unlock or a benchmark run keeps the engine in the foreground without the screen |
| `97ffdff` | `1ce09b9` | docs: record the write acceptance with ":ui" killed, the provider contract, D4's host check |
| `6e49ab8` | `11f6ce1` | test(e2e): openSlider waits for the drive icon or the slider, whichever shows |

Before the branch was rebased onto `e3fcf2e`, it was `bcc7de2`…`84e6bf5`, and the earlier rows
here name those hashes (`53885ab`, `772acec`, `0cc6bd5`). They map in order to the rows above.

## 2026-11-28: LUKS2 with 4096-byte sectors, the XTS tweak, Drives 4 and 2/2, OnePlus 7

`fix/luks2-4k-iv` at `fc67086` changes the aes-xts-plain64 tweak for LUKS2 volumes with
sectors over 512 bytes. dm-crypt counts it in 512-byte units at every sector size (4K sectors
take tweaks 0, 8, 16, …), and the app counted whole sectors (0, 1, 2, …), as did
`scripts/luks_payload.py`, which built the test images and the drives' LUKS2-4K partitions.
The two agreed with each other and with nothing else, so every test passed. The kernel found
it: `verify_volume.sh` on D4's partitions 5 and 6 opened them with cryptsetup and found no
filesystem. The partitions were converted in place with `luks_payload.py retweak`
(`docs/TEST_DATA.md`).

**Laptop, kernel:**

| Drive | Partitions | Before the conversion | After |
|---|---|---|---|
| D4 (`…EF450`) | D4L4EXT2, D4L4EXT3 | no filesystem found through dm-crypt | CLEAN (`verify_volume.sh`: 21985 and 21915 files) |
| D4 full read-back, fixed verifier | all 10 | — | **ALL CLEAN**; D4L4EXT2 21916/21916, D4L4EXT3 21846/21846 files |
| D2/2 (`…EF451`, the copy of D2) | D2L4EXT4, D2L4NTFS | e2fsck: "journal superblock is corrupt"; NTFS: nothing recognisable | CLEAN on the images (20888 and 20927 files), written back, then CLEAN on `/dev/sdd8` and `/dev/sdd9` |
| D2/2 | the other 8 | CLEAN | untouched |

D2 itself (`…F8A2D62`) is broken: the kernel saw its 10 partitions, then no partition table.
D2/2 replaces it. D3's LUKS2-4K partitions (D3L4FAT32, D3L4EXFAT) are still to convert.

**OnePlus 7 (GM1901, Android 16), benchmark build, D4, read sections and fixtures** (ext2 and
ext3 are read-only in the app, so the write sections SKIPPED):

| Build | Partition | Result |
|---|---|---|
| `d626181` (installed 11-25, the old code) | D4L4EXT2 | mounted; block reads ran; the first directory read failed, "read of 1 blocks at 6624772096 exceeds device (11436032 blocks)": the test fails on the old code |
| `fc67086`, SHA-256 `a1d6f8de…36edc4` matched on the phone | D4L4EXT2 | fixtures **ALL 21916 MATCHED**; seq read 35.07 / 34.84 / 34.85 MB/s |
| `fc67086` | D4L4EXT3 | fixtures **ALL 21846 MATCHED** |

**Written to the drive:** nothing (read-only filesystems; ejected at 17:49). Host check:
D4's next read-back, on 11-29, was **ALL CLEAN** on all 10 partitions.

**2026-11-29, OnePlus 7, benchmark build `fc67086`** (SHA-256 `a1d6f8de…`), Drive 2/2's converted
partitions, write sections and fixtures:

| Partition | Write sections | bigwrite (2.2 GB) | Fixtures |
|---|---|---|---|
| D2L4EXT4 (LUKS2 4K, ext4) | write verify, unaligned A and B, correctness: ALL PASSED | 6.22 MB/s; after remount matches (32.38 MB/s); tree SKIPPED, 451 MB free | **ALL 20888 MATCHED** |
| D2L4NTFS (LUKS2 4K, NTFS) | write verify, unaligned A and B, correctness: ALL PASSED | 3.15 MB/s; after remount matches (30.20 MB/s); tree SKIPPED, 592 MB free | **ALL 20927 MATCHED** |

Seq read on D2L4NTFS: 30.10 / 33.47 / 35.58 MB/s (32 / 128 / 512 KiB buffers).

**Host check** (laptop read-back of all 10 partitions of D2/2, `verify_matrix_drive.py` from this
branch): **Drive 2: ALL CLEAN**. D2L4EXT4 is clean with 20888/20888 files and D2L4NTFS with
20927/20927, and each holds the 2,200,000,000-byte `big.bin`. The read-back also covers slice
6's three D2L2EXFAT bigwrites the same day (CLEAN, 20942/20942).

## Commit hashes after the merge of #234

#234 (AES Crypt version 3 in Container Master) was rebase-merged; the tree at `e3fcf2e` is the
PR head's.

| In the PR | On `main` | |
|---|---|---|
| `bbc0155` | `e3fcf2e` | feat(aescrypt): AES Crypt version 3 files (AES Crypt 4) open in Container Master |

## 2026-11-29: host check of Drive 4 after the 11-28 OnePlus runs

Drive 4 (`…EF450`) read back on the laptop (`read_matrix_drive.sh`), then
`verify_matrix_drive.py` with the LUKS2 4K tweak fix's `luks_payload.py`. Drive 4's 4K
partitions were converted to the corrected tweak on 11-28. This closes the host check owed by the
11-28 sections on Drive 4: #224's slices, slice 6's screens in `:ui`, the copy acceptance, and
the LUKS2 4K fix's read-only runs.

| Partitions | Verdict | Files | Changed vs baseline |
|---|---|---|---|
| D4{L1,L2,L4,VC}EXT{2,3} (8) | CLEAN, checker clean | all (21678 to 21971 each) | 0 MiB |
| D4BLFAT32 | CLEAN | 20918/20918 | 2652 MiB: earlier runs' `big.bin` (2,200,000,000 B, OK) and 20 reports |
| D4BLEXFAT | CLEAN | 21073/21073 | 2501 MiB: earlier runs' `big.bin` (OK) and 18 reports |

**Drive 4: ALL CLEAN.**

## Commit hashes after the merge of #224

#224 (slices 4f to 5g of the engine split) was rebase-merged, so `main` has new hashes; the
tree at `3325a53` is the PR head's, `73ffebd`. The OnePlus sections below name builds from
before that branch was rebased onto `ae3d317`, so their hashes appear in neither column.

| At the PR head | On `main` | Commit |
|---|---|---|
| `b92b051a` | `04848942` | refactor(engine): Scan and the probes run in the engine and go through the door |
| `94301bde` | `355543f6` | refactor(engine): Format, Encrypt and journal repair run in the engine and go through the door |
| `790c79f6` | `a2405b04` | refactor(engine): the engine's calls to the screen go through the door as events |
| `f516330f` | `e366f54a` | refactor(engine): the log pane's lines come from the engine through the door |
| `7c7e9fe1` | `2a9894bc` | fix(e2e): write the emulator's drive through, so pulling it loses nothing |
| `19bfd07f` | `fa050c21` | refactor(engine): the engine answers the benchmark's mount request (slice 4i) |
| `f21bb0a6` | `767946b2` | fix(engine): a new screen no longer closes the drive a mount request is unlocking |
| `c92cbdda` | `ba720145` | docs: record the OnePlus run of the engine's mount request |
| `37fed013` | `0064ee0b` | refactor(engine): Recover deleted files runs in the engine and goes through the door (slice 5a) |
| `81a16ccb` | `38c10841` | docs: record the OnePlus check of recovery run by the engine |
| `237aa2f6` | `4406feae` | refactor(engine): the backup screens go through the door (slice 5b) |
| `55703998` | `f5bf0730` | docs: record the OnePlus check of the backups through the door (slice 5b) |
| `68fe8eee` | `73e9d8cb` | refactor(engine): the drive cards read snapshots, and the engine installs its own hooks (5c) |
| `ed585835` | `073cd882` | refactor(engine): the main screen watches one ScreenState through the door (5c) |
| `e3730c01` | `7b3b8f75` | refactor(engine): the screens' log lines and the USB checks go through the door (5c) |
| `73602849` | `8ac81255` | refactor(engine): Auto mount and the read-only settings are the engine's (5d) |
| `9740e862` | `23a077cd` | fix(engine): the app crashed at start once ScreenState was followed (794336a) |
| `c653eb34` | `096a42d3` | docs: record the OnePlus check of the screen's direct reads (5c, 5d) |
| `164bd73a` | `d6078c9c` | refactor(engine): the unlock form's session pre-fill comes through the door (5e) |
| `445b8bf9` | `f51ac535` | docs: record the OnePlus check of the settings and the session pre-fill through the door (5d, 5e) |
| `5fc4b4e3` | `960a888c` | refactor(engine): the plug-in notice asks the engine whether a screen took the plug-in (5f) |
| `1071880e` | `01c8508a` | refactor(engine): Report issue reads the drives and the log through the door (5g) |
| `73ffebd6` | `3325a535` | docs: #222's hash table |

## 2026-11-29: acceptance, a write survives the screen's process dying (slice 6), OnePlus 7, Drive 2/2

The proposal's second acceptance test for 2b step 2. A bigwrite runs in the engine, and the
screens' process (`:ui`) is killed mid-write with `su -c kill -9`, since the bench build is not
debuggable. Drive 2/2 (`…EF451`), D2L2EXFAT (LUKS2, 512-byte sectors, exFAT), `tests=bigwrite`,
**benchmark** builds.

These builds are slice 6 with the LUKS2 4K tweak fix (`fc67086`) cherry-picked on top, on the
test branch `bench/slice6-luksfix`. The benchmark unlocks every partition of the drive, and
slice 6 alone would have unlocked D2/2's two LUKS2-4K partitions with the old tweak. The fix
touches only the 4K tweak; D2L2EXFAT uses 512-byte sectors.

| Build | `:ui` killed | Result |
|---|---|---|
| `1ea3b11` (slice 6 `53885ab` + the fix; SHA-256 `d52a1ca4…`) | no | bigwrite: 2,200,000,000 bytes at 9.44 MB/s; after remount **matches** (31.72 MB/s); ALL PASSED (tree skipped, 557 MB free) |
| `1ea3b11` | yes, 41 s into the write (`:ui` 14655; engine 14668 stayed) | the write finished (9.07 MB/s). The remount unmounted everything, which stopped the mounted-drive service; its restart was refused (`ForegroundServiceStartNotAllowedException`), and the engine dropped to procState 19, **`isFrozen=true`**, mid-unlock. No further log for 25 minutes, until force-stopped. **FAILED** |
| `1979b9e` (`1ea3b11` + `772acec`; SHA-256 `95edd041…`) | yes, 42 s into the write (`:ui` 15344; engine 15359 stayed) | the write finished (9.09 MB/s); after remount **matches** (27.35 MB/s); ALL PASSED (tree skipped). The engine was at procState 4, not frozen, at the end; no refused start in the log |

`772acec` is the fix for the second row: an unlock, and a benchmark run from its broadcast to its
end, hold the mounted-drive service in the foreground (`MountedDriveService.beginWork`).

**Provider contract**, with the drive mounted by `1979b9e`, queried as root with
`content query`:
- All 10 roots are `root_<id>`. Each ID is the first 10 hex digits of SHA-256 over
  `5451:4102:071C48F5FB0EF451@<start block>` (D2L2EXFAT: `beb88bca8a` at 68814848).
- Root columns: `root_id`, `mime_types` `*/*`, `flags` 19, `icon`, `title`, `summary`
  `Unlocked Volume`, `document_id`, `available_bytes`. Flags 19 is create, local only, is child.
- Document columns: `document_id` (`beb88bca8a:/BENCH/edge/size_1048577.bin`), `mime_type`,
  `_display_name`, `last_modified`, `flags` 70 (write, delete, rename) and `_size` 1048577.
  Nothing else.

These match `docs/ENGINE_BASELINE.md`.

**Written to the drive:** three 2.2 GB `BENCH_BIG/big.bin` writes on D2L2EXFAT, each replacing the
last, and the reports. The second run was force-stopped during the remount's unlocks, after a
clean unmount. **Host check:** Drive 2/2's laptop read-back the same evening was **ALL CLEAN**;
D2L2EXFAT CLEAN with 20942/20942 files and `big.bin` in place. The full table is with the LUKS2
4K fix, whose runs the same read-back covers.

## 2026-11-28: acceptance, a copy survives the screen's process dying (slice 6), OnePlus 7, Drive 4

The proposal's first acceptance test for 2b step 2: a copy from a mounted drive by another app
survives killing the screens' process mid-copy, byte for byte, and fails on the code before. The
other app is saf-probe, which reads through the documents provider with its grant on Partition 1's
root (`75ae54f70f`). The file is `BENCH/large/seq_2100m.bin` (2,202,009,600 bytes; `e0f420b5…` in
`D4L1EXT2.manifest`). Partition 1 was unlocked from the form each time; it mounts read-only.

| Build | Killed 5 s into the copy | Result |
|---|---|---|
| `36f6ee8`, slice 6 (SHA-256 `d4401833…`) | the `:ui` process (`kill -9`) | the copy ran on to the end two minutes later (09:42:44 to 09:44:45): 2,202,009,600 bytes, `e0f420b5…`, **matches** the manifest. The engine's process and MountedDriveService stayed |
| `5f9285f`, the code before (one process; SHA-256 `78967f8a…`) | the app's process, which holds the screen and the engine | the copy failed a second later: `IOException: read failed: ENOTCONN (Transport endpoint is not connected)` |

The proposal's second acceptance test (a bigwrite with `:ui` killed mid-run) is in the
2026-11-29 section above.

**Written to the drive:** nothing. The second row dropped a read-only mount abruptly.

## 2026-11-28: the screens in ":ui" (slice 6), OnePlus 7, Drive 4

`arch/otg-2b-6` at `36f6ee8`, **debug** (SHA-256 `d4401833…`, matched). Same phone and drive. The
merged manifest puts MainActivity, BackupsActivity and FeedbackActivity in `:ui`.

| Step | Result |
|---|---|
| The app opened | two processes, `app.fayaz.otgmaster:ui` and `app.fayaz.otgmaster`; EngineHoldService bound from `:ui` (`CR IMP`); the form in `:ui` offered Drive 4, probed by the engine |
| Partition 1 unlocked from the form | mounted, Drives (1); the engine's process at procState 4 while the screen was up |
| `kill -9` of the `:ui` process | the engine's process and MountedDriveService stayed; the drive stayed mounted |
| With no screen process, saf-probe reads `BENCH/edge/size_1048577.bin` through the provider | 1,048,577 bytes, `cd49c63e…`, matches `D4L1EXT2.manifest` |
| The app opened again | a new `:ui` process; the drives icon says "Mounted: 1" |
| Report issue (`:ui`, 5g's door call) | "USB drive: PNY USB 3.2.1 FD … 1. 5.9 GB, ext2, LUKS1", 12 log lines |
| Manage backups (`:ui`) | Reminders: "No backup reminders yet." |
| Unmount from the card | Drives (0); the service stopped; no FATAL EXCEPTION in logcat the whole run |

**Not checked:** a backup, Format or Encrypt running while the screen process dies; the full E2E.

**Written to the drive:** nothing (Partition 1 mounts read-only).

## Commit hashes after the merge of #222

#222 (slices 3d to 4e of the engine split) was rebase-merged, so `main` has new hashes; the
tree at `ae3d317` is the PR head's, `f264b64`.

| At the PR head | On `main` | Commit |
|---|---|---|
| `3ca16d21` | `8afaf59d` | refactor(engine): auto mount's choice and its state move to MountCoordinator |
| `c564d1d6` | `b51f35d0` | refactor(engine): the USB access setting's gate moves to MountCoordinator |
| `b7b4707f` | `290253cb` | feat(engine): the engine's door, OtgEngineProvider, and the drive list read through it |
| `9c7c78f3` | `d7cf26a6` | feat(engine): the unlock form's drives come through the engine's door |
| `92555e35` | `ce3f7c87` | refactor(engine): Unmount and Eject that wait for a transfer run in the engine, and go through the door |
| `42dc89d6` | `d655d306` | refactor(engine): unlock and mount run in the engine and go through the door |
| `1669eff1` | `7d621bd5` | refactor(engine): saved credentials are read, used and cleared by the engine, through the door |
| `9082e2e4` | `357d0dae` | docs: ENGINE_SPLIT, slices 3d to 4e as built and what is left before :ui |
| `66ba5cb2` | `c4fa0305` | docs: #216's hash table |
| `f264b640` | `ae3d3175` | docs: slices 3d to 4e on the OnePlus 7 with Drive 4 |

## 2026-11-28: settings and the session pre-fill through the door (5d, 5e), OnePlus 7, Drive 4

`arch/otg-2b-4f` at `672bd1f`, **debug** (SHA-256 `a226dc99…`, matched). Same phone and drive.

| Step | Result |
|---|---|
| Settings, Auto mount on (`setAutoMount`) | `auto_mount` true in the engine's `otgmaster_prefs.xml` |
| Partition 1 unlocked from the form with Drive 4's password | mounted; "Auto mount credentials saved for PNY USB 3.2.1 FD." |
| Unmount from the card | Drives (0); "unmounted securely" |
| The form for Partition 1 | no password field (saved credentials: quick unlock), as before the change |
| Partition 1's "Mount this partition read-only" switched on, then off (`setReadOnlyChoice`) | the engine wrote `…@2048\|1`, then `…@2048\|0` |
| Auto mount off | `auto_mount` false; the saved and the session credentials cleared |

**Not checked on hardware:** the session pre-fill itself. It shows only when a partition has session
credentials and no saved ones, and here clearing one clears both. Quick unlock needs the
phone's pattern. The E2E credential cases cover both.

**Written to the drive:** nothing (Partition 1 mounts read-only).

## 2026-11-28: the screen's direct reads through the door (5c, 5d), OnePlus 7, Drive 4

`arch/otg-2b-4f`, **debug** builds. OnePlus 7 (GM1901, LineageOS 23.2, Android 16) over Tailscale,
Drive 4 (`…EF450`) plugged in from before. `E2E_MOUNT` with Drive 4's password, hidden headers off,
sent with the app stopped.

| Step | Build | Result |
|---|---|---|
| Cold `E2E_MOUNT`, no screen | `7ae10b4` (SHA-256 `431ec38c…`, matched) | **the process died within a second**: IllegalStateException "Reading a state that was created after the snapshot was taken" in ScreenStateDoor.changes. The provider started following the states before Application.onCreate, so MountCoordinator's states were created inside snapshotFlow's snapshot. Fixed in `83b13d6` |
| Repeated | `83b13d6` (SHA-256 `cc6c504a…`, matched) | no crash; 10 candidates probed and 10 unlocks started. Then Android's cached-app freezer froze the process ("freezing 20242") about 10 s into the first LUKS1 key derivation; nothing mounted and no service for 200 s. This predates the branch: the service starts only once a drive mounts (see ENGINE_SPLIT, slice 6) |
| The app opened | `83b13d6` | the process was unfrozen; the service was up within about 30 s; Drives (8) |
| Cards: free space (`space` through the door) | `83b13d6` | "Used: 3.4 GB / Free: 2.1 GB" on Partition 1 and the others |
| Partition 1 (read-only ext2), More actions | `83b13d6` | Back up only, as before the change |
| Partition 9 (BitLocker, FAT32), More actions | `83b13d6` | Format, Encrypt, Back up, Recover deleted files |
| Partition 9, Format: the form (snapshot size, `suggestedLabel` through the door), dismissed with Back | `83b13d6` | Size 5.5 GB, "BITLOCKER · FAT32", label `D4BLFAT32`; not confirmed |
| Partition 1, Eject | `83b13d6` | "This also unmounts the 7 other partitions on this drive." (counted from the screen's snapshots); Cancel |
| Partition 1, Open Files app (by id) | `83b13d6` | Files opened at the volume's root (BENCH, lost+found) |
| Settings, Read-only mode on, then off (`setReadOnlyDefault`) | `83b13d6` | `read_only_default` true, then false, in the engine's `otgmaster_prefs.xml` |
| Partition 2, Unmount | `83b13d6` | Drives (7) |
| `E2E_UNMOUNT_ALL` (now the engine's hook) | `83b13d6` | "unmountAll: main thread entered after 1ms … done in 97ms, 0 drive(s) still listed"; the service stopped |

**Not checked on hardware:** a disconnected card (needs an unplug), a waiting Unmount or Eject,
a Format or Encrypt running (the ScreenState operation), the USB access hint.

**Written to the drive:** nothing. No Format was confirmed; every mount was an unlock and an unmount.

## 2026-11-28: backups through the engine's door, OnePlus 7, Drive 4

`arch/otg-2b-4f` at slice 5b, **debug** build `c9b0471` (SHA-256 `de2b91ad…`, matched on the
phone). OnePlus 7 (GM1901, LineageOS 23.2, Android 16) over Tailscale. Drive 4 (`…EF450`) was
plugged in from before; `E2E_MOUNT` with its password mounted 8 partitions. The backup read
Partition 1 (LUKS1, ext2, mounted read-only) and wrote to the phone, so nothing was written to
Drive 4. Every step went through the screens, not a debug receiver.

| Step | Result |
|---|---|
| Partition 1, More actions, Back up: the device list | the phone and the 8 partitions, read from the engine's drive snapshots |
| Swap; source `BENCH/edge` on Partition 1, target `Documents/otgtest` on the phone, Incremental, a typed password, Back up now (create in the engine) | progress dialog; "22 files, 3.7 MB added" |
| On the laptop: the repository pulled, `restic check --read-data` (restic 0.18.1) | no errors; 1 snapshot (`1db009e9`, 67.213 MiB) |
| `restic restore latest`, each file's SHA-256 against `D4L1EXT2.manifest` | 22 of 22 match, nothing extra |
| Manage backups, Reminders: the job | ends, "Next: Tomorrow", last result, "1 snapshot(s)" |
| Frequency Daily → Weekly (`backupSetInterval`) | "Next: Sat, Dec 5"; `jobs.json` holds `intervalHours` 168 |
| Back up now from the row | "22 files, 0 B added"; the row then says "2 snapshot(s)" |
| History | both runs, newest first; snapshot `1db009e9` matches restic's |
| Mount from History (`backupMount`, then `justMountedId` on the main screen) | the main screen opened its slider on Backups (1), "edge (backup)", toast "Mounted: edge (backup)" |
| More actions, Verify backup | "Repository OK: 2 snapshots, 22 data blobs read and verified" |
| More actions, Restore newest into `Documents/otgtest` (`backupRestoreLatest`) | "Restored 22 files (67.2 MB)"; SHA-256 of the 22 files on the phone match the manifest |
| More actions, Remove reminder, confirm (`backupRemove`) | "No backup reminders yet."; `jobs.json` is `[]` |
| `E2E_UNMOUNT_ALL`; `Documents/otgtest` deleted | |

**Not checked on hardware:** Show password (it needs the phone's pattern or a fingerprint), Enter
password, Select existing, Mount backup on a picked folder, and the due and recreate prompts. The
E2E backup cases cover those under a PIN. The log pane was not read back: its scroll box did not
scroll over adb.

**Written to the drive:** nothing (Partition 1 is read-only).

## 2026-11-28: Recover deleted files run by the engine, OnePlus 7, Drive 4

`arch/otg-2b-4f` at slice 5a, **debug** build `0dac74f` (SHA-256 `c049036c…`, matched on the
phone). OnePlus 7 (GM1901, LineageOS 23.2, Android 16) over Tailscale. Drive 4 (`…EF450`) was
plugged in from before. `E2E_MOUNT` with Drive 4's password mounted 8 partitions; Partitions 9
(BitLocker, FAT32) and 10 (BitLocker, exFAT) mounted writable.

| Step | Result |
|---|---|
| Partition 10 (exFAT): More actions, Recover deleted files | the dialog opened; the engine's scan finished; "No deleted files found." |
| Partition 9 (FAT32): the same | the scan finished; "No deleted files found." |
| `E2E_UNMOUNT_ALL` | no drives |

**Not checked on hardware:** the file list, previews and the copy. Neither partition has a deleted
entry to list, and making one means writing to Drive 4 while it cannot reach the laptop for the
host check. No E2E case covers recovery either.

**Written to the drive:** nothing. The scan only reads. The host check is still owed with the
next read-back.

## 2026-11-28: the mount request answered by the engine with no screen, OnePlus 7, Drive 4

`arch/otg-2b-4f` (slices 4f to 4i), **debug** builds, since the mount request's receiver
(`E2E_MOUNT`) is debug-only. OnePlus 7 (GM1901, LineageOS 23.2, Android 16) over Tailscale.
Drive 4 (`…EF450`) was plugged in from before, and nothing was unplugged. No benchmark ran,
so there are no unlock times to compare.

| Step | Build | Result |
|---|---|---|
| App process not running; `E2E_MOUNT` with Drive 4's password, hidden headers off | `1774c7e` (SHA-256 `50334832…`, matched) | the broadcast started the process; the engine opened the drive, probed 10 candidates and started 10 unlocks, with no activity |
| Same, then the app opened while those unlocks waited | `1774c7e` | **all 10 failed: "USB block device is closed"**. The new screen's onCreate released every connection not used by a mounted drive, including the one the unlocks were waiting to use. Fixed in `9578be8` |
| Repeated: cold request, the app opened 20 s later | `9578be8` (SHA-256 `5f4d2151…`, matched) | the unlocks went on; 7 drives mounted (Partitions 1, 3 and 4 among them, read-only) |
| `BENCH/edge/size_1048577.bin` read through the provider by saf-probe (grant on `75ae54f70f`) | `9578be8` | `cd49c63e…`, matches `D4L1EXT2.manifest` |
| `E2E_UNMOUNT_ALL` | `9578be8` | no drives; the service stopped |

**Written to the drive:** nothing (every partition mounted read-only). The host check is still
owed with the next read-back.

## 2026-11-28: unlock, saved passwords, Unmount and Eject through the engine's door, OnePlus 7, Drive 4

`arch/otg-2b-3d` (slices 3d to 4e) at **minified** `66ba5cb`. Its code is the same as at
`9082e2e`, and only docs differ from there. The installed APK's SHA-256 matched the build
(`9a580a4e…`). OnePlus 7 (GM1901, LineageOS 23.2, Android 16) over Tailscale. Drive 4 (`…EF450`)
was plugged in from before, so nothing was unplugged. Files were read through the provider by
saf-probe, from its saved grant on Partition 1's root (`75ae54f70f`).

| Step | Result |
|---|---|
| Partition 1 (LUKS1, ext2) unlocked from the form, Auto mount off (slice 4d: `unlock` through the door) | mounted, read-only |
| `BENCH/edge/size_1048577.bin` read through the provider | `cd49c63e…`, matches `D4L1EXT2.manifest` |
| Unmount, nothing open (slice 4c) | unmounted at once |
| Auto mount on; Partition 1 unlocked again (slice 4e: the engine saves) | mounted; "Auto mount credentials saved" |
| saf-probe holds that file open for 40 s, then Unmount | "Data transfer in progress"; dismissed; the log says the Unmount waits. The held file kept reading (a late 1-byte read, then closed) |
| The hold ends at 02:46:19 | "unmounted securely" at 02:46:27 |
| The form with a password saved (slice 4e: `hasSaved` through the door) | no password field; Unlock & mount asks for the pattern or a fingerprint. Cancelled with Back (I cannot answer it); the form stays as it was |
| Auto mount off; the form | the password field is back |
| Partition 1 unlocked, then Eject (slice 4c: `eject` through the door) | "Ejected PNY USB 3.2.1 FD and released it"; no drives, the service stopped |

**Not checked on hardware:** a quick unlock or an auto mount that completes. Both need the
phone's pattern or fingerprint. The E2E covers them under a PIN (`credentials_device_lock`,
`hidden_no_auto_mount`).

**Written to the drive:** nothing. Partition 1 mounts read-only (ext2). D4 stays on the phone, so
the host check is still owed with the next read-back.

## Commit hashes after the merge of #216

#216 (slices 3a to 3c of the engine split, and the drive card fix) was rebase-merged, so `main`
has new hashes; the tree at `3b792cd` is the PR head's, `40fce9d`. The runs below name the
builds from before the PR was rebased onto `af51b3a`: `48390d0` became `96d29e3` at the head,
and `ff48f1a`, the card fix, became `f2ff798`.

| At the PR head | On `main` | Commit |
|---|---|---|
| `e08f2562` | `90d31a68` | refactor(ui): the main screen shows drive snapshots and acts by id |
| `2fde7257` | `d6bb506e` | refactor(ui): the unlock form shows device snapshots, with no USB connection |
| `59771bcf` | `32c2ccea` | refactor(engine): opening and probing a plugged-in drive moves to MountCoordinator |
| `835e6641` | `7ada84e0` | refactor(engine): the USB broadcasts are heard by MountCoordinator, for the process |
| `96d29e33` | `e251fb5f` | refactor(engine): USB permission, the stale-connection sweep, re-offers and the QEMU probe move to MountCoordinator |
| `f2ff7983` | `bcf320cf` | fix(ui): Format, Encrypt and Recovery were missing from every drive card |
| `40fce9d0` | `3b792cdc` | docs: #214's hash table; slices 3b and 3c on the OnePlus 7 with D4 unplugged; changelog |

## Commit hashes after the merge of #214

#214 (a document query that finished late no longer answers "busy") was rebase-merged, so
`main` has new hashes; the tree at `af51b3a` is the PR head's, `577351b`.

| At the PR head | On `main` | Commit |
|---|---|---|
| `317d3fa1` | `1eab7a7e` | fix(provider): a document query that finished late no longer answers "busy" |
| `577351b9` | `af51b3a6` | docs: #212's hash table; D4 runs of #212's fix and the late-query fix; D1's host check |

## 2026-11-27: USB broadcasts in the engine, unplugged with and without a screen, OnePlus 7, Drive 4

`arch/otg-2b-door-3c` before its rebase onto `af51b3a` (which brought only #214's provider fix
and docs): **minified** `48390d0` (slices 3b and 3c), then `af51b3a` (main, the old code) for
the comparison, then `ff48f1a` (the card fix below). Each installed APK's SHA-256 matched its
build. OnePlus 7 (GM1901, LineageOS 23.2, Android 16) over Tailscale, Drive 4 (`…EF450`),
unplugged and replugged by hand. The benchmark build (`app.fayaz.otgmaster.bench`) is Android's
default for D4's plug-in: on the first replug it opened D4 and auto mounted its ten partitions
read-only, idle; it was force-stopped and disabled for the rest and enabled again after.

| Build | Step | Result |
|---|---|---|
| `48390d0` | Partition 1 (LUKS1, ext2) unlocked; `edge/size_1048577.bin` through the provider | mounted, read-only; matches `D4L1EXT2` |
| `48390d0` | Unplug with OTG Master on screen | the engine unmounted it as disconnected; the card reads "Disconnected while mounted", on external power |
| `48390d0` | Partition 1 again, the screen closed with Back (process and service kept), the file read again with no screen | matches |
| `48390d0` | Unplug with no screen up, then replug | at once: unmounted as disconnected, the toast, the service stopped. The replug opened OTG Master, which probed D4 and offered it; the disconnected card is there |
| `af51b3a` (old) | The same: Partition 1, screen closed, unplug, replug | nothing on the unplug; the service stays; on replug Partition 1 is still listed as mounted ("kept 1 USB connection(s) open"), the cached file still reads, and `edge/emoji_😀_name.txt` fails with EIO |
| `ff48f1a` | Partition 9 (BitLocker, FAT32) unlocked, More actions opened (nothing tapped), Eject | Format, Encrypt, Back up and Recover deleted files offered (the regression hid all but Back up); ejected, no drives, the service stopped |

**Written to the drive:** nothing. Partitions 1 to 8 mount read-only; Partition 9 was mounted
read-write, nothing was written to it and it was ejected. D4 stays on the phone, so the host
check is owed with the next read-back.

## Commit hashes after the merge of #212

#212 (2b step 2, slices 1 to 3: the device state, Unmount, Eject and the probes move to
MountCoordinator) was rebase-merged, so `main` has new hashes; the tree at `f6d847f` is the PR
head's, `6b34ea8`.

| At the PR head | On `main` | Commit |
|---|---|---|
| `1503d924` | `bfe3489d` | docs: hash table for the rebase-merge of #208 |
| `9cb92373` | `171f2ac3` | refactor(engine): the USB connections and the form's candidates move to MountCoordinator |
| `78f656bd` | `b774db36` | refactor(engine): Unmount, Eject, the busy check and share shortcuts move to MountCoordinator |
| `334ffd80` | `31bb60e0` | docs: the order 2b step 2 is built in, and the door's API |
| `67724b81` | `173f65c5` | refactor(engine): reading a drive's partitions moves to MountCoordinator |
| `c99c9293` | `c9f35225` | docs: Unmount and Eject through MountCoordinator on the OnePlus 7, Drive 1 |
| `6b34ea84` | `f6d847f1` | fix(engine): a new screen releases what the previous one held, as before |

## Commit hashes after the merge of #208

#208 (Container Master: the owner's screen, settings and Open with; writes; TAR, 7z, restic,
DMG and sparse bundles) was rebase-merged, so `main` has new hashes; the tree at `0f5d77e` is
the PR head's, `a20d876`.

| At the PR head | On `main` | Commit |
|---|---|---|
| `11e76f89` | `61b615b8` | refactor: the lock-protected store moves to :app-common |
| `467cf03f` | `c2399f6d` | feat(container): Open with, Remember passwords, and a plainer main screen |
| `6c9b32a8` | `02eadf34` | feat(container): VeraCrypt and LUKS containers open for writing with Read-only mode off |
| `95eaf5dc` | `cbb1ada2` | fix(container): the file picker crashed: pin a current androidx.fragment |
| `1aa9e831` | `e45d05a8` | feat(container): TAR, .tar.gz and 7z archives, read-only |
| `d984efec` | `771f315b` | feat(container): restic backup repositories, picked as a folder, read-only |
| `ce3d5766` | `84d3fd03` | feat(container): macOS disk images (.dmg), read-only |
| `0d1876e3` | `4738f85b` | feat(container): LZFSE-compressed disk images, through libfmos |
| `65220d50` | `533a9b50` | feat(container): macOS sparse bundles, picked as a folder, read-only |
| `6a564254` | `90d3422e` | test(container): the folder picker has no Downloads root; settings rows in screen order |
| `a20d876d` | `0f5d77ed` | docs: #205's hash table; the module map after Container Master's formats |

## Commit hashes after the merge of #205

#205 (Milestone 2b step 1 for OTG Master) was rebase-merged, so `main` has new hashes; the tree
at `01ecaa4` is the PR head's, `9c2b548`.

| At the PR head | On `main` | Commit |
|---|---|---|
| `dd2c36a` | `9ecf144` | docs: hash table for the rebase-merge of #202 |
| `6d6995e` | `bde6f09` | refactor(engine): mounting and unmounting move to MountCoordinator (2b step 1) |
| `c134fdc` | `056b045` | fix(log): background log lines keep their order with the screen's own |
| `9c2b548` | `01ecaa4` | docs: mounting through MountCoordinator on the OnePlus 7, Drive 1 |

## Commit hashes after the merge of #202

#202 (the architecture proposal's Milestones 1 to 5, and Container Master's 2b) was
rebase-merged, so `main` has new hashes; the tree at `cd9efa6` is the PR head's, `abb0607`.
The sections below name the PR's commits. Look the PR hash up here to find it on `main`.

| At the PR head | On `main` | Commit |
|---|---|---|
| `f1d255d` | `ff7ec27` | refactor: the block and document-tree contracts move to a :mount-core JVM module |
| `0725e1e` | `e8e3095` | docs: the held grant still reads the same file on the R8 build of 8c6bc7d |
| `3172831` | `a604fb2` | refactor: engine code logs through EngineLog, not OTG Master's app object |
| `710f196` | `b91bb46` | refactor: the drivers, crypto layers, formatters and native code move to :disk-engine |
| `db7f86b` | `0a7e08b` | docs: read sections before and after the :disk-engine move on the OnePlus 7 |
| `de71762` | `d339f93` | docs: the held grant still reads the same file on the R8 build of add74bf |
| `ce0b285` | `1c787d1` | docs: ENGINE_SPLIT.md, the modules as built and the plan for the provider |
| `392b8d3` | `9e1f6ca` | refactor(provider): files open through a DocumentHandle, not a libaums UsbFile |
| `b933fcc` | `b23db59` | tools: saf-probe takes a write grant and writes through the provider |
| `2efd185` | `fafcd2d` | docs: writes through the provider's DocumentHandle on four of Drive 1's filesystems |
| `64ab7f3` | `424512b` | test: ExFatDeleteTreeTest compares image digests, not two 128 MiB copies |
| `8f8a97c` | `1ba9a49` | refactor(provider): the provider asks a MountRegistry, not OtgMasterState |
| `f318022` | `067b7d0` | refactor(provider): the serving and session safety move to :saf-provider |
| `e338bab` | `33f35e4` | docs: the provider as a :saf-provider subclass on the OnePlus 7, Drive 1 |
| `431e65c` | `22ac887` | refactor(engine): DiskMounter registers the drivers once and mounts, not MainActivity |
| `16ef582` | `7b22af5` | docs: mounting through DiskMounter on the OnePlus 7, Drive 1 |
| `17b4f7a` | `40338e3` | feat(engine): ChannelBlockDevice, a read-only block device over a picked file |
| `c2f219b` | `4f79352` | feat(container): Container Master's first slice, a read-only VeraCrypt file opener |
| `15d043b` | `fa9ec66` | fix(container): a container keeps its ID across picks, from its header salt |
| `df250db` | `8840b99` | docs: Container Master's first slice on the Pixel 7 Pro |
| `e0287f3` | `80e5420` | docs: Container Master beside OTG Master on the OnePlus 7 |
| `9a207fa` | `2790de7` | test(container): Container Master's E2E suite, scripts/run_container_e2e.sh |
| `86b48e7` | `8738d15` | docs, scripts: Drive 1's laptop check after Milestones 2 and 3; compare_test_drive.sh |
| `a8d0d56` | `1d7b39c` | test(container): the E2E helper clears the password and PIM before typing |
| `323166c` | `66aa1f5` | refactor: Report issue moves to :app-common, so Container Master reuses it |
| `2f0f99b` | `8aadcea` | feat(container): Container Master's screen follows OTG Master's, with logs and Report issue |
| `ddb5708` | `dda010b` | feat(container): idle lock and lock on screen off (proposal N2) |
| `0c831c8` | `2856aad` | test(container): a descriptor held across Lock and a fresh unlock reads nothing |
| `77862bb` | `3ccde3f` | docs: a USB stick encrypted by Windows 11, on the OnePlus 7 (#184) |
| `d2ce404` | `5b0fd51` | feat(zip): a read-only ZIP reader as a DocumentSource, in :file-formats |
| `9db5c57` | `c285dda` | feat(container): Container Master opens ZIP archives |
| `1588732` | `63cd880` | docs, gitignore: the SanDisk unchanged after the phone run; generated ZIP fixtures ignored |
| `4dd3e9d` | `7644d91` | ci, docs: CI runs every module's tests and builds Container Master; hash tables for #196 and #198 |
| `9b3342e` | `d96f9d6` | test(container): every saf-probe run starts in a task of its own |
| `1ff7920` | `219454a` | feat(container): Container Master opens LUKS1 and LUKS2 volumes |
| `93dc9b3` | `9779973` | release: Container Master gets its own version, notes, listing, tags and release workflow |
| `5438a72` | `560ea60` | feat(iso): ISO 9660 disc images, read-only, in :file-formats and Container Master |
| `590ee9f` | `d975cdf` | feat(aescrypt): AES Crypt version 2 files, verified, in :file-formats and Container Master |
| `bb3a62c` | `7197c19` | feat(container): the screens run in their own process; the engine keeps the containers (2b) |
| `7dd92b5` | `5c6406a` | docs: Milestone 2b, done in Container Master and planned in two steps for OTG Master |
| `3bd299f` | `3128e58` | test(container): Container Master's own fixtures go in testdata-container/ |
| `abb0607` | `cd9efa6` | test(container): skip the PIM step when the form has no PIM field |

## Commit hashes after the merges of #188, #189, #190 and #193

All four were rebase-merged, so `main` has new hashes. The sections below name the PR's commits.

| PR | At the PR head | On `main` | Commit |
|---|---|---|---|
| #188 | `0756a3f` | `8454723` | docs: Format inside BitLocker on hardware, hash tables, pt-BR changelog |
| #188 | `4d99abd` | `1e628f5` | docs: v0.5.4 regression report (tagged `v0.5.4`) |
| #189 | `3112a24` | `b483c68` | chore: bump to 0.5.5 (54) after the v0.5.4 tag |
| #190 | `d786729` | `4829e36` | docs: engine extraction Milestone 0 baseline, and a SAF probe app |
| #193 | `2c53ae7` | `c6a0c02` | test(e2e): the provider refuses names and ".." paths |
| #193 | `800ebf0` | `4e15124` | fix(provider): canonical document IDs, checked names, errno codes, lazy free space |
| #193 | `96f30a1` | `c74836a` | docs: Milestone 0 and 1 hardware evidence |
| #193 | `a6a5286` | `bed05fa` | refactor(provider): look up and list through a DocumentSource tree contract |
| #193 | `2d4bba3` | `c681622` | docs: the held grant still reads the same file on a6a5286 |

## 2026-11-27: the late-query fix, OnePlus 7, Drive 4

`fix/provider-late-result`, **minified** `cac3eaf` (before its rebase onto `f6d847f`, which
changed no file it touches); the installed APK's SHA-256 matched the build. `tools/saf-probe`
from `cd9efa6`. OnePlus 7 (GM1901, LineageOS 23.2, Android 16) over Tailscale, Drive 4
(`…EF450`).

| Step | Result |
|---|---|
| Install with OTG Master idle, launch, unlock Partition 1 (LUKS1, ext2) | mounted, read-only |
| 47 files through the provider against `D4L1EXT2.manifest`: all 22 under `edge/`, both under `large/` (256 MiB and 2.1 GB), the depth-10 leaf under `nested/`, 12 from `mixed/`, 5 each from `dense_lfn/` and `dense_short/` | 47 match. On the first pass the 2.1 GB read outran the probe's 30 s result wait, and the next read picked up its late result file. Each was read again alone and matched (2.1 GB in 126 s). |
| Eject | no drives, the service stopped, no crash |

The late path itself (a query that is still running past `QUERY_WAIT_MS`) was not reached on
the phone, since nothing held the volume's lock. The unit tests cover it, and two of them fail
on the old code. **Written to the drive:** nothing (read-only mount).

## 2026-11-27: a new screen after the engine took the device state, OnePlus 7, Drive 4

#212's fix `6b34ea8`, **minified**; the installed APK's SHA-256 matched the build. OnePlus 7
(GM1901, LineageOS 23.2, Android 16) over Tailscale, Drive 4 (`…EF450`). Before the install,
the benchmark build (`app.fayaz.otgmaster.bench`) held D4's ten partitions mounted read-only
and idle; they were ejected through that app's Eject.

| Step | Result |
|---|---|
| Launch, USB access granted: the coordinator's probe | the form offers D4, Partition 1 |
| Partition 1 (LUKS1, ext2), Unlock & mount | mounted, read-only |
| Relaunch with CLEAR_TASK (a new screen replaces the old) | Partition 1 stays mounted; the new screen probes again ("Found 3 USB devices") and offers Partition 2. This probe is what the regression lost. |
| Partition 2 (LUKS1, ext3), unlocked through the new connection | mounted |
| Read through the provider: `edge/size_1048577.bin` on Partition 1, 8 files under `edge/` on Partition 2 | match `D4L1EXT2` and `D4L1EXT3` |
| Eject | no drives, the service stopped, Android mounted nothing, no crash |

**Written to the drive:** nothing (both mounts read-only).

## 2026-11-26: Drive 1 back on the laptop

The host check owed after the 11-25 and 11-26 runs below, which each created and deleted a file
at the roots of D1EXFAT, D1FAT32, D1NTFS and D1EXT4. `read_matrix_drive.sh`, then
`verify_volume.sh` on every partition: **9 CLEAN**. D1FAT32's only finding was its dirty bit
(byte 65), and its fixtures matched, 20,995 of 20,995.

## 2026-11-26: Unmount and Eject through MountCoordinator, OnePlus 7, Drive 1

2b step 2, slices 1 to 3 (`9cb9237`, `78f656b`, `67724b8`): the device state, Unmount, Eject
and the partition probes in the engine. **Minified** `67724b8`; `tools/saf-probe` from
`cd9efa6`. OnePlus 7 (GM1901, LineageOS 23.2, Android 16), Drive 1 (`…6B31`).

| Step | Result |
|---|---|
| Install over `c134fdc` (no drive mounted), launch: auto mount through the engine's probe | the 7 plain partitions mounted |
| The read grant on `884fb1f107:/BENCH/edge` reads `size_1048577.bin` | 1,048,577 B, `31eb9165…063ff4`, flags 70 |
| Write check on D1EXFAT, D1FAT32, D1NTFS and D1EXT4 (create, 3,149,825 B, read back, "wt" 1,049,941 B, read back, delete) | all four match at both steps, deleted |
| Partition 4 (encrypted APFS), Unlock & mount | mounted within 10 s of the tap (screen polled every 3 s); the log lines were not captured this run |
| Eject of the 8 drives through `MountCoordinator.ejectNow` and `unmount` | done, the service stopped; `sm unmount` of Android's mounts after |

**Written to the drive:** a file created and deleted at the roots of D1EXFAT, D1FAT32, D1NTFS and
D1EXT4, as on 11-25; the host check of both runs is owed with the next laptop check of D1.

## 2026-11-25: mounting through MountCoordinator, OnePlus 7, Drive 1

Milestone 2b step 1 for OTG Master: the device work of unlock, plain mount, unmount, Format,
Encrypt, journal repair and MTP moved from MainActivity to `engine/MountCoordinator`.
**Minified** `c134fdc` (the move, `6d6995e`, plus the log-order fix found on this phone);
`tools/saf-probe` from `cd9efa6`. OnePlus 7 (GM1901, LineageOS 23.2, Android 16, SDK 36),
Drive 1 (`…6B31`).

| Step | Build | Result |
|---|---|---|
| Eject in the app (8 drives), `sm unmount` of Android's mounts, install | `6d6995e` → `c134fdc` | done, the app's service stopped before the install |
| Launch: auto mount through `MountCoordinator.mountPlain` | `c134fdc` | the 7 plain partitions mounted (FAT32, the four APFS read-only, NTFS, ext4) |
| The read grant on `884fb1f107:/BENCH/edge` reads `size_1048577.bin` | `c134fdc` | 1,048,577 B, SHA-256 `31eb9165…063ff4`, flags 70 |
| Write check on D1EXFAT, D1FAT32, D1NTFS and D1EXT4 (create, 3,149,825 B, read back, "wt" 1,049,941 B, read back, delete) | `c134fdc` | all four match at both steps, deleted |
| Partition 4 (encrypted APFS), password, Unlock & mount, through `MountCoordinator.unlockAndMount` | `c134fdc` | mounted within 11 s of the tap (screen polled every 3 s), read-only; the log in order: attempt, detected APFS, unlocked, read-only, mounted |
| Eject (8 drives), `sm unmount` of Android's mounts | `c134fdc` | done, the service stopped |

**The same unlock on `6d6995e`** mounted too, but its log read "Mounted …" before "Unlocked" and the
read-only notice: the coordinator's lines reached the screen through `runOnUiThread`, which the
screen's own `withContext(Dispatchers.Main)` lines can pass. Fixed in `c134fdc`.

Not exercised on the phone: BitLocker, VeraCrypt and LUKS unlocks, Format, Encrypt, journal repair
and MTP; the E2E suite covers each on the emulators. **Written to the drive:** one file created
and deleted at the roots of D1EXFAT, D1FAT32, D1NTFS and D1EXT4; their host check is owed with the
next laptop check of D1.

## 2026-11-25: a USB stick encrypted by Windows 11, on the OnePlus 7 (#184)

The hardware check of `fix/bitlocker-togo-scan` (`021d688`). The stick is the spare SanDisk
Cruzer Blade (`4C530102400301116182`), written with `/mnt/otgscratch/bitlk/togo-1g.img`: a
1 GiB USB disk that Windows 11 Enterprise Evaluation (dockurr/windows) partitioned (one MBR
partition at block 128), formatted FAT32, filled, and encrypted with `Enable-BitLocker
-EncryptionMethod Aes128` (AES-CBC 128, the whole volume) with a password and a recovery
password. `compare_test_drive.sh` matched all 1,073,741,824 bytes on the stick against the
image before the run. OnePlus 7 (GM1901, LineageOS 23.2, Android 16, SDK 36); minified builds,
`tools/saf-probe` as the independent client.

| Step | Build | Result |
|---|---|---|
| Plug in, launch | `5104669` (before the fix) | **the bug**: `Mounting FAT32 on SanDisk Cruzer Blade…`, then `Failed to mount SanDisk Cruzer Blade: invalid fs info structure!`; never offered for unlocking |
| Install, launch | `021d688` | offered as `Partition 1`, tagged BITLOCKER, with "Password or recovery key" and the .BEK button; logcat `Candidate 'Partition 1': BITLOCKER` |
| Read-only on, password, Unlock & mount | `021d688` | mounted: BITLOCKER, FAT32, READ-ONLY, 1023.9 MB, 305.0 MB used; `BitLocker AES-CBC 128, sector 512, protectors: [PASSWORD, RECOVERY_PASSWORD]` |
| saf-probe picker grant on the drive's root (`e78a9b726d`, as `ExtensionContract.stableDriveId` derives it), and reads | `021d688` | `flower.jpg`, `file with spaces.txt`, `large_file.bin`, `nested/very/deep/folder/empty_file.txt` and `random_300m.bin` (314,572,800 B, 18 s) all equal to the hashes taken when Windows wrote them (`trees.sha256`); Windows' own `System Volume Information` listed |
| Unmount, then the recovery password instead, Unlock & mount; read `flower.jpg` through the same grant | `021d688` | mounted the same way; `57c87dcb…3a04` |
| Eject | `021d688` | done; Android lists the stick `unmountable` and does not mount it |

Host check after the run: back on the laptop, `compare_test_drive.sh` matched all 1,073,741,824
bytes of the stick against the image, so nothing was written to it, neither by the old build's failed
FAT32 attempt nor by the two read-only mounts.

## 2026-11-25: laptop check of Drive 1 after the Milestone 2 and 3 runs

The host check owed by the OnePlus 7 runs above (the probe files created and deleted through the
provider on D1EXFAT, D1FAT32, D1NTFS and D1EXT4 on 11-25; a force-stop with D1 mounted on 11-24;
a reinstall over a mounted D1 on 11-25). Read back with `read_matrix_drive.sh`, then
`verify_matrix_drive.py` (each filesystem's own checker, every fixture by SHA-256, the comparison
with the build): `matrix/d1-after-m2.md`.

| Partition | Verdict | Fixtures |
|---|---|---|
| D1APFSCI, D1APFSCS, D1APFSECI, D1APFSECS | CLEAN | all matched |
| D1EXFAT, D1NTFS, D1EXT4 | CLEAN, checker clean | all matched |
| D1BLNTFS, D1BLEXFAT | CLEAN | all matched |
| D1FAT32 | **FAILED** on the dirty bit only: `fsck.fat` reports boot sector byte 65 (0x41) set to 01, its backup 00, and nothing else | 20,995 of 20,995 matched |

The dirty bit is the known effect of Android mounting the plain FAT32 partition for a few seconds
after each Eject (`sm list-volumes` showed it `checking` and `mounted` after the Ejects in these
runs; the same finding as earlier D1FAT32 rows). No probe file is left on any partition, and no
checker found anything else on the four partitions the provider wrote to.

## 2026-11-25: Container Master beside OTG Master on the OnePlus 7

Milestone 3's coexistence check: both apps installed, both providers serving at once, and
OTG's held grant unaffected. Container Master debug `8035619`, OTG Master minified `5104669`
(the store package and authority), `tools/saf-probe` `550abaf`. OnePlus 7 (GM1901, LineageOS
23.2, Android 16, SDK 36), Drive 1 (`…6B31`) plugged in, and the same `vault-ext4.hc` as on the
Pixel (SHA-256 `1f644b3d…ddaf`).

| Step | Result |
|---|---|
| Container Master installed beside `app.fayaz.otgmaster` and `.bench`; OTG cold-started, the 7 plain partitions auto mounted | done |
| OTG's grant held since 11-24 reads `size_1048577.bin` | `31eb9165…063ff4`, flags 70 |
| The system picker in Container Master lists OTG's mounted drives as roots next to the files; the container picked by search and unlocked | opened as `681766bfb6`, the same ID as on the Pixel (the ID comes from the container) |
| saf-probe grant on `681766bfb6:/`, read `flower.jpg`; then OTG's grant, with the container still open | `57c87dcb…3a04` flags 0, and `31eb9165…063ff4` flags 70 |
| Lock all in Container Master; read the container, then OTG's grant | the container's root is gone (not found); OTG's grant reads `31eb9165…063ff4` |
| The container's SHA-256 after; Eject in OTG, `sm unmount` of Android's mounts | unchanged; done |

Nothing was written to Drive 1.

## 2026-11-25: Container Master's first slice on the Pixel 7 Pro

Milestone 3: Container Master opens a VeraCrypt file the user picked and serves it through its
own provider. Debug builds of `bc529c0` (the first slice) and `8035619` (the ID from the
header salt); `tools/saf-probe` from `550abaf` as the independent client. Pixel 7 Pro (Android
17). The container is `testdata/ext4/test.img`, made by desktop VeraCrypt (AES, SHA-512, PIM 1,
`--filesystem=none`) and filled with ext4 by `mkfs.ext4 -d` (`scripts/generate_noroot_testdata.sh`),
pushed as `/sdcard/Download/vault-ext4.hc` (16,777,216 bytes, SHA-256 `1f644b3d…ddaf` on host and
phone). No USB drive was involved.

| Step | Build | Result |
|---|---|---|
| Choose the file (system picker, search), password and PIM 1, Unlock | `bc529c0` | listed as open about 2.6 s after the tap (screen polled each second) |
| saf-probe takes a picker grant on the container's root; the picker lists `lost+found`, `nested`, `file with spaces.txt`, `flower.jpg`, `large_file.bin` | `bc529c0` | grant on `941b56c518:/` under `app.fayaz.containermaster.documents` |
| saf-probe reads `flower.jpg` and `file with spaces.txt` | `bc529c0` | 722,359 B `57c87dcb…3a04` and 12 B `d2a84f4b…4a26`, both equal to the host's; flags 0 (no write, delete or rename) |
| Lock, then read again | `bc529c0` | the root is gone, the read fails (not found); the foreground service stopped |
| Pick the same file again, unlock, read through the same grant | `bc529c0` | **failed**: the picker returned another URI, so the ID was `849c396206` and the old grant found nothing. Fixed in `8035619` |
| Unlock, grant on `681766bfb6:/`, read `flower.jpg` | `8035619` | same bytes and hash |
| Lock, read | `8035619` | fails (not found) |
| Pick and unlock again, read both files through the grant from before the lock | `8035619` | same ID `681766bfb6`, both files byte for byte |
| Pick and unlock the same file while it is open | `8035619` | refused: "This file is already open." |
| Lock all | `8035619` | nothing open; the service stopped; the container's SHA-256 still `1f644b3d…ddaf` |

Not covered yet: a descriptor held across the lock (saf-probe opens, reads and closes), Container
Master beside OTG Master with OTG's held grant (next on the OnePlus), and the release build.
While driving the picker over adb, the picker reopened with its last search still open and the
test password was typed into its search box; the helper now clears the query first.

## 2026-11-25: mounting through DiskMounter, OnePlus 7, Drive 1

F3 step 1 (`5104669`): the drivers are registered by `DiskMounter`, once per process, and every
mount that went through `FileSystemFactory.createFileSystem` in MainActivity goes through
`DiskMounter.mount`. **Minified** `5104669`; `tools/saf-probe` from `550abaf`. OnePlus 7 (GM1901,
LineageOS 23.2, Android 16, SDK 36), Drive 1 (`…6B31`).

| Step | Result |
|---|---|
| Launch: auto mount | the 7 plain partitions mounted (FAT32, the four APFS read-only, NTFS, ext4) |
| The read grant on `884fb1f107:/BENCH/edge` reads `size_1048577.bin` | 1,048,577 B, SHA-256 `31eb9165…063ff4` |
| The write check (create, 3,149,825 B, read back, "wt" 1,049,941 B, read back, delete) on D1EXFAT and D1FAT32 | both match at both steps, deleted |
| Eject in the app, `sm unmount` of Android's mounts | done |

Not checked on the phone: the duplicate registrations themselves (a recreated activity, then a
volume no driver accepts), since every partition on D1 is one a driver accepts;
`DiskMounterTest` covers the count. **Written to the drive:** one more file created and deleted
at the roots of D1EXFAT and D1FAT32; their host check is owed with the laptop check of D1.

## 2026-11-25: the provider as a :saf-provider subclass, OnePlus 7, Drive 1

Provider split steps 2 and 3: the provider asks a `MountRegistry` (`443bd5b`), and its serving
and session code is `TreeDocumentsProvider` in `:saf-provider`, with
`VeraCryptDocumentProvider` the subclass (`f9f181e`). **Minified** `f9f181e`; `tools/saf-probe`
from `550abaf`. OnePlus 7 (GM1901, LineageOS 23.2, Android 16, SDK 36), Drive 1 (`…6B31`), the
7 plain partitions auto mounted.

| Step | Result |
|---|---|
| The read grant held on `884fb1f107:/BENCH/edge` reads `size_1048577.bin` | same document ID, 1,048,577 B, SHA-256 `31eb9165…063ff4`, flags 70 |
| The same grant opens `BENCH/large/seq_2100m.bin` and `BENCH/edge/../large/seq_2100m.bin` | both refused with SecurityException |
| Through the write grants taken for step 1, on D1EXFAT, D1FAT32, D1NTFS and D1EXT4: create `m2-step3-probe.bin`, write 3,149,825 bytes, read back, "wt" with 1,049,941, read back, delete | all four match at both steps, deleted |
| Eject in the app (the delegated `drainCallbacks` and `driveInUse`), `sm unmount` of Android's mounts | done; no crash in logcat |

**Written to the drive:** one more file created and deleted at the root of each of those
four partitions; their host check is owed with the laptop check of D1, as for step 1.

## 2026-11-25: writes through the provider's DocumentHandle, OnePlus 7, Drive 1

Provider split step 1 (`d92baa6`): every client read and write now goes through
`DocumentHandle`. **Minified** `550abaf` (step 1 plus the saf-probe write command; release
code and R8, debug key, store package and authority) and `tools/saf-probe` at the same commit.
OnePlus 7 (GM1901, LineageOS 23.2, Android 16, SDK 36), Drive 1 (`…6B31`), the 7 plain
partitions auto mounted.

| Step | Result |
|---|---|
| The read grant held on `884fb1f107:/BENCH/edge` reads `size_1048577.bin` | 1,048,577 B, SHA-256 `31eb9165…063ff4`, flags 70 |
| The same grant opens `BENCH/large/seq_2100m.bin` and `BENCH/edge/../large/seq_2100m.bin` | both refused with SecurityException |
| New picker grants with write on the roots of D1EXFAT (`884fb1f107`), D1FAT32 (`357b690009`), D1NTFS (`36a70e1de7`) and D1EXT4 (`4e703e95fd`) | taken |
| On each: create `m2-step1-probe.bin`, write 3,149,825 seeded bytes in 100,000-byte calls ("w"), read back; overwrite with the first 1,049,941 ("wt"), read back; delete | all four: sizes and SHA-256 match at both steps (`09ddad31…264d`, then `1f6686ff…b3d9`), deleted |
| Eject in the app, `sm unmount` of Android's mounts | done |

**Written to the drive:** one file created and deleted at the root of each of those four
partitions. The host check of those four (each filesystem's checker, and
`volume_baseline.sh compare`, which should show only the freed allocation and the deleted
directory entry) is owed with the laptop check of D1 at the end of the milestone.

## 2026-11-25: the held grant on the R8 build after the :disk-engine move, OnePlus 7, Drive 1

The same check as the `:mount-core` one below, on **minified** `add74bf` (the `:disk-engine`
move plus its benchmark record; release code and R8, debug key, store package and authority,
installed over minified `8c6bc7d`). OnePlus 7 (GM1901, LineageOS 23.2, Android 16, SDK 36),
Drive 1 (`…6B31`).

| Step | Result |
|---|---|
| `sm unmount` of Android's mounts, launch, fingerprint prompt dismissed | the 7 plain partitions auto mounted (FAT32, the four APFS read-only, NTFS, ext4), each with used and free space |
| `tools/saf-probe` reads `size_1048577.bin` through the grant on `884fb1f107:/BENCH/edge` | same document ID, 1,048,577 B, SHA-256 `31eb9165…063ff4`, flags 70 |
| The grant opens `BENCH/large/seq_2100m.bin` and `BENCH/edge/../large/seq_2100m.bin` | both refused with SecurityException |
| Eject in the app, `sm unmount` of Android's mounts | done |

No write ran. Nothing was written to the drive by these steps.

## 2026-11-25: read sections before and after the :disk-engine move, OnePlus 7, D1EXFAT

Engine extraction Milestone 2. Benchmark builds (release code, R8, `.bench`): `8c6bc7d` (the
`:mount-core` move, before the log seam and the engine move) and `d626181` (the drivers,
crypto layers, formatters and native code in `:disk-engine`). OnePlus 7 (GM1901, LineageOS
23.2, Android 16, SDK 36), Drive 1 (`…6B31`), D1EXFAT, screen on, USB powered, battery 100%.
Sections `free,block,dir,path,seq,random,opens,fixtures` only: **no write section ran**, and no
`--es cache` or credentials, so each run measured the mount as auto mount left it (the seven
plain partitions; the fingerprint prompt for the encrypted ones dismissed). The two runs were
back to back on the same mount state, `d626181` first.

| Run | Build | Time | Verdicts | freeSpace | block 512 KiB / 4 MiB | list cold, short / LFN | seq 32 / 128 / 512 KiB buf | random 4 KiB | opens short / LFN | fixtures |
|---|---|---|---|---|---|---|---|---|---|---|
| op7-m2e-d1exfat | `d626181` | 02:38 | no FAILED, PARTIAL or THROTTLED | 4.0 then 3.1 ms | 73.97 / 70.40 MB/s | 615.0 / 803.8 ms | 61.83 / 64.21 / 67.15 MB/s | 1.3 ms | 10.4 / 13.6 ms | ALL 20963 MATCHED |
| op7-m2a-d1exfat | `8c6bc7d` | 02:42 | no FAILED, PARTIAL or THROTTLED | 1.4 then 1.4 ms | 75.74 / 70.92 MB/s | 584.7 / 855.1 ms | 61.11 / 57.84 / 63.03 MB/s | 1.3 ms | 10.9 / 13.6 ms | ALL 20963 MATCHED |

The two builds' figures are within each other's run-to-run spread, as the identical native
libraries predict; the single-sample 4 KiB block read (5.38 against 9.90 MB/s) and the first
freeSpace call are the noisiest lines and differ the most. Both runs read about 2.5 times
faster than `op7-054e-d1exfat` (11-22, `b5c79aa`: seq 25.63 / 24.55 / 25.20 MB/s): that run
remounted through `--es cache` and credentials with all eleven partitions open, four of them
encrypted, so it is not this comparison's baseline, and the difference is not attributed to
any change.

The libexfat I/O counters reported in both (`io: 40706 preads` on the first listing), so the
benchmark variant of `:disk-engine` carries `ExFatIoStats` and `OTG_IO_STATS` (proposal F2).

A first attempt at 02:37 passed `--es cache default` without credentials: the runner unmounted
everything to apply it and ended `NO DRIVES MOUNTED`, with no result. The `d626181` build was
reinstalled over `8c6bc7d` with D1 still mounted after the second run had finished (read-only
sections, nothing writing). Nothing was written to the drive; the laptop check of D1 is still
owed at the end of the milestone.

## 2026-11-25: the held grant on the R8 build after the :mount-core move, OnePlus 7, Drive 1

Engine extraction Milestone 2: `RawBlockDevice`, `SlicedBlockDevice`, `FileBlockDevice` and
`DocumentSource` moved from `:app` into the JVM module `:mount-core` (`8c6bc7d`), with the
`RawBlockDevice` keep rule now in the module's jar. Native code names `RawBlockDevice` in its
callback signatures, so the check is on a shrunk build: **minified** `8c6bc7d` (release code
and R8, debug key, store package and authority; installed over debug `a6a5286`, not
debuggable). No benchmark sections ran. OnePlus 7 (GM1901, LineageOS 23.2, Android 16,
SDK 36), Drive 1 (`…6B31`).

| Step | Result |
|---|---|
| Eject in the debug app (7 partitions), `sm unmount` of Android's four mounts, `adb install -r` | done |
| Launch: auto mount | all 7 plain partitions mounted, FAT32, the four APFS (read-only), NTFS, ext4, with used and free space on each card |
| `tools/saf-probe` reads `size_1048577.bin` through the grant on `884fb1f107:/BENCH/edge` held since 11-24 (D1EXFAT, through libexfat's JNI callbacks) | same document ID, 1,048,577 B, SHA-256 `31eb9165…063ff4`, the 6 standard columns, flags 70 |
| The grant opens `BENCH/large/seq_2100m.bin` and `BENCH/edge/../large/seq_2100m.bin` | both refused with SecurityException (not a descendant) |
| Eject in the app, `sm unmount` of Android's mounts | done |

Not covered: no write ran (F1's writable exFAT check stays for the disk-engine move), and only
the exFAT partition was read through a grant; the others were mounted and their space read.
Nothing was written to the drive by these steps.

## 2026-11-24: provider upgrade and confinement on the OnePlus 7, Drive 1 (D1EXFAT)

Engine extraction Milestones 0 and 1 (`docs/ENGINE_BASELINE.md`). No benchmark sections ran; this
is a read through another app's grant. OnePlus 7 (GM1901, LineageOS 23.2, Android 16, SDK 36),
Drive 1 (`…6B31`), D1EXFAT. Debug builds, which carry the store package and authority.

| Step | Build | Result |
|---|---|---|
| `tools/saf-probe` takes a picker grant on `BENCH/edge` and reads `size_1048577.bin` | debug `b483c68` | 1,048,577 B, SHA-256 `31eb9165…063ff4` = manifest; the 6 standard columns, flags 70 |
| The grant opens `BENCH/large/seq_2100m.bin`, D1FAT32's copy of the file, and `BENCH/edge/../large/seq_2100m.bin` | debug `b483c68` | the first two refused (SecurityException); the `..` path passed the ancestry check and failed only at lookup (FileNotFoundException) |
| Eject, `adb install -r`, D1 mounted again; the same grant reads the same file | debug `800ebf0` | same document ID, bytes, SHA-256, columns and flags |
| The same three opens | debug `800ebf0` | all three refused with SecurityException |
| Eject, `adb install -r`, D1 mounted again; the same read and the same three opens | debug `a6a5286` (lookup through `DocumentSource`) | same document ID, bytes, SHA-256, columns and flags; all three refused with SecurityException |

Nothing was written to the drive by these steps. Before the first install, the benchmark build
still had D1 mounted and was force-stopped without an Eject; nothing was writing, but Android may
have mounted D1's plain partitions briefly. The laptop check at the end of the milestone will say.

## 2026-11-24: Format inside BitLocker on the OnePlus 7, Drive 1 (D1BLEXFAT)

`efd963e` (Format inside BitLocker, around BitLocker's own metadata) shipped in #175 with only the emulator case `format_bitlocker_ntfs` behind it. This is its hardware run. Benchmark build `0.5.4-bench (53) commit 4839137` (`main` after #186 and #177) on the OnePlus 7 (GM1901, LineageOS 23.2, Android 16, SDK 36).

| Step | Time | Result |
|---|---|---|
| Format, Partition 11 (D1BLEXFAT, BitLocker AES-XTS 256 + exFAT), exFAT, label kept, Quick off (every sector overwritten) | confirmed about 14:38, "Formatted as exFAT and mounted." on screen at the 14:44:26 check (the check polled every 20 s) | done, no error |
| Benchmark `op7-blfmt` (free, write, unaligned, correct, bigwrite) on the new volume | 14:46 | **nothing written**: the volume has no `BENCH/MANIFEST.txt`, so the suite runs block reads only, by design. freeSpace first 4.8 ms, then 3.8 ms avg over 5 |
| Files app "Copy to…" of `big-1g.bin` (1,073,741,824 bytes) and `small.bin` (300,000 bytes), random data made on the phone, onto the new volume | 15:02:59 to about 15:15 | done, no error notification; about 1.5 MB/s through the Files app and the provider (the app's own bigwrite on this partition and phone measured 7.34 MB/s in `op7-054e`; the Files-app path has no earlier figure) |
| Eject in the app, then `sm unmount` of Android's mounts | 15:16 | done |

Host check after the run (`matrix/d1-after-op7-blfmt.md`):
- D1BLEXFAT: `cryptsetup bitlkDump` reads the header and both protectors (passphrase and recovery). Decrypted with `scripts/bitlk_decrypt.py`, which shares no code with the app: `fsck.exfat -n` clean, 1 directory, 2 files. Mounted read-only, `big-1g.bin` SHA-256 `9ea50914…cad1` and `small.bin` `ec99e4d1…2f0b`, both equal to the hashes taken on the phone before the copy. The new exFAT is 5,866,078,208 bytes in the 5,872,025,600-byte partition. The 20,898 fixtures are gone, as a Format should leave it.
- The other nine: D1BLNTFS, the neighbouring BitLocker partition, CLEAN with every fixture matched; the four APFS, D1EXFAT, D1NTFS and D1EXT4 CLEAN. D1FAT32 failed only on the dirty flag (boot sector byte 0x41) with all 20,995 fixtures matched: Android mounted D1's plain partitions for a few seconds after each Eject (14:16 and 15:16), the same finding as Pixel D1FAT32 above.

Restore: `write_matrix_drive.sh --only D1BLEXFAT` from the build image, then a full read-back (`matrix/d1-after-blfmt-restore.md`): D1BLEXFAT CLEAN with 20,898 of 20,898 fixtures, 9 of 10 CLEAN, D1FAT32 the dirty flag only.

## Commit hashes after the merges of #196 and #198

Both were rebase-merged, so `main` has new hashes. The sections above name the PR's commits.
Look the PR hash up here to find it on `main`.

### #196: Gradle tasks qualified, tag lookups scoped (engine split, Milestone 2)

| At the PR head | On `main` | Commit |
|---|---|---|
| `66a64e8` | `8b717b6` | build: qualify Gradle tasks to :app and scope tag lookups to OTG's tags |
| `d1bc47d` | `9ce796e` | docs: hash tables for the rebase-merges of #188, #189, #190 and #193 |

### #198: BitLocker drives from Windows offered for unlocking (#184)

| At the PR head | On `main` | Commit |
|---|---|---|
| `b17a8ea` | `6427b41` | test: a BitLocker To Go fixture, m_bitlocker_togo_fat32 |
| `64aa1e1` | `8f77119` | fix: BitLocker To Go drives are offered for unlocking, not mounted as FAT32 |
| `c64bbc5` | `0296307` | test: a FAT32 USB stick encrypted by Windows 11 is offered for unlocking |
| `021d688` | `06fcb18` | test: the E2E matrix gains BitLocker as Windows 11 writes it on FAT32 |

## Commit hashes after the merges of #186 and #177

Both were rebase-merged, so `main` has new hashes. The 0.5.4 sections below name the PR's commits. Look the PR hash up here to find it on `main`.

### #186: the 0.5.4 matrix fixes

| At the PR head | On `main` | Commit |
|---|---|---|
| `068d7c7` | `e6a5963` | fix: a USB reset could lose the block before the replayed writes |
| `475972e` | `c4d0b5c` | fix: the drive list no longer waits on a busy volume (ANR) |
| `ccfa3c7` | `dd794bd` | bench: time the drive-list query during bigwrite |
| `c6466d3` | `ce62985` | scripts: format_test_drive.sh for the two spare test sticks |
| `959ac22` | `4307067` | fix: Files app queries answer in bounded time while a drive is busy |
| `b5c79aa` | `deb26e0` | testdata: the provider_* E2E case files |
| `c43aff2` | `c598f0a` | docs: record the 0.5.4 matrix on the Tab, the OnePlus 7 and the Pixel 7 Pro |

### #177: Brazilian Portuguese

| At the PR head | On `main` | Commit |
|---|---|---|
| `e87b063` | `ab95637` | Add Brazilian Portuguese translation (by its contributor) |
| `6069b22` | `4839137` | fix: escape the quotes in the pt-BR strings so the file compiles |

## 2026-11-23 to 11-24: 0.5.4 on the Pixel 7 Pro, all five drives

Benchmark build `0.5.4-bench (53) commit b5c79aa` on the Pixel 7 Pro (Android 17, SDK 37), on AC from the second drive on. Sections: free, block, dir, path, seq, random, opens, write, unaligned, correct, bigwrite, fixtures, one partition per run via `sequence_runs.sh`, which leaves bigwrite out on D5/1's FMT and ENC_TO partitions. `Started` is the phone's clock. No USB resets were logged. Every sequence ended with the Eject, and then unmounted whatever Android mounted once the app let go.

"Drive list during bigwrite" is the `roots query` line from `ccfa3c7`: how many times the app's own drive list was queried through the ContentResolver while bigwrite ran, the slowest answer, and how many took over a second.

Host check, each drive read back on the laptop after its run (`read_matrix_drive.sh` + `verify_matrix_drive.py`, or `verify_d5.sh` for D5/1):
- D1 (`matrix/d1-after-px-054a.md`): **9 of 10 CLEAN.** D1FAT32 FAILED on its checker alone. The only difference between its primary and backup boot sectors is byte 0x41, the FAT32 dirty flag (01 against 00). All 20,995 fixtures matched and `big.bin` matched the bigwrite keystream. Android mounted this plain partition after the Eject and set the flag. The owner accepted it, since no data was wrong.
- D2/2 (`matrix/d2copy-after-px-054b.md`): **ALL CLEAN.**
- D3 (`matrix/d3-after-px-054c.md`): **8 of 10 CLEAN.** D3EXT2 and D3EXT3 show 1 MiB changed against the build image. That is the superblock the OnePlus 7's Android mount wrote on 11-22 (next section). Both superblocks still read last mount 11-22 22:14:00 and mount count 1, so nothing on the Pixel mounted or wrote them. `e2fsck` clean, every fixture matched.
- D4 (`matrix/d4-after-px-054e.md`): **ALL CLEAN.** The eight read-only ext2 and ext3 partitions are unchanged byte for byte.
- D5/1 (`matrix/px-054d-d5-1-verify.txt`): **ALL CLEAN.** Every checker clean, every manifest file matched (p1 to p6 against `matrix/vcx`, p7 to p10 against `matrix/vcx-EF449`). The FAT32 dirty flag the OnePlus left on p8 and p9 was not there this time.

| Run | Device | Build | Partition | Started | Write verify | bigwrite | Drive list during bigwrite | Fixtures |
|---|---|---|---|---|---|---|---|---|
| px-054a-d1fat32 | Pixel 7 Pro | `b5c79aa` | D1FAT32 | 19:51 | ALL PASSED | 2.2 GB at 5.76 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 14.37 MB/s | 494, slowest 570 ms, 0 over 1 s | ALL 20995 MATCHED |
| px-054a-d1exfat | Pixel 7 Pro | `b5c79aa` | D1EXFAT | 20:08 | ALL PASSED | 2.2 GB at 5.39 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 12.07 MB/s | 476, slowest 549 ms, 0 over 1 s | ALL 20963 MATCHED |
| px-054a-d1ntfs | Pixel 7 Pro | `b5c79aa` | D1NTFS | 20:26 | ALL PASSED | 2.2 GB at 2.20 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 14.69 MB/s | 818, slowest 587 ms, 0 over 1 s | ALL 21052 MATCHED |
| px-054a-d1ext4 | Pixel 7 Pro | `b5c79aa` | D1EXT4 | 20:50 | ALL PASSED | 2.2 GB at 4.07 MB/s; tree skipped, 468 MB free, needs 697 MB; read back 11.91 MB/s | 588, slowest 581 ms, 0 over 1 s | ALL 20854 MATCHED |
| px-054a-d1blntfs | Pixel 7 Pro | `b5c79aa` | D1BLNTFS | 21:11 | ALL PASSED | 2.2 GB at 2.08 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 11.18 MB/s | 908, slowest 594 ms, 0 over 1 s | ALL 20905 MATCHED |
| px-054a-d1blexfat | Pixel 7 Pro | `b5c79aa` | D1BLEXFAT | 21:38 | ALL PASSED | 2.2 GB at 4.09 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 9.60 MB/s | 612, slowest 550 ms, 0 over 1 s | ALL 20898 MATCHED |
| px-054a-d1apfsci | Pixel 7 Pro | `b5c79aa` | D1APFSCI | 22:01 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 22129 MATCHED |
| px-054a-d1apfscs | Pixel 7 Pro | `b5c79aa` | D1APFSCS | 22:15 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 22024 MATCHED |
| px-054a-d1apfseci | Pixel 7 Pro | `b5c79aa` | D1APFSECI | 22:29 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21777 MATCHED |
| px-054a-d1apfsecs | Pixel 7 Pro | `b5c79aa` | D1APFSECS | 22:43 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21911 MATCHED |
| px-054b-d2vcfat32 | Pixel 7 Pro | `b5c79aa` | D2VCFAT32 | 15:58 | ALL PASSED | 2.2 GB at 7.38 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 34.23 MB/s | 350, slowest 565 ms, 0 over 1 s | ALL 20958 MATCHED |
| px-054b-d2vcexfat | Pixel 7 Pro | `b5c79aa` | D2VCEXFAT | 16:09 | ALL PASSED | 2.2 GB at 8.01 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 34.45 MB/s | 288, slowest 544 ms, 0 over 1 s | ALL 20974 MATCHED |
| px-054b-d2vcntfs | Pixel 7 Pro | `b5c79aa` | D2VCNTFS | 16:21 | ALL PASSED | 2.2 GB at 2.92 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 27.71 MB/s | 610, slowest 582 ms, 0 over 1 s | ALL 20919 MATCHED |
| px-054b-d2vcext4 | Pixel 7 Pro | `b5c79aa` | D2VCEXT4 | 16:39 | ALL PASSED | 2.2 GB at 5.50 MB/s; tree skipped, 467 MB free, needs 697 MB; read back 35.06 MB/s | 387, slowest 587 ms, 0 over 1 s | ALL 21071 MATCHED |
| px-054b-d2l1fat32 | Pixel 7 Pro | `b5c79aa` | D2L1FAT32 | 16:52 | ALL PASSED | 2.2 GB at 7.79 MB/s; tree skipped, 569 MB free, needs 697 MB; read back 34.62 MB/s | 335, slowest 568 ms, 0 over 1 s | ALL 20953 MATCHED |
| px-054b-d2l1ext4 | Pixel 7 Pro | `b5c79aa` | D2L1EXT4 | 17:03 | ALL PASSED | 2.2 GB at 5.49 MB/s; tree skipped, 465 MB free, needs 697 MB; read back 35.13 MB/s | 393, slowest 568 ms, 0 over 1 s | ALL 21024 MATCHED |
| px-054b-d2l2exfat | Pixel 7 Pro | `b5c79aa` | D2L2EXFAT | 17:16 | ALL PASSED | 2.2 GB at 8.05 MB/s; tree skipped, 557 MB free, needs 696 MB; read back 33.79 MB/s | 287, slowest 542 ms, 0 over 1 s | ALL 20942 MATCHED |
| px-054b-d2l4ext4 | Pixel 7 Pro | `b5c79aa` | D2L4EXT4 | 17:28 | ALL PASSED | 2.2 GB at 5.35 MB/s; tree skipped, 451 MB free, needs 697 MB; read back 34.07 MB/s | 404, slowest 567 ms, 0 over 1 s | ALL 20888 MATCHED |
| px-054b-d2l4ntfs | Pixel 7 Pro | `b5c79aa` | D2L4NTFS | 17:41 | ALL PASSED | 2.2 GB at 2.82 MB/s; tree skipped, 592 MB free, needs 697 MB; read back 25.53 MB/s | 637, slowest 581 ms, 0 over 1 s | ALL 20927 MATCHED |
| px-054b-d2blfat32 | Pixel 7 Pro | `b5c79aa` | D2BLFAT32 | 18:01 | ALL PASSED | 2.2 GB at 6.59 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 34.85 MB/s | 381, slowest 565 ms, 0 over 1 s | ALL 20974 MATCHED |
| px-054c-d3l1exfat | Pixel 7 Pro | `b5c79aa` | D3L1EXFAT | 18:41 | ALL PASSED | big file skipped, 572 MB free, needs 2200 MB; tree skipped, 572 MB free, needs 696 MB | 17, slowest 12 ms, 0 over 1 s | ALL 20929 MATCHED |
| px-054c-d3l1ntfs | Pixel 7 Pro | `b5c79aa` | D3L1NTFS | 18:47 | ALL PASSED | 2.2 GB at 2.92 MB/s; tree skipped, 606 MB free, needs 697 MB; read back 27.04 MB/s | 614, slowest 568 ms, 0 over 1 s | ALL 20920 MATCHED |
| px-054c-d3l2fat32 | Pixel 7 Pro | `b5c79aa` | D3L2FAT32 | 19:06 | ALL PASSED | 2.2 GB at 6.79 MB/s; tree skipped, 554 MB free, needs 697 MB; read back 32.73 MB/s | 378, slowest 566 ms, 0 over 1 s | ALL 20913 MATCHED |
| px-054c-d3l2ntfs | Pixel 7 Pro | `b5c79aa` | D3L2NTFS | 19:18 | ALL PASSED | 2.2 GB at 2.94 MB/s; tree skipped, 592 MB free, needs 697 MB; read back 26.38 MB/s | 619, slowest 574 ms, 0 over 1 s | ALL 20925 MATCHED |
| px-054c-d3l2ext4 | Pixel 7 Pro | `b5c79aa` | D3L2EXT4 | 19:37 | ALL PASSED | 2.2 GB at 5.07 MB/s; tree skipped, 451 MB free, needs 697 MB; read back 33.27 MB/s | 421, slowest 567 ms, 0 over 1 s | ALL 20939 MATCHED |
| px-054c-d3l4fat32 | Pixel 7 Pro | `b5c79aa` | D3L4FAT32 | 19:50 | ALL PASSED | 2.2 GB at 4.87 MB/s; tree skipped, 554 MB free, needs 697 MB; read back 34.28 MB/s | 501, slowest 562 ms, 0 over 1 s | ALL 20972 MATCHED |
| px-054c-d3l4exfat | Pixel 7 Pro | `b5c79aa` | D3L4EXFAT | 20:05 | ALL PASSED | 2.2 GB at 4.72 MB/s; tree skipped, 557 MB free, needs 696 MB; read back 33.69 MB/s | 434, slowest 542 ms, 0 over 1 s | ALL 20910 MATCHED |
| px-054c-d3ext2 | Pixel 7 Pro | `b5c79aa` | D3EXT2 | 20:20 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21821 MATCHED |
| px-054c-d3ext3 | Pixel 7 Pro | `b5c79aa` | D3EXT3 | 20:25 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21883 MATCHED |
| px-054c-d3blntfs | Pixel 7 Pro | `b5c79aa` | D3BLNTFS | 20:29 | ALL PASSED | 2.2 GB at 2.88 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 28.97 MB/s | 620, slowest 567 ms, 0 over 1 s | ALL 21023 MATCHED |
| px-054d-vc_ats_argon_pim0 | Pixel 7 Pro | `b5c79aa` | VC_ATS_ARGON_PIM0 | 22:06 | ALL PASSED | 2.2 GB at 5.16 MB/s; read back 27.32 MB/s; 251 tree files verified after remount | 573, slowest 512 ms, 0 over 1 s | ALL 20902 MATCHED |
| px-054d-vc_sta_argon_pim1 | Pixel 7 Pro | `b5c79aa` | VC_STA_ARGON_PIM1 | 22:21 | ALL PASSED | 2.2 GB at 6.70 MB/s; read back 27.27 MB/s; 245 tree files verified after remount | 405, slowest 513 ms, 0 over 1 s | ALL 20965 MATCHED |
| px-054d-vc_two_sha512_pim0 | Pixel 7 Pro | `b5c79aa` | VC_TWO_SHA512_PIM0 | 22:35 | ALL PASSED | 2.2 GB at 2.82 MB/s; read back 27.78 MB/s; 251 tree files verified after remount | 1241, slowest 513 ms, 0 over 1 s | ALL 20962 MATCHED |
| px-054d-vc_at_argon_pim1 | Pixel 7 Pro | `b5c79aa` | VC_AT_ARGON_PIM1 | 23:08 | ALL PASSED | 2.2 GB at 6.55 MB/s; read back 32.27 MB/s; 245 tree files verified after remount | 394, slowest 512 ms, 0 over 1 s | ALL 20950 MATCHED |
| px-054d-vc_sa_sha512_pim1 | Pixel 7 Pro | `b5c79aa` | VC_SA_SHA512_PIM1 | 23:23 | ALL PASSED | 2.2 GB at 5.75 MB/s; read back 29.83 MB/s; 251 tree files verified after remount | 514, slowest 511 ms, 0 over 1 s | ALL 20027 MATCHED |
| px-054d-vc_ts_argon_pim31 | Pixel 7 Pro | `b5c79aa` | VC_TS_ARGON_PIM31 | 23:36 | ALL PASSED | 2.2 GB at 7.80 MB/s; read back 30.82 MB/s; 245 tree files verified after remount | 457, slowest 511 ms, 0 over 1 s | ALL 20984 MATCHED |
| px-054d-fmt_exfat | Pixel 7 Pro | `b5c79aa` | FMT_EXFAT | 23:57 | ALL PASSED | not run (FMT/ENC_TO partition) | no bigwrite | ALL 20027 MATCHED |
| px-054d-fmt_fat32 | Pixel 7 Pro | `b5c79aa` | FMT_FAT32 | 00:02 | ALL PASSED | not run (FMT/ENC_TO partition) | no bigwrite | ALL 20027 MATCHED |
| px-054d-enc_to_exfat | Pixel 7 Pro | `b5c79aa` | ENC_TO_EXFAT | 00:07 | ALL PASSED | not run (FMT/ENC_TO partition) | no bigwrite | ALL 20027 MATCHED |
| px-054d-enc_to_fat32 | Pixel 7 Pro | `b5c79aa` | ENC_TO_FAT32 | 00:10 | ALL PASSED | not run (FMT/ENC_TO partition) | no bigwrite | ALL 20027 MATCHED |
| px-054e-d4l1ext2 | Pixel 7 Pro | `b5c79aa` | D4L1EXT2 | 07:22 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21870 MATCHED |
| px-054e-d4l1ext3 | Pixel 7 Pro | `b5c79aa` | D4L1EXT3 | 07:27 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21875 MATCHED |
| px-054e-d4l2ext2 | Pixel 7 Pro | `b5c79aa` | D4L2EXT2 | 07:31 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21678 MATCHED |
| px-054e-d4l2ext3 | Pixel 7 Pro | `b5c79aa` | D4L2EXT3 | 07:36 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21971 MATCHED |
| px-054e-d4l4ext2 | Pixel 7 Pro | `b5c79aa` | D4L4EXT2 | 07:41 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21916 MATCHED |
| px-054e-d4l4ext3 | Pixel 7 Pro | `b5c79aa` | D4L4EXT3 | 07:46 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21846 MATCHED |
| px-054e-d4vcext2 | Pixel 7 Pro | `b5c79aa` | D4VCEXT2 | 07:50 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21948 MATCHED |
| px-054e-d4vcext3 | Pixel 7 Pro | `b5c79aa` | D4VCEXT3 | 07:55 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21956 MATCHED |
| px-054e-d4blfat32 | Pixel 7 Pro | `b5c79aa` | D4BLFAT32 | 08:00 | ALL PASSED | 2.2 GB at 6.85 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 33.21 MB/s | 381, slowest 537 ms, 0 over 1 s | ALL 20918 MATCHED |
| px-054e-d4blexfat | Pixel 7 Pro | `b5c79aa` | D4BLEXFAT | 08:11 | ALL PASSED | 2.2 GB at 8.03 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 34.55 MB/s | 289, slowest 514 ms, 0 over 1 s | ALL 21073 MATCHED |

## 2026-11-22: 0.5.4 on the OnePlus 7, all five drives

Benchmark build `0.5.4-bench (53)` on the OnePlus 7 (GM1901, Android 16, SDK 36), `KEEP_AWAKE=1`. Sections as above, one partition per run via `sequence_runs.sh`. `Started` is the phone's clock. No USB resets were logged. Three builds ran:
- D5/1's first three partitions ran on `b65821c` (op7-054b). The other seven ran on `475972e`, the drive-list ANR fix, installed between partitions once the app was idle (op7-054c).
- D1FAT32 ran on a build labelled `959ac22-dirty` (op7-054d). The uncommitted change was the `testdata/provider_*` E2E case files, committed next as `b5c79aa`, which changes nothing else. So the APK's app code was `b5c79aa`'s.
- Everything else ran on `b5c79aa`.

The Auto mount fingerprint prompt covered the Eject button twice, and the sequence left the drive mounted. `eject_drive.sh` now dismisses the prompt with Back, and the later ejects worked.

Host check after each drive:
- D5/1 (`matrix/op7-054c-d5-1-verify.txt`, then `matrix/op7-054c-d5-1-verify-p7-10.txt`): **every manifest file matched on all ten partitions.** The first pass checked p7 to p10 against the stale `matrix/vcx` manifests and reported mismatches that belonged to the manifests; the second used `matrix/vcx-EF449`, and 20,027 of 20,027 matched on each. p1 to p7 and p10 checked clean. p8 and p9 (both FAT32) gave `fsck.fat` rc=1 for the dirty flag and nothing else. Android mounted the four plain partitions after the Eject (public:8,103 to 8,106), which is what sets that flag. The owner accepted it.
- D1 (`matrix/d1-after-op7-054e.md`): **ALL CLEAN.**
- D4 (`matrix/d4-after-op7-054f.md`): **ALL CLEAN.**
- D2/2 (`matrix/d2copy-after-op7-054g.md`): **ALL CLEAN.**
- D3 (`matrix/d3-after-op7-054h.md`): **8 of 10 CLEAN.** D3EXT2 and D3EXT3 FAILED with 1 MiB changed (chunk 0) on partitions the app never writes. Their superblocks read last mount 11-22 22:14:00, last write 22:14:06 and 22:14:07, mount count 1 and no last-mounted path. Android's vold (LineageOS 23.2) mounted them when the app released the drive at the 22:14 Eject (public:8,104 and 8,105 are p8 and p9), the same thing seen on 11-19. `e2fsck` clean, every fixture matched. The owner accepted it. The two partitions were not restored, so later D3 runs show the same 1 MiB.

| Run | Device | Build | Partition | Started | Write verify | bigwrite | Drive list during bigwrite | Fixtures |
|---|---|---|---|---|---|---|---|---|
| op7-054b-vc_ats_argon_pim0 | OnePlus 7 | `b65821c` | VC_ATS_ARGON_PIM0 | 07:45 | ALL PASSED | 2.2 GB at 5.16 MB/s; read back 13.38 MB/s; 251 tree files verified after remount | not in this build | ALL 20902 MATCHED |
| op7-054b-vc_sta_argon_pim1 | OnePlus 7 | `b65821c` | VC_STA_ARGON_PIM1 | 08:04 | ALL PASSED | 2.2 GB at 5.28 MB/s; read back 12.25 MB/s; 245 tree files verified after remount | not in this build | ALL 20965 MATCHED |
| op7-054b-vc_two_sha512_pim0 | OnePlus 7 | `b65821c` | VC_TWO_SHA512_PIM0 | 08:24 | ALL PASSED | 2.2 GB at 2.92 MB/s; read back 19.99 MB/s; 251 tree files verified after remount | not in this build | ALL 20962 MATCHED |
| op7-054c-vc_at_argon_pim1 | OnePlus 7 | `475972e` | VC_AT_ARGON_PIM1 | 09:20 | ALL PASSED | 2.2 GB at 5.81 MB/s; read back 14.17 MB/s; 245 tree files verified after remount | not in this build | ALL 20950 MATCHED |
| op7-054c-vc_sa_sha512_pim1 | OnePlus 7 | `475972e` | VC_SA_SHA512_PIM1 | 09:40 | ALL PASSED | 2.2 GB at 5.11 MB/s; read back 13.86 MB/s; 251 tree files verified after remount | not in this build | ALL 20027 MATCHED |
| op7-054c-vc_ts_argon_pim31 | OnePlus 7 | `475972e` | VC_TS_ARGON_PIM31 | 09:58 | ALL PASSED | 2.2 GB at 6.32 MB/s; read back 13.42 MB/s; 245 tree files verified after remount | not in this build | ALL 20984 MATCHED |
| op7-054c-fmt_exfat | OnePlus 7 | `475972e` | FMT_EXFAT | 10:24 | ALL PASSED | not run (FMT/ENC_TO partition) | no bigwrite | ALL 20027 MATCHED |
| op7-054c-fmt_fat32 | OnePlus 7 | `475972e` | FMT_FAT32 | 10:30 | ALL PASSED | not run (FMT/ENC_TO partition) | no bigwrite | ALL 20027 MATCHED |
| op7-054c-enc_to_exfat | OnePlus 7 | `475972e` | ENC_TO_EXFAT | 10:35 | ALL PASSED | not run (FMT/ENC_TO partition) | no bigwrite | ALL 20027 MATCHED |
| op7-054c-enc_to_fat32 | OnePlus 7 | `475972e` | ENC_TO_FAT32 | 10:40 | ALL PASSED | not run (FMT/ENC_TO partition) | no bigwrite | ALL 20027 MATCHED |
| op7-054d-d1fat32 | OnePlus 7 | `959ac22-dirty` | D1FAT32 | 11:26 | ALL PASSED | 2.2 GB at 8.51 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 22.74 MB/s | 341, slowest 518 ms, 0 over 1 s | ALL 20995 MATCHED |
| op7-054e-d1exfat | OnePlus 7 | `b5c79aa` | D1EXFAT | 11:40 | ALL PASSED | 2.2 GB at 9.88 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 20.72 MB/s | 282, slowest 514 ms, 0 over 1 s | ALL 20963 MATCHED |
| op7-054e-d1ntfs | OnePlus 7 | `b5c79aa` | D1NTFS | 11:52 | ALL PASSED | 2.2 GB at 3.05 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 26.44 MB/s | 589, slowest 524 ms, 0 over 1 s | ALL 21052 MATCHED |
| op7-054e-d1ext4 | OnePlus 7 | `b5c79aa` | D1EXT4 | 12:09 | ALL PASSED | 2.2 GB at 6.27 MB/s; tree skipped, 468 MB free, needs 697 MB; read back 20.74 MB/s | 371, slowest 519 ms, 0 over 1 s | ALL 20854 MATCHED |
| op7-054e-d1blntfs | OnePlus 7 | `b5c79aa` | D1BLNTFS | 12:22 | ALL PASSED | 2.2 GB at 2.92 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 20.49 MB/s | 614, slowest 1019 ms, 24 over 1 s | ALL 20905 MATCHED |
| op7-054e-d1blexfat | OnePlus 7 | `b5c79aa` | D1BLEXFAT | 12:41 | ALL PASSED | 2.2 GB at 7.34 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 16.04 MB/s | 377, slowest 515 ms, 0 over 1 s | ALL 20898 MATCHED |
| op7-054e-d1apfsci | OnePlus 7 | `b5c79aa` | D1APFSCI | 12:56 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 22129 MATCHED |
| op7-054e-d1apfscs | OnePlus 7 | `b5c79aa` | D1APFSCS | 13:05 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 22024 MATCHED |
| op7-054e-d1apfseci | OnePlus 7 | `b5c79aa` | D1APFSECI | 13:15 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21777 MATCHED |
| op7-054e-d1apfsecs | OnePlus 7 | `b5c79aa` | D1APFSECS | 13:26 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21911 MATCHED |
| op7-054e-d1fat32 | OnePlus 7 | `b5c79aa` | D1FAT32 | 13:37 | ALL PASSED | 2.2 GB at 8.90 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 22.50 MB/s | 331, slowest 519 ms, 0 over 1 s | ALL 20995 MATCHED |
| op7-054f-d4l1ext2 | OnePlus 7 | `b5c79aa` | D4L1EXT2 | 14:22 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21870 MATCHED |
| op7-054f-d4l1ext3 | OnePlus 7 | `b5c79aa` | D4L1EXT3 | 14:28 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21875 MATCHED |
| op7-054f-d4l2ext2 | OnePlus 7 | `b5c79aa` | D4L2EXT2 | 14:35 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21678 MATCHED |
| op7-054f-d4l2ext3 | OnePlus 7 | `b5c79aa` | D4L2EXT3 | 14:42 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21971 MATCHED |
| op7-054f-d4l4ext2 | OnePlus 7 | `b5c79aa` | D4L4EXT2 | 14:48 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21916 MATCHED |
| op7-054f-d4l4ext3 | OnePlus 7 | `b5c79aa` | D4L4EXT3 | 14:55 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21846 MATCHED |
| op7-054f-d4vcext2 | OnePlus 7 | `b5c79aa` | D4VCEXT2 | 15:02 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21948 MATCHED |
| op7-054f-d4vcext3 | OnePlus 7 | `b5c79aa` | D4VCEXT3 | 15:08 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21956 MATCHED |
| op7-054f-d4blfat32 | OnePlus 7 | `b5c79aa` | D4BLFAT32 | 15:15 | ALL PASSED | 2.2 GB at 6.65 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 16.92 MB/s | 466, slowest 513 ms, 0 over 1 s | ALL 20918 MATCHED |
| op7-054f-d4blexfat | OnePlus 7 | `b5c79aa` | D4BLEXFAT | 15:31 | ALL PASSED | 2.2 GB at 7.16 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 16.89 MB/s | 402, slowest 511 ms, 0 over 1 s | ALL 21073 MATCHED |
| op7-054g-d2vcfat32 | OnePlus 7 | `b5c79aa` | D2VCFAT32 | 16:41 | ALL PASSED | 2.2 GB at 7.59 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 17.64 MB/s | 406, slowest 517 ms, 0 over 1 s | ALL 20958 MATCHED |
| op7-054g-d2vcexfat | OnePlus 7 | `b5c79aa` | D2VCEXFAT | 16:55 | ALL PASSED | 2.2 GB at 7.19 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 16.06 MB/s | 390, slowest 514 ms, 0 over 1 s | ALL 20974 MATCHED |
| op7-054g-d2vcntfs | OnePlus 7 | `b5c79aa` | D2VCNTFS | 17:11 | ALL PASSED | 2.2 GB at 3.02 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 19.26 MB/s | 625, slowest 1016 ms, 19 over 1 s | ALL 20919 MATCHED |
| op7-054g-d2vcext4 | OnePlus 7 | `b5c79aa` | D2VCEXT4 | 17:31 | ALL PASSED | 2.2 GB at 5.86 MB/s; tree skipped, 467 MB free, needs 697 MB; read back 16.24 MB/s | 445, slowest 522 ms, 0 over 1 s | ALL 21071 MATCHED |
| op7-054g-d2l1fat32 | OnePlus 7 | `b5c79aa` | D2L1FAT32 | 17:47 | ALL PASSED | 2.2 GB at 7.52 MB/s; tree skipped, 569 MB free, needs 697 MB; read back 17.78 MB/s | 412, slowest 519 ms, 0 over 1 s | ALL 20953 MATCHED |
| op7-054g-d2l1ext4 | OnePlus 7 | `b5c79aa` | D2L1EXT4 | 18:00 | ALL PASSED | 2.2 GB at 5.86 MB/s; tree skipped, 465 MB free, needs 697 MB; read back 16.21 MB/s | 448, slowest 527 ms, 0 over 1 s | ALL 21024 MATCHED |
| op7-054g-d2l2exfat | OnePlus 7 | `b5c79aa` | D2L2EXFAT | 18:16 | ALL PASSED | 2.2 GB at 7.33 MB/s; tree skipped, 557 MB free, needs 696 MB; read back 16.01 MB/s | 388, slowest 517 ms, 0 over 1 s | ALL 20942 MATCHED |
| op7-054g-d2l4ext4 | OnePlus 7 | `b5c79aa` | D2L4EXT4 | 18:32 | ALL PASSED | 2.2 GB at 5.60 MB/s; tree skipped, 451 MB free, needs 697 MB; read back 16.16 MB/s | 458, slowest 526 ms, 0 over 1 s | ALL 20888 MATCHED |
| op7-054g-d2l4ntfs | OnePlus 7 | `b5c79aa` | D2L4NTFS | 18:48 | ALL PASSED | 2.2 GB at 2.95 MB/s; tree skipped, 592 MB free, needs 697 MB; read back 19.11 MB/s | 651, slowest 519 ms, 0 over 1 s | ALL 20927 MATCHED |
| op7-054g-d2blfat32 | OnePlus 7 | `b5c79aa` | D2BLFAT32 | 19:08 | ALL PASSED | 2.2 GB at 6.95 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 19.02 MB/s | 427, slowest 517 ms, 0 over 1 s | ALL 20974 MATCHED |
| op7-054h-d3l1exfat | OnePlus 7 | `b5c79aa` | D3L1EXFAT | 19:45 | ALL PASSED | big file skipped, 572 MB free, needs 2200 MB; tree skipped, 572 MB free, needs 696 MB | 22, slowest 12 ms, 0 over 1 s | ALL 20929 MATCHED |
| op7-054h-d3l1ntfs | OnePlus 7 | `b5c79aa` | D3L1NTFS | 19:54 | ALL PASSED | 2.2 GB at 3.00 MB/s; tree skipped, 606 MB free, needs 697 MB; read back 19.26 MB/s | 649, slowest 521 ms, 0 over 1 s | ALL 20920 MATCHED |
| op7-054h-d3l2fat32 | OnePlus 7 | `b5c79aa` | D3L2FAT32 | 20:14 | ALL PASSED | 2.2 GB at 6.72 MB/s; tree skipped, 554 MB free, needs 697 MB; read back 17.37 MB/s | 450, slowest 521 ms, 0 over 1 s | ALL 20913 MATCHED |
| op7-054h-d3l2ntfs | OnePlus 7 | `b5c79aa` | D3L2NTFS | 20:29 | ALL PASSED | 2.2 GB at 2.97 MB/s; tree skipped, 592 MB free, needs 697 MB; read back 18.81 MB/s | 651, slowest 525 ms, 0 over 1 s | ALL 20925 MATCHED |
| op7-054h-d3l2ext4 | OnePlus 7 | `b5c79aa` | D3L2EXT4 | 20:49 | ALL PASSED | 2.2 GB at 5.38 MB/s; tree skipped, 451 MB free, needs 697 MB; read back 16.24 MB/s | 471, slowest 523 ms, 0 over 1 s | ALL 20939 MATCHED |
| op7-054h-d3l4fat32 | OnePlus 7 | `b5c79aa` | D3L4FAT32 | 21:06 | ALL PASSED | 2.2 GB at 4.98 MB/s; tree skipped, 554 MB free, needs 697 MB; read back 18.27 MB/s | 556, slowest 519 ms, 0 over 1 s | ALL 20972 MATCHED |
| op7-054h-d3l4exfat | OnePlus 7 | `b5c79aa` | D3L4EXFAT | 21:23 | ALL PASSED | 2.2 GB at 4.80 MB/s; tree skipped, 557 MB free, needs 696 MB; read back 16.16 MB/s | 503, slowest 514 ms, 0 over 1 s | ALL 20910 MATCHED |
| op7-054h-d3ext2 | OnePlus 7 | `b5c79aa` | D3EXT2 | 21:43 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21821 MATCHED |
| op7-054h-d3ext3 | OnePlus 7 | `b5c79aa` | D3EXT3 | 21:48 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21883 MATCHED |
| op7-054h-d3blntfs | OnePlus 7 | `b5c79aa` | D3BLNTFS | 21:54 | ALL PASSED | 2.2 GB at 2.88 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 20.39 MB/s | 658, slowest 527 ms, 0 over 1 s | ALL 21023 MATCHED |

## 2026-11-21 to 11-23: 0.5.4 on the Galaxy Tab A9+, all five drives

Benchmark build `0.5.4-bench (53)` on the Galaxy Tab A9+ (SM-X210, Android 16, SDK 36). Sections as above, one partition per run via `sequence_runs.sh`. `Started` is the Tab's clock. Builds: `b65821c` for D1 and D2/2's first seven partitions (tab-054b), `ccfa3c7` for D2/2's last four (tab-054c), and `b5c79aa` for D3, D5/1 and D4 (tab-054c, tab-054d, tab-054e). The app logged USB resets and recovered from each: 21 in tab-054b, 12 in tab-054c, 1 in tab-054d, none in tab-054e.

**D2L2EXFAT on `b65821c` FAILED bigwrite.** `big.bin` read back after the remount differed at byte 1,443,520,512. A read at 23:17 needed a USB reset, and the replay wrote the last 904 KiB again from block 77,716,137. The laptop read-back found exactly one wrong 512-byte sector, device sector 77,716,136, the one just before the replay window and in the same 4 KiB unit. exFAT's fsck was clean and all 20,942 fixtures matched, so only the keystream check could see it. `068d7c7` fixed it, and D2L2EXFAT has passed since on `ccfa3c7` here and on `b5c79aa` on the OnePlus 7 and the Pixel 7 Pro.

Two runs produced no result and have no row: D2L4EXT4 on 11-21 at 23:28, which did not finish, and D3L1EXFAT on 11-22 at 07:36, killed by the second ANR while it deleted the old `big.bin`. The Tab's sequences logged "no sign of the eject after 60 s" each time. Before each unplug the app held no drive and Android had nothing mounted.

Host check after each drive:
- D1 (`matrix/d1-after-tab-054b.md`): **ALL CLEAN.**
- D2/2 after the `b65821c` runs (`matrix/d2copy-after-tab-054b.md`): **1 of 10 NOT CLEAN**, D2L2EXFAT's `big.bin` DIFFERS as above. Checker clean, fixtures matched.
- D2/2 after the `ccfa3c7` runs (`matrix/d2copy-after-tab-054c.md`): **ALL CLEAN.** D2L2EXFAT's `big.bin` was written again and matched.
- D3 (`matrix/d3-after-tab-054c.md`): **ALL CLEAN.**
- D5/1 (`matrix/tab-054d-d5-1-verify.txt`): **ALL CLEAN.**
- D4 (`matrix/d4-after-tab-054e.md`): **ALL CLEAN.**

| Run | Device | Build | Partition | Started | Write verify | bigwrite | Drive list during bigwrite | Fixtures |
|---|---|---|---|---|---|---|---|---|
| tab-054b-d1fat32 | Galaxy Tab A9+ | `b65821c` | D1FAT32 | 17:25 | ALL PASSED | 2.2 GB at 6.86 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 20.17 MB/s | not in this build | ALL 20995 MATCHED |
| tab-054b-d1exfat | Galaxy Tab A9+ | `b65821c` | D1EXFAT | 17:38 | ALL PASSED | 2.2 GB at 6.18 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 17.63 MB/s | not in this build | ALL 20963 MATCHED |
| tab-054b-d1ntfs | Galaxy Tab A9+ | `b65821c` | D1NTFS | 17:53 | ALL PASSED | 2.2 GB at 2.23 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 20.87 MB/s | not in this build | ALL 21052 MATCHED |
| tab-054b-d1ext4 | Galaxy Tab A9+ | `b65821c` | D1EXT4 | 18:16 | ALL PASSED | 2.2 GB at 4.30 MB/s; tree skipped, 468 MB free, needs 697 MB; read back 17.42 MB/s | not in this build | ALL 20854 MATCHED |
| tab-054b-d1blntfs | Galaxy Tab A9+ | `b65821c` | D1BLNTFS | 18:33 | ALL PASSED | 2.2 GB at 2.15 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 14.21 MB/s | not in this build | ALL 20905 MATCHED |
| tab-054b-d1blexfat | Galaxy Tab A9+ | `b65821c` | D1BLEXFAT | 18:59 | ALL PASSED | 2.2 GB at 4.54 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 10.59 MB/s | not in this build | ALL 20898 MATCHED |
| tab-054b-d1apfsci | Galaxy Tab A9+ | `b65821c` | D1APFSCI | 19:19 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 22129 MATCHED |
| tab-054b-d1apfscs | Galaxy Tab A9+ | `b65821c` | D1APFSCS | 19:31 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 22024 MATCHED |
| tab-054b-d1apfseci | Galaxy Tab A9+ | `b65821c` | D1APFSECI | 19:44 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21777 MATCHED |
| tab-054b-d1apfsecs | Galaxy Tab A9+ | `b65821c` | D1APFSECS | 19:58 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21911 MATCHED |
| tab-054b-d2vcfat32 | Galaxy Tab A9+ | `b65821c` | D2VCFAT32 | 21:00 | ALL PASSED | 2.2 GB at 5.04 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 12.38 MB/s | not in this build | ALL 20958 MATCHED |
| tab-054b-d2vcexfat | Galaxy Tab A9+ | `b65821c` | D2VCEXFAT | 21:19 | ALL PASSED | 2.2 GB at 4.69 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 10.78 MB/s | not in this build | ALL 20974 MATCHED |
| tab-054b-d2vcntfs | Galaxy Tab A9+ | `b65821c` | D2VCNTFS | 21:40 | ALL PASSED | 2.2 GB at 2.15 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 14.08 MB/s | not in this build | ALL 20919 MATCHED |
| tab-054b-d2vcext4 | Galaxy Tab A9+ | `b65821c` | D2VCEXT4 | 22:07 | ALL PASSED | 2.2 GB at 4.17 MB/s; tree skipped, 467 MB free, needs 697 MB; read back 11.83 MB/s | not in this build | ALL 21071 MATCHED |
| tab-054b-d2l1fat32 | Galaxy Tab A9+ | `b65821c` | D2L1FAT32 | 22:28 | ALL PASSED | 2.2 GB at 5.14 MB/s; tree skipped, 569 MB free, needs 697 MB; read back 12.26 MB/s | not in this build | ALL 20953 MATCHED |
| tab-054b-d2l1ext4 | Galaxy Tab A9+ | `b65821c` | D2L1EXT4 | 22:47 | ALL PASSED | 2.2 GB at 3.78 MB/s; tree skipped, 465 MB free, needs 697 MB; read back 10.78 MB/s | not in this build | ALL 21024 MATCHED |
| tab-054b-d2l2exfat | Galaxy Tab A9+ | `b65821c` | D2L2EXFAT | 23:09 | ALL PASSED | 2.2 GB at 4.78 MB/s; tree skipped, 558 MB free, needs 696 MB; read back **DIFFERS at byte 1443520512**; **FAILED** | not in this build | ALL 20942 MATCHED |
| tab-054c-d2l2exfat | Galaxy Tab A9+ | `ccfa3c7` | D2L2EXFAT | 10:11 | ALL PASSED | 2.2 GB at 4.71 MB/s; tree skipped, 557 MB free, needs 696 MB; read back 10.57 MB/s | 561, slowest 522 ms, 0 over 1 s | ALL 20942 MATCHED |
| tab-054c-d2l4ext4 | Galaxy Tab A9+ | `ccfa3c7` | D2L4EXT4 | 10:32 | ALL PASSED | 2.2 GB at 3.20 MB/s; tree skipped, 451 MB free, needs 697 MB; read back 9.67 MB/s | 772, slowest 540 ms, 0 over 1 s | ALL 20888 MATCHED |
| tab-054c-d2l4ntfs | Galaxy Tab A9+ | `ccfa3c7` | D2L4NTFS | 10:57 | ALL PASSED | 2.2 GB at 2.25 MB/s; tree skipped, 592 MB free, needs 697 MB; read back 14.66 MB/s | 839, slowest 536 ms, 0 over 1 s | ALL 20927 MATCHED |
| tab-054c-d2blfat32 | Galaxy Tab A9+ | `ccfa3c7` | D2BLFAT32 | 11:23 | ALL PASSED | 2.2 GB at 4.95 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 14.62 MB/s | 575, slowest 523 ms, 0 over 1 s | ALL 20974 MATCHED |
| tab-054c-d3l1exfat | Galaxy Tab A9+ | `b5c79aa` | D3L1EXFAT | 14:17 | ALL PASSED | big file skipped, 572 MB free, needs 2200 MB; tree skipped, 572 MB free, needs 696 MB | 22, slowest 24 ms, 0 over 1 s | ALL 20929 MATCHED |
| tab-054c-d3l1ntfs | Galaxy Tab A9+ | `b5c79aa` | D3L1NTFS | 14:27 | ALL PASSED | 2.2 GB at 2.27 MB/s; tree skipped, 606 MB free, needs 697 MB; read back 14.77 MB/s | 832, slowest 539 ms, 0 over 1 s | ALL 20920 MATCHED |
| tab-054c-d3l2fat32 | Galaxy Tab A9+ | `b5c79aa` | D3L2FAT32 | 14:52 | ALL PASSED | 2.2 GB at 4.93 MB/s; tree skipped, 554 MB free, needs 697 MB; read back 11.63 MB/s | 606, slowest 529 ms, 0 over 1 s | ALL 20913 MATCHED |
| tab-054c-d3l2ntfs | Galaxy Tab A9+ | `b5c79aa` | D3L2NTFS | 15:11 | ALL PASSED | 2.2 GB at 2.25 MB/s; tree skipped, 592 MB free, needs 697 MB; read back 14.70 MB/s | 837, slowest 537 ms, 0 over 1 s | ALL 20925 MATCHED |
| tab-054c-d3l2ext4 | Galaxy Tab A9+ | `b5c79aa` | D3L2EXT4 | 15:37 | ALL PASSED | 2.2 GB at 4.04 MB/s; tree skipped, 451 MB free, needs 697 MB; read back 11.86 MB/s | 617, slowest 526 ms, 0 over 1 s | ALL 20939 MATCHED |
| tab-054c-d3l4fat32 | Galaxy Tab A9+ | `b5c79aa` | D3L4FAT32 | 15:58 | ALL PASSED | 2.2 GB at 3.61 MB/s; tree skipped, 554 MB free, needs 697 MB; read back 13.17 MB/s | 753, slowest 525 ms, 0 over 1 s | ALL 20972 MATCHED |
| tab-054c-d3l4exfat | Galaxy Tab A9+ | `b5c79aa` | D3L4EXFAT | 16:20 | ALL PASSED | 2.2 GB at 3.32 MB/s; tree skipped, 557 MB free, needs 696 MB; read back 10.75 MB/s | 708, slowest 538 ms, 0 over 1 s | ALL 20910 MATCHED |
| tab-054c-d3ext2 | Galaxy Tab A9+ | `b5c79aa` | D3EXT2 | 16:45 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21821 MATCHED |
| tab-054c-d3ext3 | Galaxy Tab A9+ | `b5c79aa` | D3EXT3 | 16:51 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21883 MATCHED |
| tab-054c-d3blntfs | Galaxy Tab A9+ | `b5c79aa` | D3BLNTFS | 16:57 | ALL PASSED | 2.2 GB at 2.06 MB/s; tree skipped, 608 MB free, needs 697 MB; read back 14.03 MB/s | 903, slowest 535 ms, 0 over 1 s | ALL 21023 MATCHED |
| tab-054d-vc_ats_argon_pim0 | Galaxy Tab A9+ | `b5c79aa` | VC_ATS_ARGON_PIM0 | 18:11 | ALL PASSED | 2.2 GB at 4.06 MB/s; read back 9.49 MB/s; 251 tree files verified after remount | 870, slowest 509 ms, 0 over 1 s | ALL 20902 MATCHED |
| tab-054d-vc_sta_argon_pim1 | Galaxy Tab A9+ | `b5c79aa` | VC_STA_ARGON_PIM1 | 18:36 | ALL PASSED | 2.2 GB at 4.36 MB/s; read back 9.40 MB/s; 245 tree files verified after remount | 700, slowest 509 ms, 0 over 1 s | ALL 20965 MATCHED |
| tab-054d-vc_two_sha512_pim0 | Galaxy Tab A9+ | `b5c79aa` | VC_TWO_SHA512_PIM0 | 19:00 | ALL PASSED | 2.2 GB at 2.27 MB/s; read back 15.18 MB/s; 251 tree files verified after remount | 1570, slowest 519 ms, 0 over 1 s | ALL 20962 MATCHED |
| tab-054d-vc_at_argon_pim1 | Galaxy Tab A9+ | `b5c79aa` | VC_AT_ARGON_PIM1 | 19:43 | ALL PASSED | 2.2 GB at 4.55 MB/s; read back 10.60 MB/s; 245 tree files verified after remount | 651, slowest 509 ms, 0 over 1 s | ALL 20950 MATCHED |
| tab-054d-vc_sa_sha512_pim1 | Galaxy Tab A9+ | `b5c79aa` | VC_SA_SHA512_PIM1 | 20:08 | ALL PASSED | 2.2 GB at 4.34 MB/s; read back 9.41 MB/s; 251 tree files verified after remount | 843, slowest 506 ms, 0 over 1 s | ALL 20027 MATCHED |
| tab-054d-vc_ts_argon_pim31 | Galaxy Tab A9+ | `b5c79aa` | VC_TS_ARGON_PIM31 | 20:30 | ALL PASSED | 2.2 GB at 4.43 MB/s; read back 8.91 MB/s; 245 tree files verified after remount | 818, slowest 507 ms, 0 over 1 s | ALL 20984 MATCHED |
| tab-054d-fmt_exfat | Galaxy Tab A9+ | `b5c79aa` | FMT_EXFAT | 21:05 | ALL PASSED | not run (FMT/ENC_TO partition) | no bigwrite | ALL 20027 MATCHED |
| tab-054d-fmt_fat32 | Galaxy Tab A9+ | `b5c79aa` | FMT_FAT32 | 21:11 | ALL PASSED | not run (FMT/ENC_TO partition) | no bigwrite | ALL 20027 MATCHED |
| tab-054d-enc_to_exfat | Galaxy Tab A9+ | `b5c79aa` | ENC_TO_EXFAT | 21:17 | ALL PASSED | not run (FMT/ENC_TO partition) | no bigwrite | ALL 20027 MATCHED |
| tab-054d-enc_to_fat32 | Galaxy Tab A9+ | `b5c79aa` | ENC_TO_FAT32 | 21:22 | ALL PASSED | not run (FMT/ENC_TO partition) | no bigwrite | ALL 20027 MATCHED |
| tab-054e-d4l1ext2 | Galaxy Tab A9+ | `b5c79aa` | D4L1EXT2 | 22:03 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21870 MATCHED |
| tab-054e-d4l1ext3 | Galaxy Tab A9+ | `b5c79aa` | D4L1EXT3 | 22:11 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21875 MATCHED |
| tab-054e-d4l2ext2 | Galaxy Tab A9+ | `b5c79aa` | D4L2EXT2 | 22:19 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21678 MATCHED |
| tab-054e-d4l2ext3 | Galaxy Tab A9+ | `b5c79aa` | D4L2EXT3 | 22:27 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21971 MATCHED |
| tab-054e-d4l4ext2 | Galaxy Tab A9+ | `b5c79aa` | D4L4EXT2 | 22:35 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21916 MATCHED |
| tab-054e-d4l4ext3 | Galaxy Tab A9+ | `b5c79aa` | D4L4EXT3 | 22:44 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21846 MATCHED |
| tab-054e-d4vcext2 | Galaxy Tab A9+ | `b5c79aa` | D4VCEXT2 | 22:52 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21948 MATCHED |
| tab-054e-d4vcext3 | Galaxy Tab A9+ | `b5c79aa` | D4VCEXT3 | 23:00 | SKIPPED (read-only) | SKIPPED (read-only) | no bigwrite | ALL 21956 MATCHED |
| tab-054e-d4blfat32 | Galaxy Tab A9+ | `b5c79aa` | D4BLFAT32 | 23:08 | ALL PASSED | 2.2 GB at 5.15 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 13.03 MB/s | 579, slowest 520 ms, 0 over 1 s | ALL 20918 MATCHED |
| tab-054e-d4blexfat | Galaxy Tab A9+ | `b5c79aa` | D4BLEXFAT | 23:26 | ALL PASSED | 2.2 GB at 5.08 MB/s; tree skipped, 574 MB free, needs 696 MB; read back 13.26 MB/s | 507, slowest 512 ms, 0 over 1 s | ALL 21073 MATCHED |

## 2026-11-22: the drive-list ANR on the Galaxy Tab A9+, before and after `475972e`

bigwrite only, on D2/2. Two ANRs on `b65821c` came from the provider's drive list (`queryRoots`) waiting on a volume's lock during a long write or delete; `475972e` has the details. The four `b65821c` runs tried to reproduce it, and that build has no drive-list probe. `b362621` is a control that is not to be merged (branch `anr-control`): `ccfa3c7` with `queryRoots` reading free space directly again. On the same partition, the control's slowest drive-list query took 13,472 ms and three took over a second. With the fix (`ccfa3c7`) the slowest took 532 ms and none took over a second. The app logged 6 USB resets in tab-anr-old and 3 in tab-anr-ctl, and recovered from each.

Host check: D2/2 was read back after the `ccfa3c7` D2/2 runs that followed these (`matrix/d2copy-after-tab-054c.md`, **ALL CLEAN**). Those runs wrote `big.bin` again on all three partitions used here, so that check covers the drive's structure, not these runs' `big.bin`.

| Run | Device | Build | Partition | Started | Write verify | bigwrite | Drive list during bigwrite | Fixtures |
|---|---|---|---|---|---|---|---|---|
| tab-anr-old-d2l2exfat | Galaxy Tab A9+ | `b65821c` | D2L2EXFAT | 08:20 | not run | 2.2 GB at 4.75 MB/s; tree skipped, 558 MB free, needs 696 MB; read back 8.56 MB/s | not in this build | not run |
| tab-anr-old2-d2l2exfat | Galaxy Tab A9+ | `b65821c` | D2L2EXFAT | 08:34 | not run | 2.2 GB at 3.78 MB/s; tree skipped, 558 MB free, needs 696 MB; read back 7.91 MB/s | not in this build | not run |
| tab-anr-old3-d2l4ntfs | Galaxy Tab A9+ | `b65821c` | D2L4NTFS | 08:50 | not run | 2.2 GB at 1.86 MB/s; tree skipped, 592 MB free, needs 697 MB; read back 9.23 MB/s | not in this build | not run |
| tab-anr-old4-d2blfat32 | Galaxy Tab A9+ | `b65821c` | D2BLFAT32 | 09:17 | not run | 2.2 GB at 3.54 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 8.26 MB/s | not in this build | not run |
| tab-anr-ctl-d2blfat32 | Galaxy Tab A9+ | `b362621` | D2BLFAT32 | 09:37 | not run | 2.2 GB at 3.94 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 8.18 MB/s | 784, slowest 13472 ms, 3 over 1 s | not run |
| tab-anr-fix-d2blfat32 | Galaxy Tab A9+ | `ccfa3c7` | D2BLFAT32 | 09:55 | not run | 2.2 GB at 3.92 MB/s; tree skipped, 571 MB free, needs 697 MB; read back 8.32 MB/s | 791, slowest 532 ms, 0 over 1 s | not run |

## Commit hashes after the merges of #161, #162 and #175

All three were rebase-merged, so `main` has new hashes. The 0.5.4 sections below (11-19 and 11-20) and `docs/VENDOR_FIXES.md` name the PR's commits. Look the PR hash up here to find it on `main`. The 0.5.4 PR head `b719a1b` is `777f5ad` on `main`.

### #175: the 0.5.4 backlog

| At the PR head | On `main` | Commit |
|---|---|---|
| `a8c012c` | `67b3c12` | fix(privacy): expose drives to other apps only through the standard DocumentsProvider columns |
| `6d8cdfb` | `3167aa6` | fix(ext4): a write that fails part-way no longer leaves blocks marked used with no owner |
| `48b2c88` | `79c4f65` | fix(crypto): wipe the native copies of master keys and passwords |
| `ffc3a41` | `33ad618` | fix(log): name the drive, not its device key, when its credentials are cleared |
| `29145bf` | `ca8138e` | fix(feedback): carry the report in the URL fragment, so nothing reaches the server before Submit |
| `f20715a` | `0990634` | chore(deps): remove the unused Argon2Kt dependency |
| `7014aff` | `82b5f9a` | fix(space): a full drive says "Not enough space"; a restore that will not fit is refused before it starts |
| `d3799c9` | `a0a092e` | fix(feedback): send the log only as the logs parameter, not inside the payload too |
| `a14bf06` | `a3d86f6` | fix(usb): a failed write in the replay after a reset is recovered, not fatal |
| `90bce9a` | `f654ea6` | feat(feedback): the log can be edited on the review screen before it is sent |
| `dcea6f5` | `e2e25a1` | feat(security): saved drive passwords open only within 30 s of the phone's lock |
| `69ac6d7` | `eb0602b` | feat(settings): Read-only mode covers plain drives; Auto mount says it needs a screen lock |
| `b7195fe` | `358b715` | fix(bench): bigwrite skips its file tree when the partition cannot hold it |
| `74990db` | `5da8eac` | docs: BitLocker support audit, with the gaps ranked |
| `5c904ec` | `5c5e1bb` | docs(site): a Guides page: VeraCrypt, LUKS and BitLocker drives, and backups with restic |
| `17e2208` | `fd16d40` | test(e2e): wait up to 30 s for the top bar's drive icon, not 5 |
| `b93f4a7` | `2a928e8` | test(e2e): the two new cases remount and keep the screen on, as they need to |
| `152c9d5` | `162399b` | build(minified): keep the app classes the instrumented test names, so the minified E2E runs again |
| `48a5413` | `efd963e` | feat(format): Format inside BitLocker, around BitLocker's own metadata |
| `a6e3f0b` | `0d35ab9` | feat(usb): say when taking a drive cut Android off mid-use |
| `c7505e7` | `1b30325` | docs: record 0.5.4 on the Galaxy Tab A9+, Drive 1 with bigwrite |
| `6fd71ec` | `f347f7e` | fix(feedback): file and folder names in the report's log are masked (#165) |
| `455c972` | `2585658` | feat(bitlocker): unlock with a .BEK key file (startup or recovery key saved to a file) |
| `59a0c02` | `b8ca06b` | test(e2e): no-space on four filesystems, and masked paths and the edited log in a real report |
| `d480411` | `93e2fc4` | fix(usb): the takeover notice now fires: list Android's volumes before the claim |
| `3d2344d` | `3655ede` | fix(fat32): a card whose FSInfo has no free count showed 0 B free (V30) |
| `1089581` | `6607e3c` | docs: record 0.5.4 on the OnePlus 7 (Drive 3, an SD card reader) and the Tab (Drive 5/1) |
| `b719a1b` | `777f5ad` | store: retake phone, 7" and 10" screenshots for 0.5.4 |

### #161: the 0.5.3 regression report, matrix runs and store screenshots

| At the PR head | On `main` | Commit |
|---|---|---|
| `b5c821e` | `60de649` | store: retake phone, 7" and 10" screenshots for 0.5.3 |
| `d83b431` | `cb222b6` | docs: v0.5.3 regression report and the 0.5.3 release matrix runs |

### #162: the 0.5.4 version bump

| At the PR head | On `main` | Commit |
|---|---|---|
| `996b031` | `765d4fe` | chore: bump to 0.5.4 (53) after the v0.5.3 tag |

---

## 2026-11-20: 0.5.4 on the Galaxy Tab A9+, Drive 5/1: no-space, backups and Eject

Benchmark build `0.5.4-bench (53) commit 3d2344d` on the Galaxy Tab A9+ (SM-X210, Android 16, SDK 36), with D5/1's four plain partitions mounted (p7 FMT_EXFAT, p8 FMT_FAT32, p9 ENC2EXFAT, p10 ENC2FAT32). These are checks, not benchmark sections, run through the debug `BackupTestReceiver` and the Files app. They cover the no-space handling of `7014aff`, the backup volume details now read in-process after the companion API was removed (`a8c012c`, #165), and the Eject (#113).

| Check | Result |
|---|---|
| Files app browses p7 and p8 through the provider | listed |
| Backup p8 `BENCH/edge` → p7 (`nospace-test2`), then check, then restore | 22 files, 3.7 MB added; repository OK, 22 data blobs read and verified; restored 22 files (67.2 MB) |
| Second restore into p7, 11.0 MB free | refused before writing: "it needs 67.2 MB, and 11.0 MB is free … Nothing was restored."; no target folder created |
| Backup p8 `BENCH/large` → p7 | refused before writing: "needs 1.2 GB, 78.8 MB free"; no repository folder created |
| Files app copy of a 30 MB file into p7 (11.0 MB free) | refused by DocumentsUI's own space check, from the free space the provider reports, without opening or creating a document; the app's "Not enough space" toast is not reached on this path (the provider path is covered by the no-space E2E, `59a0c02`) |
| Provider queried from `adb shell content query` | SecurityException, as for any app without a grant |
| Eject | the app unmounted all four; Android had them mounted 4 to 6 s later; then `sm unmount` on each before unplugging |

The test folders were deleted through the Files app afterwards (with the earlier `restic-test` folders on p8), and p7 returned to 90.9 MB free. Two old behaviours were noted for the backlog: a backup whose source folder does not exist fails as "Source drive is not mounted", and the provider sends no change notification, so an open Files window still lists deleted folders until it is reopened.

Host check: `verify_volume.sh` on p7 to p10 on the laptop afterwards: **all four CLEAN** (`fsck.exfat` and `fsck.fat`, dirty bit not set on either FAT32). p8's free clusters (163,277 × 4 KiB = 637.8 MiB) match the 637.8 MB the app showed. D5/1 has no `volume_baseline` snapshot, so no comparison was made. p1 to p6 were not mounted.

## 2026-11-20: 0.5.4 on the OnePlus 7, an SD card reader: free space (V30) and Eject

Benchmark build `0.5.4-bench (53)` on the OnePlus 7 (GM1901, Android 16, SDK 36): `d480411` for the first look, `3d2344d` from the V30 fix on. The reader is a Realtek USB3.0 CRW-SD (`0bda`, serial 201506301013) with a 29.1 GB scratch microSD card that Android formatted as FAT32. The reader opened on the first try, and the takeover notice (`d480411`) fired when the app took the card from Android.

Straight after Android's format the app showed the card as "Used 29.1 GB, Free 0 B". Android's formatter leaves FSInfo's free cluster count at 0xFFFFFFFF ("unknown"), and libaums read it as a signed -1 and multiplied it by the cluster size. The backup and restore space checks would have refused the card as full. V30 (`3d2344d`, docs/VENDOR_FIXES.md) counts free clusters from the FAT when FSInfo holds no valid count. `Fat32FreeSpaceTest` fails all three cases on the old code and passes on the new. On the device the card then showed its true free space.

| Check | Build | Result |
|---|---|---|
| Free space after Android's format | `d480411` | 0 B (the bug) |
| Free space | `3d2344d` | correct; logcat "FSInfo has no free count; counted N free clusters" |
| Read through the provider | `3d2344d` | 34.8 MB/s |
| Files app copy of 64 MB into the card | `3d2344d` | 19 s |
| Backup 64.0 MB on the card, check, restore | `3d2344d` | 1 file, 64.0 MB added; 2 snapshots, 39 data blobs verified; restored 64.0 MB; SHA-256 of the restored file matches the original |
| Eject (#113) | `3d2344d` | Android remounted the card 3.3 s after the app let go, and the Files app showed the app's writes |

Host check: `verify_volume.sh /dev/sdd1` on the laptop: **NOT CLEAN (exit 1)**, and both findings come from Android. (1) The dirty bit is set: byte 0x41 is 01, while the backup boot sector has 00. The Linux kernel sets that byte when it mounts the card, and the app never writes it. The card was in Android's hands at plug-in and after the Eject. Same pattern as the vold dirty bit on D5/1 p8 and p9. (2) "Free cluster summary uninitialized (should be 947665)": Android's format left the count unset, and V30 deliberately does not write it back. The FAT's own count (954,085 minus 6,420 is 947,665) is what the app reported. With the same unset count on its own, `fsck.vfat -n` passes in `Fat32FreeSpaceTest`, so the exit code comes from the dirty bit. fsck found nothing else: 280 files, no chain or directory errors. The owner chose to leave the card as it is.

## 2026-11-19: 0.5.4 on the OnePlus 7, Drive 3 with bigwrite

Benchmark build `0.5.4-bench (53) commit a6e3f0b` on the OnePlus 7 (GM1901, Android 16, SDK 36), `KEEP_AWAKE=1`. Sections: free, block, dir, path, seq, random, opens, write, unaligned, correct, bigwrite, fixtures, one partition per run via `sequence_runs.sh`. `Started` is the phone's clock. No USB faults were logged. The sequence could not find an Eject button at the end and left the drive mounted.

| Run | Device | Build | Partition | Started | Write verify | bigwrite | Fixtures |
|---|---|---|---|---|---|---|---|
| op7-054a-d3l2ext4 | OnePlus 7 | `a6e3f0b` | D3L2EXT4 | 19:08 | ALL PASSED | 2.2 GB at 5.48 MB/s; read back 16.08 MB/s; tree skipped, 450 MB free, needs 697 MB | ALL 20939 MATCHED |
| op7-054a-d3l1exfat | OnePlus 7 | `a6e3f0b` | D3L1EXFAT | 19:26 | ALL PASSED | 2.2 GB at 0.98 MB/s; read back 15.77 MB/s; tree skipped, 572 MB free, needs 696 MB | ALL 20929 MATCHED |
| op7-054a-d3l1ntfs | OnePlus 7 | `a6e3f0b` | D3L1NTFS | 20:44 | ALL PASSED | 2.2 GB at 2.81 MB/s; read back 19.51 MB/s; tree skipped, 606 MB free, needs 697 MB | ALL 20920 MATCHED |
| op7-054a-d3l2fat32 | OnePlus 7 | `a6e3f0b` | D3L2FAT32 | 21:05 | ALL PASSED | big file skipped, 1236 MB free, needs 2200 MB; 251 tree files verified after remount | ALL 20913 MATCHED |
| op7-054a-d3l2ntfs | OnePlus 7 | `a6e3f0b` | D3L2NTFS | 21:14 | ALL PASSED | 2.2 GB at 2.74 MB/s; read back 18.74 MB/s; tree skipped, 592 MB free, needs 697 MB | ALL 20925 MATCHED |
| op7-054a-d3l4fat32 | OnePlus 7 | `a6e3f0b` | D3L4FAT32 | 21:36 | ALL PASSED | 2.2 GB at 4.83 MB/s; read back 17.19 MB/s; tree skipped, 554 MB free, needs 697 MB | ALL 20972 MATCHED |
| op7-054a-d3l4exfat | OnePlus 7 | `a6e3f0b` | D3L4EXFAT | 21:53 | ALL PASSED | 2.2 GB at 4.74 MB/s; read back 15.99 MB/s; tree skipped, 557 MB free, needs 696 MB | ALL 20910 MATCHED |
| op7-054a-d3blntfs | OnePlus 7 | `a6e3f0b` | D3BLNTFS | 22:14 | ALL PASSED | 2.2 GB at 2.73 MB/s; read back 20.29 MB/s; tree skipped, 608 MB free, needs 697 MB | ALL 21023 MATCHED |
| op7-054a-d3ext2 | OnePlus 7 | `a6e3f0b` | D3EXT2 | 22:36 | SKIPPED (read-only) | SKIPPED (read-only) | ALL 21821 MATCHED |
| op7-054a-d3ext3 | OnePlus 7 | `a6e3f0b` | D3EXT3 | 22:42 | SKIPPED (read-only) | SKIPPED (read-only) | ALL 21883 MATCHED |

Host check, first read-back (`matrix/d3-after-x.md`): **4 of 10 NOT CLEAN**, and every fixture matched on all ten.
- `D3L2EXT4`: `e2fsck` rc=4, block bitmap differences `-(879218--879407)`: 190 blocks marked used with no owner. The OnePlus run's bigwrite verified, and its build already has `6d8cdfb` (the fix for this leak). The blocks are left from the 0.5.3 Tab run, whose big write failed part-way, and D3 was not restored in between.
- `D3L2FAT32`: an unexplained `FSCK0000.REC`, left by an earlier host `fsck.fat` repair of this image, not by the app.
- `D3EXT2`, `D3EXT3`: 1 MiB changed on partitions the app never writes. OxygenOS's vold mounts ext2/ext3 read-write when Android gets the drive back, and that changes superblock fields.

Those four were restored from their builds (`write_matrix_drive.sh --only`), D3 was read back again, and the second verify (`matrix/d3-after-054x2.md`) reports **Drive 3: ALL CLEAN**. Every checker was clean, every fixture matched, and `big.bin` on the six partitions that kept one matched the bigwrite keystream.

## 2026-11-19: 0.5.4 on the Galaxy Tab A9+, Drive 1 with bigwrite

Benchmark build `0.5.4-bench (53) commit 152c9d5` on the Galaxy Tab A9+ (SM-X210, Android 16, SDK 36). This is the first 0.5.4 drive run, made mainly to check the libaums write replay after a USB reset (`a14bf06`). On 0.5.3 this Tab had seven bigwrite runs fail on a USB error. Sections: free, block, dir, path, seq, random, opens, write, unaligned, correct, bigwrite, fixtures, one partition per run via `sequence_runs.sh` → `start_run.sh`. `Started` is the Tab's clock.

The bigwrite tree was skipped on every writable partition for lack of space (each still held the 2.2 GB `big.bin` of an earlier run, which bigwrite leaves for the host check); the big file itself was written, remounted and verified. The app logged USB faults and recovered from each: FAT32 had 6 (two write faults, recovered by rewriting the last 909 KiB and 984 KiB), exFAT 3 (two write faults, 1022 KiB rewritten), NTFS 2 reads, BitLocker exFAT 2 reads, APFS CI 1 read at block 0. None failed a section.

Host check: Drive 1 read back on the laptop afterwards (`read_matrix_drive.sh` + `verify_matrix_drive.py`, `matrix/d1-after-x.md`): **ALL CLEAN**, every partition's own checker clean (the encrypted APFS volumes are checked through their fixtures only), every fixture matched the host manifest, and `big.bin` on all six writable partitions matched the bigwrite keystream.

| Run | Device | Build | Partition | Started | Write verify | bigwrite | Fixtures |
|---|---|---|---|---|---|---|---|
| tab-054a-d1fat32 | Galaxy Tab A9+ | `152c9d5` | D1FAT32 | 07:56 | ALL PASSED | 2.2 GB at 5.45 MB/s; read back 17.84 MB/s; tree skipped, 571 MB free, needs 697 MB | ALL 20995 MATCHED |
| tab-054a-d1exfat | Galaxy Tab A9+ | `152c9d5` | D1EXFAT | 08:10 | ALL PASSED | 2.2 GB at 5.55 MB/s; read back 15.09 MB/s; tree skipped, 574 MB free, needs 696 MB | ALL 20963 MATCHED |
| tab-054a-d1ntfs | Galaxy Tab A9+ | `152c9d5` | D1NTFS | 08:27 | ALL PASSED | 2.2 GB at 2.13 MB/s; read back 18.76 MB/s; tree skipped, 608 MB free, needs 697 MB | ALL 21052 MATCHED |
| tab-054a-d1ext4 | Galaxy Tab A9+ | `152c9d5` | D1EXT4 | 08:51 | ALL PASSED | 2.2 GB at 4.16 MB/s; read back 16.98 MB/s; tree skipped, 468 MB free, needs 697 MB | ALL 20854 MATCHED |
| tab-054a-d1blntfs | Galaxy Tab A9+ | `152c9d5` | D1BLNTFS | 09:09 | ALL PASSED | 2.2 GB at 2.10 MB/s; read back 15.45 MB/s; tree skipped, 608 MB free, needs 697 MB | ALL 20905 MATCHED |
| tab-054a-d1blexfat | Galaxy Tab A9+ | `152c9d5` | D1BLEXFAT | 09:34 | ALL PASSED | 2.2 GB at 4.58 MB/s; read back 10.40 MB/s; tree skipped, 574 MB free, needs 696 MB | ALL 20898 MATCHED |
| tab-054a-d1apfsci | Galaxy Tab A9+ | `152c9d5` | D1APFSCI | 09:56 | SKIPPED (read-only) | SKIPPED (read-only) | ALL 22129 MATCHED |
| tab-054a-d1apfscs | Galaxy Tab A9+ | `152c9d5` | D1APFSCS | 10:08 | SKIPPED (read-only) | SKIPPED (read-only) | ALL 22024 MATCHED |
| tab-054a-d1apfseci | Galaxy Tab A9+ | `152c9d5` | D1APFSECI | 10:21 | SKIPPED (read-only) | SKIPPED (read-only) | ALL 21777 MATCHED |
| tab-054a-d1apfsecs | Galaxy Tab A9+ | `152c9d5` | D1APFSECS | 10:35 | SKIPPED (read-only) | SKIPPED (read-only) | ALL 21911 MATCHED |


## 2026-11-04 to 11-07: the 0.5.0 release matrix on `cae0e9e` (= `d0e5655`)

Every report below says `build: 0.4.2 (49) commit cae0e9e`. That line was checked against the round's APK
(`matrix/apk-050-cae0e9e.apk`) at the start of every drive. `cae0e9e` is #117's head and landed on
`main` as `d0e5655` with the same files. The tag commit differs from it only by versionName
(`0.4.2` → `0.5.0`, `4782c56`) and by store screenshots and records.

Procedure as in the 0.4.2 round: one partition per run via `sequence_runs.sh` → `start_run.sh`, the
full section set (`free,block,dir,path,seq,random,opens,write,unaligned,correct,bigwrite,fixtures`),
password123 / PIM 1 / AES / SHA-512 unless the partition says otherwise (Drive 5 partitions carry
their own cipher, KDF and PIM). After each phone's run, the drive went to the laptop:
`read_matrix_drive.sh` + `verify_matrix_drive.py` for Drives 1 to 4 (each partition's own checker,
every fixture against the host manifest, the chunk baseline, and big.bin and the tree against the
bigwrite keystream), or `hostcheck_d5.sh` for Drive 5 (`verify_volume.sh`, manifest hashes and
`volume_baseline.sh compare --metadata-only`).

Devices: **OnePlus 7** (GM1901, LineageOS, Android 16, SDK 36, over Tailscale), **Galaxy Tab A9+**
(SM-X210, Android 16, SDK 36), **Pixel 7 Pro** (Android 17, SDK 37, over Tailscale). Drives:
Drives 1, 3 and 4, Drive 5/1 (…EF449), Drive 2 (…2D62) until it was retired on 11-07, then its copy
Drive 2/2 (…EF451). Drive 5/2 (…EF455) was not used: its p7 to p10 were reformatted on 10-31 and
their fixture lists are stale.

| | Drive 1 | Drive 2 | Drive 3 | Drive 4 | Drive 5/1 |
|---|---|---|---|---|---|
| OnePlus 7 | 10/10 ✓ · ALL CLEAN | old stick: 10/10 ✓ · host 8/10, D2BLFAT32 big.bin lost a page (stick), stray file. Drive 2/2: 10/10 ✓ · ALL CLEAN | 10/10 ✓ · ALL CLEAN | 10/10 ✓ · ALL CLEAN | 10/10 ✓ · ALL CLEAN |
| Galaxy Tab A9+ | 10/10 ✓ · host 9/10, D1FAT32 dirty bit (vold), accepted | 10/10 ✓ · host 9/10, stray file, accepted | 10/10 ✓ · ALL CLEAN | 10/10 ✓ · ALL CLEAN | 10/10 ✓ · host 8/10, p8/p9 dirty bit (vold), accepted |
| Pixel 7 Pro | 10/10 ✓ · ALL CLEAN | **9/10, D2VCNTFS bigwrite FAILED** (stick) · host 9/10, accepted | 10/10 ✓ · ALL CLEAN | 10/10 ✓ · ALL CLEAN | 10/10 ✓ · host 8/10, p8/p9 dirty bit (vold), accepted |

Three phones with a full matrix, counting the cells the user accepted on 11-07: each one's cause is
explained below and none is app damage. "10/10 ✓" counts the ext2/ext3 and APFS partitions, where the
app is read-only and the write sections report `SKIPPED (ro)` by design, and the 2 GiB Drive 5
partitions p7 to p10, which are too small for the 2.2 GB bigwrite.

`sequence_runs.sh` did not stop or flag the Pixel's D2VCNTFS failure: its check matches `: FAILED`,
and bigwrite prints `: *** FAILED`. The rows here come from each partition's `benchmark.txt`, not
from the sequence line.

### OnePlus 7 · Drive 1 · 11-05 21:03 – 23:51

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D1FAT32 | 21:16 | 7.99 / 19.82 | ALL 20995 MATCHED | all ✓ |
| D1EXFAT | 21:31 | 8.76 / 18.15 | ALL 20963 MATCHED | all ✓ |
| D1NTFS | 21:54 | 2.91 / 26.49 | ALL 21052 MATCHED | all ✓ |
| D1EXT4 | 22:09 | 6.17 / 18.96 | ALL 20854 MATCHED | all ✓ |
| D1BLEXFAT | 22:29 | 5.72 / 12.79 | ALL 20898 MATCHED | all ✓ |
| D1BLNTFS | 22:55 | 2.70 / 17.44 | ALL 20905 MATCHED | all ✓ |
| D1APFSCI | 23:08 | — | ALL 22129 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSCS | 23:21 | — | ALL 22024 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECI | 23:36 | — | ALL 21777 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECS | 23:51 | — | ALL 21911 MATCHED | read sections ✓; writes SKIPPED (ro) |

Laptop: **ALL CLEAN** (`matrix/d1-after-op-050.md`).

### OnePlus 7 · Drive 2 (…2D62) · 11-05 05:52 – 10:13

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D2VCFAT32 | 06:13 | 6.52 / 14.31 | ALL 20958 MATCHED | all ✓ |
| D2VCEXFAT | 06:39 | 6.17 / 12.88 | ALL 20974 MATCHED | all ✓ |
| D2VCNTFS | 07:12 | 2.75 / 16.84 | ALL 20919 MATCHED | all ✓ |
| D2VCEXT4 | 07:38 | 5.61 / 13.11 | ALL 21071 MATCHED | all ✓ |
| D2L1FAT32 | 08:01 | 6.05 / 14.56 | ALL 20953 MATCHED | all ✓ |
| D2L1EXT4 | 08:26 | 5.41 / 13.12 | ALL 21024 MATCHED | all ✓ |
| D2L2EXFAT | 08:52 | 6.28 / 12.88 | ALL 20942 MATCHED | all ✓ |
| D2L4EXT4 | 09:18 | 5.19 / 13.21 | ALL 20888 MATCHED | all ✓ |
| D2L4NTFS | 09:50 | 2.78 / 16.91 | ALL 20927 MATCHED | all ✓ |
| D2BLFAT32 | 10:13 | 6.66 / 15.50 | ALL 20974 MATCHED | all ✓ |

Laptop: **2 of 10 NOT CLEAN** (`matrix/d2-after-050.md`). `D2VCEXFAT`: an unexplained file, `BENCH/file with spaces.txt`, copied there by hand on 10-30 and not by a run; the user deleted it. `D2BLFAT32`: `BENCH_BIG/big.bin` differs from the bytes the run wrote, although the phone's read after remount had matched. It is the old stick's fault described under the Pixel's Drive 2 below. The OnePlus's Drive 2 cell was run again on Drive 2/2.

### OnePlus 7 · Drive 2/2 (…EF451) · 11-07 14:22 – 18:03

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D2BLFAT32 | 14:41 | 7.04 / 21.32 | ALL 20974 MATCHED | all ✓ |
| D2VCFAT32 | 15:00 | 7.34 / 19.38 | ALL 20958 MATCHED | all ✓ |
| D2VCEXFAT | 15:21 | 7.80 / 23.87 | ALL 20974 MATCHED | all ✓ |
| D2VCNTFS | 15:50 | 2.87 / 25.80 | ALL 20919 MATCHED | all ✓ |
| D2VCEXT4 | 16:11 | 6.24 / 24.84 | ALL 21071 MATCHED | all ✓ |
| D2L1FAT32 | 16:31 | 7.16 / 19.68 | ALL 20953 MATCHED | all ✓ |
| D2L1EXT4 | 16:52 | 5.86 / 24.85 | ALL 21024 MATCHED | all ✓ |
| D2L2EXFAT | 17:12 | 7.84 / 23.17 | ALL 20942 MATCHED | all ✓ |
| D2L4EXT4 | 17:34 | 5.63 / 24.14 | ALL 20888 MATCHED | all ✓ |
| D2L4NTFS | 18:03 | 3.00 / 25.50 | ALL 20927 MATCHED | all ✓ |

Laptop: checked **ALL CLEAN** before the run (`matrix/d2copy-after-pre-op-050.md`), with no 0x55 blocks, and **ALL CLEAN** after it (`matrix/d2copy-after-op-050b.md`): checker clean on all 10, every fixture matched, big.bin and the tree intact on all 10. The D2L4NTFS logcat stream died when Tailscale dropped, so the sequence never saw that partition finish; its `benchmark.txt` was pulled from the phone by hand and the two finish lines in the sequence log were written by hand, marked as such.

### OnePlus 7 · Drive 3 · 11-04 11:11 – 15:31

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D3EXT2 | 11:17 | — | ALL 21821 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3EXT3 | 11:24 | — | ALL 21883 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3L1EXFAT | 11:52 | 6.28 / 12.84 | ALL 20929 MATCHED | all ✓ |
| D3L1NTFS | 12:26 | 2.83 / 16.66 | ALL 20920 MATCHED | all ✓ |
| D3L2FAT32 | 12:51 | 5.88 / 14.57 | ALL 20913 MATCHED | all ✓ |
| D3L2NTFS | 13:27 | 2.76 / 16.51 | ALL 20925 MATCHED | all ✓ |
| D3L2EXT4 | 13:55 | 5.36 / 13.01 | ALL 20939 MATCHED | all ✓ |
| D3L4FAT32 | 14:23 | 4.37 / 15.11 | ALL 20972 MATCHED | all ✓ |
| D3L4EXFAT | 14:57 | 4.20 / 12.84 | ALL 20910 MATCHED | all ✓ |
| D3BLNTFS | 15:31 | 2.79 / 17.36 | ALL 21023 MATCHED | all ✓ |

Laptop: **ALL CLEAN** (`matrix/d3-after-op-050.md`). Drive 3 had no laptop check before this run.

### OnePlus 7 · Drive 4 · 11-06 06:35 – 08:33

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D4L1EXT2 | 06:42 | — | ALL 21870 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L1EXT3 | 06:51 | — | ALL 21875 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L2EXT2 | 06:59 | — | ALL 21678 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L2EXT3 | 07:08 | — | ALL 21971 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L4EXT2 | 07:16 | — | ALL 21916 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L4EXT3 | 07:25 | — | ALL 21846 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4VCEXT2 | 07:33 | — | ALL 21948 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4VCEXT3 | 07:42 | — | ALL 21956 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4BLFAT32 | 08:06 | 6.13 / 14.23 | ALL 20918 MATCHED | all ✓ |
| D4BLEXFAT | 08:33 | 6.59 / 13.65 | ALL 21073 MATCHED | all ✓ |

Laptop: **ALL CLEAN** (`matrix/d4-after-op-050.md`).

### OnePlus 7 · Drive 5/1 (…EF449) · 11-04 19:32 – 23:59

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| VC_ATS_ARGON_PIM0 | 20:12 | 3.51 / 5.76 | ALL 20902 MATCHED | all ✓ |
| VC_STA_ARGON_PIM1 | 20:48 | 2.61 / 6.07 | ALL 20965 MATCHED | all ✓ |
| VC_TWO_SHA512_PIM0 | 21:25 | 2.80 / 13.85 | ALL 20962 MATCHED | all ✓ |
| VC_AT_ARGON_PIM1 | 21:49 | 4.37 / 10.43 | ALL 20950 MATCHED | all ✓ |
| VC_SA_SHA512_PIM1 | 22:16 | 3.50 / 7.13 | ALL 20027 MATCHED | all ✓ |
| VC_TS_ARGON_PIM31 | 23:42 | 3.01 / 6.79 | ALL 20984 MATCHED | all ✓ |
| FMT_EXFAT | 23:47 | — | ALL 20027 MATCHED | all ✓; bigwrite not run (2 GiB partition) |
| FMT_FAT32 | 23:51 | — | ALL 20027 MATCHED | all ✓; bigwrite not run (2 GiB partition) |
| ENC_TO_EXFAT | 23:55 | — | ALL 20027 MATCHED | all ✓; bigwrite not run (2 GiB partition) |
| ENC_TO_FAT32 | 23:59 | — | ALL 20027 MATCHED | all ✓; bigwrite not run (2 GiB partition) |

Laptop, 11-05 (`hostcheck_d5.sh`; baselines `matrix/baseline-050-EF449.p*`): every partition's checker clean, every fixture matched; the metadata diffs are the runs' own output.

### Galaxy Tab A9+ · Drive 1 · 11-04 17:15 – 20:57

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D1FAT32 | 17:31 | 5.80 / 16.53 | ALL 20995 MATCHED | all ✓ |
| D1EXFAT | 17:49 | 6.07 / 14.45 | ALL 20963 MATCHED | all ✓ |
| D1NTFS | 18:17 | 2.25 / 19.88 | ALL 21052 MATCHED | all ✓ |
| D1EXT4 | 18:37 | 4.39 / 14.47 | ALL 20854 MATCHED | all ✓ |
| D1BLEXFAT | 19:02 | 4.48 / 9.96 | ALL 20898 MATCHED | all ✓ |
| D1BLNTFS | 19:35 | 2.08 / 13.28 | ALL 20905 MATCHED | all ✓ |
| D1APFSCI | 19:53 | — | ALL 22129 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSCS | 20:11 | — | ALL 22024 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECI | 20:34 | — | ALL 21777 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECS | 20:57 | — | ALL 21911 MATCHED | read sections ✓; writes SKIPPED (ro) |

Laptop: **1 of 10 NOT CLEAN** (`matrix/d1-after-tab-050.md`): `D1FAT32`, dirty bit only (boot sector offset 65, 01/00); every fixture and the big write matched. The same vold cause as the Pixel's Drive 5 below. Accepted by the user on 11-07. The OnePlus and Pixel checks of D1 afterwards were ALL CLEAN.

Also on this build and tablet, before these runs: the folder delete check (`am instrument -e backup_flow delete_tree`). The app's test tree was deleted from D1EXT4 in 15.0 s and from D1EXFAT in 45.0 s, both with free space back exactly. Both partitions were CLEAN in this laptop check.

### Galaxy Tab A9+ · Drive 2 (…2D62) · 11-06 06:18 – 11:37

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D2BLFAT32 | 06:44 | 4.81 / 11.04 | ALL 20974 MATCHED | all ✓ |
| D2VCFAT32 | 07:12 | 4.20 / 10.41 | ALL 20958 MATCHED | all ✓ |
| D2VCEXFAT | 07:44 | 4.42 / 9.80 | ALL 20974 MATCHED | all ✓ |
| D2VCNTFS | 08:24 | 2.02 / 12.54 | ALL 20919 MATCHED | all ✓ |
| D2VCEXT4 | 08:56 | 3.90 / 10.05 | ALL 21071 MATCHED | all ✓ |
| D2L1FAT32 | 09:24 | 4.68 / 10.45 | ALL 20953 MATCHED | all ✓ |
| D2L1EXT4 | 09:56 | 3.69 / 9.84 | ALL 21024 MATCHED | all ✓ |
| D2L2EXFAT | 10:27 | 4.40 / 10.07 | ALL 20942 MATCHED | all ✓ |
| D2L4EXT4 | 10:58 | 3.71 / 10.18 | ALL 20888 MATCHED | all ✓ |
| D2L4NTFS | 11:37 | 2.04 / 12.62 | ALL 20927 MATCHED | all ✓ |

Laptop: **1 of 10 NOT CLEAN** (`matrix/d2-after-tab-050.md`): `D2VCEXFAT`, the same stray `BENCH/file with spaces.txt` as after the OnePlus run. The user deleted it. Accepted by the user on 11-07.

### Galaxy Tab A9+ · Drive 3 · 11-05 05:22 – 10:29

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D3EXT2 | 05:29 | — | ALL 21821 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3EXT3 | 05:37 | — | ALL 21883 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3L1EXFAT | 06:10 | 4.59 / 10.09 | ALL 20929 MATCHED | all ✓ |
| D3L1NTFS | 06:51 | 2.12 / 12.74 | ALL 20920 MATCHED | all ✓ |
| D3L2FAT32 | 07:22 | 4.39 / 10.95 | ALL 20913 MATCHED | all ✓ |
| D3L2NTFS | 08:04 | 2.21 / 13.27 | ALL 20925 MATCHED | all ✓ |
| D3L2EXT4 | 08:37 | 3.88 / 10.32 | ALL 20939 MATCHED | all ✓ |
| D3L4FAT32 | 09:10 | 3.48 / 10.99 | ALL 20972 MATCHED | all ✓ |
| D3L4EXFAT | 09:48 | 3.09 / 10.23 | ALL 20910 MATCHED | all ✓ |
| D3BLNTFS | 10:29 | 2.11 / 13.60 | ALL 21023 MATCHED | all ✓ |

Laptop: **ALL CLEAN** (`matrix/d3-after-050.md`).

### Galaxy Tab A9+ · Drive 4 · 11-05 18:47 – 22:43

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D4L1EXT2 | 18:56 | — | ALL 21870 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L2EXT2 | 20:51 | — | ALL 21678 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L2EXT3 | 21:01 | — | ALL 21971 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L4EXT2 | 21:11 | — | ALL 21916 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L4EXT3 | 21:22 | — | ALL 21846 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4VCEXT2 | 21:32 | — | ALL 21948 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4VCEXT3 | 21:42 | — | ALL 21956 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4BLFAT32 | 22:11 | 4.71 / 10.47 | ALL 20918 MATCHED | all ✓ |
| D4BLEXFAT | 22:43 | 4.52 / 10.40 | ALL 21073 MATCHED | all ✓ |

Laptop: **ALL CLEAN** (`matrix/d4-after-tab-050.md`).

### Galaxy Tab A9+ · Drive 5/1 (…EF449) · 11-06 18:40 – 00:04

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| VC_ATS_ARGON_PIM0 | 19:27 | 2.88 / 4.72 | ALL 20902 MATCHED | all ✓ |
| VC_STA_ARGON_PIM1 | 20:10 | 2.13 / 5.35 | ALL 20965 MATCHED | all ✓ |
| VC_TWO_SHA512_PIM0 | 20:58 | 2.05 / 11.09 | ALL 20962 MATCHED | all ✓ |
| VC_AT_ARGON_PIM1 | 21:30 | 3.46 / 7.92 | ALL 20950 MATCHED | all ✓ |
| VC_SA_SHA512_PIM1 | 22:03 | 3.01 / 5.42 | ALL 20027 MATCHED | all ✓ |
| VC_TS_ARGON_PIM31 | 23:43 | 2.36 / 6.09 | ALL 20984 MATCHED | all ✓ |
| FMT_EXFAT | 23:49 | — | ALL 20027 MATCHED | all ✓; bigwrite not run (2 GiB partition) |
| FMT_FAT32 | 23:55 | — | ALL 20027 MATCHED | all ✓; bigwrite not run (2 GiB partition) |
| ENC_TO_EXFAT | 23:59 | — | ALL 20027 MATCHED | all ✓; bigwrite not run (2 GiB partition) |
| ENC_TO_FAT32 | 00:04 | — | ALL 20027 MATCHED | all ✓; bigwrite not run (2 GiB partition) |

Laptop (`matrix/hostcheck-050-tab-EF449.log`): p1 to p7 and p10 checker clean and every fixture matched. **p8 and p9 (plain FAT32) NOT CLEAN: dirty bit only**, the vold cause above. Accepted by the user on 11-07.

### Pixel 7 Pro · Drive 1 · 11-07 13:09 – 15:27

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D1FAT32 | 13:20 | 8.13 / 36.15 | ALL 20995 MATCHED | all ✓ |
| D1EXFAT | 13:31 | 9.31 / 36.72 | ALL 20963 MATCHED | all ✓ |
| D1NTFS | 13:53 | 2.92 / 34.10 | ALL 21052 MATCHED | all ✓ |
| D1EXT4 | 14:06 | 6.19 / 40.78 | ALL 20854 MATCHED | all ✓ |
| D1BLEXFAT | 14:21 | 6.54 / 27.52 | ALL 20898 MATCHED | all ✓ |
| D1BLNTFS | 14:45 | 2.66 / 25.74 | ALL 20905 MATCHED | all ✓ |
| D1APFSCI | 14:55 | — | ALL 22129 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSCS | 15:06 | — | ALL 22024 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECI | 15:16 | — | ALL 21777 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECS | 15:27 | — | ALL 21911 MATCHED | read sections ✓; writes SKIPPED (ro) |

Laptop: **ALL CLEAN** (`matrix/d1-after-px-050a.md`).

### Pixel 7 Pro · Drive 2 (…2D62) · 11-07 06:01 – 09:31

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D2BLFAT32 | 06:18 | 5.93 / 29.63 | ALL 20974 MATCHED | all ✓ |
| D2VCFAT32 | 06:36 | 6.50 / 28.69 | ALL 20958 MATCHED | all ✓ |
| D2VCEXFAT | 06:56 | 7.17 / 26.19 | ALL 20974 MATCHED | all ✓ |
| D2VCNTFS | 07:24 | 2.67 / - | ALL 20919 MATCHED | **bigwrite FAILED**: big.bin DIFFERS at byte 341196800 after remount; tree 244/244 OK |
| D2VCEXT4 | 07:44 | 5.47 / 28.54 | ALL 21071 MATCHED | all ✓ |
| D2L1FAT32 | 08:02 | 7.36 / 28.38 | ALL 20953 MATCHED | all ✓ |
| D2L1EXT4 | 08:22 | 5.30 / 28.58 | ALL 21024 MATCHED | all ✓ |
| D2L2EXFAT | 08:42 | 7.38 / 25.89 | ALL 20942 MATCHED | all ✓ |
| D2L4EXT4 | 09:02 | 5.09 / 27.28 | ALL 20888 MATCHED | all ✓ |
| D2L4NTFS | 09:31 | 2.73 / 26.36 | ALL 20927 MATCHED | all ✓ |

Laptop: **1 of 10 NOT CLEAN** (`matrix/d2-after-px-050.md`): `D2VCNTFS` big.bin, as the phone found. fsck was clean, every fixture matched and the tree matched, and no USB errors were logged. The difference is one 16 KiB run at file offset 0x14564000 (raw 0x12c9d8000) whose encrypted bytes are all 0x55, with correct sectors either side. The expected plaintext is nowhere else on the volume, its ciphertext is nowhere else on the raw partition, no XTS tweak within ±65,536 sectors decrypts the stored bytes to it, and no app code writes a 0x55 fill. A scan of all 10 partitions found this block only. Notes: `matrix/d2vcntfs-px-050-bigbin.md`.

Diagnosis: a faulty stick (…2D62). It lost a page twice, on two phones, two containers and two filesystems, and no other stick has shown it; this is not proven by a surface test. The stick was retired on 11-07 and Drive 2/2 (…EF451) took its place. Drive 2/2's clean OnePlus run on the same build supports the diagnosis. The user accepted this cell on 11-07.

### Pixel 7 Pro · Drive 2/2 (…EF451) · 11-07 21:05 – 21:40, after the tag

APK from `cae0e9e`. Two of ten partitions: the laptop shut down at about 21:31 and the sequence died with it. `D2VCFAT32` finished on the phone and its report came from the phone's archive. The other 8 never ran, so this does not count as a full drive.

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D2BLFAT32 | 21:23 | 6.01 / 27.04 | ALL 20974 MATCHED | all ✓ |
| D2VCFAT32 | 21:40 | 6.92 / 26.14 | ALL 20958 MATCHED | all ✓ |

Laptop: **ALL CLEAN** on all ten partitions (`matrix/d2copy-after-px-050c.md`).

### Pixel 7 Pro · Drive 3 · 11-06 18:03 – 21:43

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D3EXT2 | 18:06 | — | ALL 21821 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3EXT3 | 18:11 | — | ALL 21883 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3L1EXFAT | 18:33 | 7.40 / 26.93 | ALL 20929 MATCHED | all ✓ |
| D3L1NTFS | 19:04 | 2.71 / 26.59 | ALL 20920 MATCHED | all ✓ |
| D3L2FAT32 | 19:24 | 6.77 / 28.48 | ALL 20913 MATCHED | all ✓ |
| D3L2NTFS | 19:57 | 2.68 / 26.28 | ALL 20925 MATCHED | all ✓ |
| D3L2EXT4 | 20:20 | 5.19 / 26.34 | ALL 20939 MATCHED | all ✓ |
| D3L4FAT32 | 20:43 | 4.50 / 28.77 | ALL 20972 MATCHED | all ✓ |
| D3L4EXFAT | 21:12 | 4.36 / 27.05 | ALL 20910 MATCHED | all ✓ |
| D3BLNTFS | 21:43 | 2.71 / 27.06 | ALL 21023 MATCHED | all ✓ |

Laptop: **ALL CLEAN** (`matrix/d3-after-px-050.md`).

### Pixel 7 Pro · Drive 4 · 11-07 15:54 – 17:22

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D4VCEXT2 | 15:59 | — | ALL 21948 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4VCEXT3 | 16:04 | — | ALL 21956 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L1EXT2 | 16:10 | — | ALL 21870 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L1EXT3 | 16:15 | — | ALL 21875 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L2EXT2 | 16:21 | — | ALL 21678 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L2EXT3 | 16:26 | — | ALL 21971 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L4EXT2 | 16:32 | — | ALL 21916 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L4EXT3 | 16:37 | — | ALL 21846 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4BLFAT32 | 16:59 | 6.20 / 25.46 | ALL 20918 MATCHED | all ✓ |
| D4BLEXFAT | 17:22 | 6.90 / 24.73 | ALL 21073 MATCHED | all ✓ |

Laptop: **ALL CLEAN** (`matrix/d4-after-px-050a.md`).

### Pixel 7 Pro · Drive 5/1 (…EF449) · 11-06 10:03 – 14:24

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| VC_ATS_ARGON_PIM0 | 10:42 | 4.21 / 5.63 | ALL 20902 MATCHED | all ✓ |
| VC_STA_ARGON_PIM1 | 11:16 | 2.82 / 6.61 | ALL 20965 MATCHED | all ✓ |
| VC_TWO_SHA512_PIM0 | 11:52 | 2.50 / 21.84 | ALL 20962 MATCHED | all ✓ |
| VC_AT_ARGON_PIM1 | 12:11 | 5.17 / 17.27 | ALL 20950 MATCHED | all ✓ |
| VC_SA_SHA512_PIM1 | 12:35 | 4.27 / 8.81 | ALL 20027 MATCHED | all ✓ |
| VC_TS_ARGON_PIM31 | 14:09 | 3.26 / 7.43 | ALL 20984 MATCHED | all ✓ |
| FMT_EXFAT | 14:13 | — | ALL 20027 MATCHED | all ✓; bigwrite not run (2 GiB partition) |
| FMT_FAT32 | 14:18 | — | ALL 20027 MATCHED | all ✓; bigwrite not run (2 GiB partition) |
| ENC_TO_EXFAT | 14:21 | — | ALL 20027 MATCHED | all ✓; bigwrite not run (2 GiB partition) |
| ENC_TO_FAT32 | 14:24 | — | ALL 20027 MATCHED | all ✓; bigwrite not run (2 GiB partition) |

Laptop (`matrix/hostcheck-050-px-EF449.log`): p1 to p7 and p10 checker clean and every fixture matched. p6's manifest step first failed to mount, a transient; the rerun was clean (`matrix/hostcheck-050-px-EF449-p6redo.log`, rebuilt from the session transcript and labelled so). **p8 and p9 (plain FAT32) NOT CLEAN: dirty bit only**, every fixture matched. Cause, proven on the tablet on 11-07 with the app disabled: Android's vold mounts every plain FAT32 and exFAT partition at plug-in, the kernel's vfat driver sets boot-sector byte 0x41, and unplugging with those volumes mounted leaves it set. The reserved-area diff is byte 66 plus the FSInfo bytes from 1001, the same shape as in that test. Accepted by the user on 11-07.

### Commit hashes after the merge of #117

Rebase-merged, so the run log and the matrix above name the PR's commits, and `cae0e9e` is `d0e5655` on `main`.

| At the PR head | On `main` | Commit |
|---|---|---|
| `636b521` | `6a564c4` | fix(ext4): deleting a folder deletes its contents, and is safe on links |
| `bbd90b6` | `c85fa6a` | fix(main): the end of one note no longer wipes the next |
| `5e779ae` | `800d5f9` | test(e2e): delete a folder with files in it; a warning as a note ends |
| `8acf33b` | `afb32d4` | fix(exfat): deleting a folder deletes its contents |
| `a186428` | `7dbbbea` | test(device): delete a folder on a real ext4 and exFAT partition |
| `22871e1` | `25f11b2` | docs: record the folder delete run on D5/2; hash table for #116 |
| `e8f9086` | `89c0750` | fix(provider): a delete waits for writers there to finish closing |
| `cae0e9e` | `d0e5655` | chore: remove test screenshots committed by mistake |

### Commit hashes after the merge of #123

Rebase-merged; `v0.5.0` is tagged on `45ea068`.

| At the PR head | On `main` | Commit |
|---|---|---|
| `4782c56` | `1e6d16c` | chore: name the unreleased build 0.5.0 |
| `bf6b988` | `5ec6dfc` | store: 0.5.0 tablet screenshots, 7" and 10", from a Galaxy Tab A9+ |
| `b3b1345` | `8f26d99` | docs: v0.5.0 regression report and the release matrix on cae0e9e |
| `42b6517` | `45ea068` | store: 0.5.0 phone screenshots, all six, from a Pixel 7 Pro |

### Commit hashes after the merges of #124, #125 and #127

Rebase-merged. #127 replaced #126, the same commit rebased after #125 merged. Its E2E ran on `510e785`, which has the same tree as `0a32a00`.

| At the PR head | On `main` | PR | Commit |
|---|---|---|---|
| `580f39c` | `ab5bcfd` | #124 | chore: bump to 0.5.1 (50) after the v0.5.0 tag; hash table for #123 |
| `e1528af` | `8e82a40` | #125 | feat(veracrypt): hidden volumes, with hidden volume protection (#119) |
| `510e785`, `0a32a00` | `996f926` | #127 | feat(settings): Disable backups hides the backup UI |

### Commit hashes after the merges of #128, #129 and #130

Rebase-merged. The E2E reports for #129 and #130 name the commits in the first column.

| At the PR head | On `main` | PR | Commit |
|---|---|---|---|
| `97719a3` | `8e82c9b` | #128 | docs: hash table for #124, #125 and #127; the Pixel run on Drive 2/2 |
| `1d20dbe` | `28dc7e2` | #129 | feat(ui): one slider on every screen, and a centred form in landscape |
| `9d62fcf` | `f5cb834` | #130 | feat(settings): with backups disabled, Back up asks to enable them first |
| `4ee2cb5` | `5e2c176` | #130 | feat(veracrypt): hidden and protected mounts are never auto mounted |

### Commit hashes after the merge of #134

Rebase-merged. The E2E report and hardware results in #134 name the commits in the first column.

| At the PR head | On `main` | PR | Commit |
|---|---|---|---|
| `4b5d2a7` | `18cdf9c` | #134 | fix(luks): Argon2 runs a LUKS2 key slot's lanes on threads again |
| `27a958e` | `10da2b4` | #134 | feat(usb): Eject, and a USB access setting (#113) |

### Commit hashes after the merges of #135 and #136

Rebase-merged; neither PR changed app code, tests or test data.

| At the PR head | On `main` | PR | Commit |
|---|---|---|---|
| `1179bd4` | `7ef3189` | #135 | docs(agents): record every unlock time and fail a run on a 5% median regression |
| `135dd16` | `da10008` | #135 | docs: hash table for #134; the D1 and D2/2 runs on 0.5.1 |
| `1fe6aee` | `61d138d` | #136 | store: retake phone, 7" and 10" screenshots for 0.5.1 |

### Commit hashes after the merge of #141

Rebase-merged. The E2E report in #141 names its head `15ad245`, which is `4591c24` on `main`; the hardware results there and the 0.5.2 benchmark builds name the commits in the first column. `1bd7c9e`, the benchmark build in #141's hardware results, was not merged; it held the same code as `ca189ca`.

| At the PR head | On `main` | PR | Commit |
|---|---|---|---|
| `ab19614` | `3184b72` | #141 | fix(veracrypt): a mount request tries every standard header before any hidden one |
| `0150e75` | `adfcd03` | #141 | fix(veracrypt): no hidden pass on a partition the request did not try |
| `e292c74` | `8384794` | #141 | perf(argon2): a NEON fill_block for arm64, about 1.3x faster |
| `ca189ca` | `a51a5cb` | #141 | build: a benchmark build type, separate from debug and release |
| `6bafe43` | `fc491fb` | #141 | fix(usb): Unmount waits for a transfer to finish, as Eject does |
| `0d7770f` | `4a0aa1b` | #141 | feat(settings): the Donate dialog shows Ko-fi's button instead of a bare URL |
| `96f7dd4` | `c4c9a51` | #141 | feat(settings): the Donate dialog links to the site's Support section |
| `dd9e3b5` | `558171f` | #141 | feat(settings): "See more options here" in the Donate dialog; Support stands out at #support |
| `dcbbb4a` | `7e6b9f2` | #141 | test(e2e): Unmount while a copy is writing to the partition |
| `e45e275` | `79f0532` | #141 | test(e2e): Report issue reaches GitHub with what was typed |
| `889f27e` | `95ed373` | #141 | changelog: 0.5.2 (51), faster Argon2 unlocks and the Donate dialog |
| `3957a36` | `3df414e` | #141 | test(e2e): wait for Unmount's busy dialog and for the slider before looking for Scan |
| `a618742` | `6bd9fb0` | #141 | feat(ui): a one-time hint at the Drives icon; the mounted notification opens the slider |
| `b3c3b5d` | `5fc36d3` | #141 | feat(ui): the Drives hint also shows when the app opens with drives mounted |
| `f958ec9` | `3131e50` | #141 | feat(ui): the Drives hint on opening the app waits 10 s |
| `d0dc4b5` | `afa54a4` | #141 | feat(ui): the Drives hint on opening the app waits 6 s, not 10 |
| `ec6eb9f` | `5b46282` | #141 | feat(ui): "Don't show again" on the Drives hint |
| `27523c9` | `d7e3810` | #141 | feat(ui): "Don't show again" shows its tick before the hint goes |
| `8aed75c` | `adad43e` | #141 | test(e2e): look for the Don't show again tick once, partway through its 0.7 s |
| `4ad628a` | `2d00a77` | #141 | test(e2e): look for the Don't show again tick without UiAutomator's idle wait |
| `15ad245` | `4591c24` | #141 | fix(ui): Settings dialogs expose their test tags to UiAutomator |

### Commit hashes after the merges of #145, #148 and #151

Rebase-merged. #151's E2E reports name `01ef842` (full run) and `65c5a56` (the rerun on its head, `6c90486` on `main`), and the Pixel 7 Pro run below names `35b57d6`.

| At the PR head | On `main` | PR | Commit |
|---|---|---|---|
| `c757705` | `c234521` | #145 | docs: v0.5.2 regression report; the 0.5.2 runs on the OnePlus 7, Pixel 7 Pro and Redmi 4 |
| `e4bebe6` | `2ddc5d8` | #145 | docs: #147 in the v0.5.2 report; its Pixel 7 Pro check; hashes for #147 |
| `0e33d27` | `468f96e` | #148 | chore: bump to 0.5.3 (52) after the v0.5.2 tag |
| `ade7052` | `681fa32` | #151 | fix(cache): copy a cache hit under the lock, so an eviction cannot zero it |
| `6ad94b9` | `367fd68` | #151 | fix(provider): resolve, truncate and register an open under the drive lock |
| `51ab4e2` | `a459626` | #151 | fix(fat32): zero what a grow exposes, and refuse files past 4 GiB (V27, V28) |
| `6e9d030` | `f901ac5` | #151 | fix(fat32): a looping cluster chain ends instead of exhausting memory (V29) |
| `d2f0e31` | `585d85f` | #151 | fix(exfat): a failed metadata flush reports an error instead of success (E4) |
| `0cfe692` | `006d1b0` | #151 | fix(provider): a file left open across Format or Encrypt cannot write to the new volume |
| `08b2f4b` | `7d00990` | #151 | fix(veracrypt): a hidden volume gets its own drive id, apart from its outer volume |
| `5056084` | `d9ab708` | #151 | fix(backup): keep rules never delete the last complete or the restoring snapshot |
| `021fef0` | `322b085` | #151 | fix(restore): write to a hidden file first, never delete what is in the way, honour Cancel |
| `aa491aa` | `86aeaf5` | #151 | fix(backup): a plain copy's manifest never replaces a copied file; Verify reports what was not copied |
| `bbb1ef0` | `484331d` | #151 | fix(gpt): check the header's counts before they size a read, and skip entries off the drive |
| `97c9b98` | `024bcad` | #151 | fix(luks): derive an Argon2i keyslot's key with Argon2i, not Argon2id |
| `6fc707e` | `134540d` | #151 | testdata: a two-volume APFS container for the multi-volume fix |
| `498307c` | `c2e8f56` | #151 | fix(apfs): every volume of an APFS container can be opened, not just the first |
| `351a620` | `6f7d5e7` | #151 | changelog: 0.5.3 (52), the review's data-integrity fixes |
| `d434418` | `38ac45a` | #151 | fix(luks): refuse LUKS2 layouts the app cannot open safely; check digests, bounds and both header copies |
| `31d4f08` | `7ba1d7c` | #151 | fix(veracrypt): refuse headers the app cannot use; keyfiles fail closed; the PIM is not logged and is range-checked |
| `9f96177` | `125a258` | #151 | feat(veracrypt): "Use backup header" opens a volume whose main header is damaged |
| `7113b79` | `e408130` | #151 | fix(luks): wipe AF and digest material after use; docs: exact VeraCrypt and LUKS capabilities |
| `50e1117` | `ccfdeaf` | #151 | changelog: 0.5.3, the backup header and the stricter VeraCrypt/LUKS2 checks |
| `8e1be11` | `ce14c25` | #151 | fix(veracrypt): a mount request tries the hidden header of every partition still locked |
| `abfb164` | `1af53cc` | #151 | fix(bench): the debug and benchmark receivers accept broadcasts from adb only |
| `d606dbd` | `8ade268` | #151 | fix(usb): a pending Unmount or Eject, and an unmount's teardown, outlive the activity |
| `4c82d73` | `6f2f984` | #151 | fix(usb): a waiting Unmount or Eject acts only after 5 s of continuous quiet |
| `35b57d6` | `c00fe8e` | #151 | test(e2e): the Report issue cleanup fails closed, and Chrome is put back |
| `01ef842` | `bfd1057` | #151 | test(ext4): the journal-replay test deletes its 128 MiB images |
| `65c5a56` | `6c90486` | #151 | test(e2e): findScrolling takes only a node that is on screen |

## 2026-11-12 to 11-16: the 0.5.3 release matrix on `20b582c`

Benchmark build `0.5.3-bench (52) commit 20b582c` (release-optimised and minified, package `app.fayaz.otgmaster.bench`) on every row except the two `px-053a` D1 rows above (`35b57d6`) and the `tab-042ab` comparison (0.4.2, below). Sections: free, block, dir, path, seq, random, opens, write, unaligned, correct, bigwrite (2.2 GB file and a tree), fixtures; D5 p7 to p10 without bigwrite after the first attempts (see the report). One partition per run via `sequence_runs.sh` → `start_run.sh`; a sequence stops at the first failed section, so each failure below ends its sequence and the partition was rerun in a later one. Every drive was read back on the laptop after its runs (`read_matrix_drive.sh` + `verify_matrix_drive.py`, `hostcheck_d5.sh` for Drive 5). Report: [`test-reports/v0.5.3.md`](test-reports/v0.5.3.md). The owner waived the fourth device for this tag.

Devices: Pixel 7 Pro (Android 17, SDK 37), OnePlus 7 (GM1901, LineageOS, Android 16, SDK 36), Galaxy Tab A9+ (SM-X210, Android 16, SDK 36). `Started` is the device's clock. Read-only partitions (APFS, ext2, ext3) skip the write sections by design.

| Run | Device | Build | Partition | Started | Write verify | bigwrite | Fixtures |
|---|---|---|---|---|---|---|---|
| px-053a-d1fat32 | Pixel 7 Pro | `35b57d6` | D1FAT32 | 21:38 | ALL PASSED | 2.2 GB at 8.06 MB/s; read back 36.35 MB/s; tree 240 ✓ | ALL 20995 MATCHED |
| px-053a-d1exfat | Pixel 7 Pro | `35b57d6` | D1EXFAT | 21:48 | ALL PASSED | 2.2 GB at 9.57 MB/s; read back 40.92 MB/s; tree 250 ✓ | ALL 20963 MATCHED |
| px-053b-d1fat32 | Pixel 7 Pro | `20b582c` | D1FAT32 | 12:07 | ALL PASSED | 2.2 GB at 8.54 MB/s; read back 37.01 MB/s; tree 240 ✓ | ALL 20995 MATCHED |
| px-053b-d1exfat | Pixel 7 Pro | `20b582c` | D1EXFAT | 12:18 | ALL PASSED | 2.2 GB at 8.91 MB/s; read back 41.72 MB/s; tree 250 ✓ | ALL 20963 MATCHED |
| px-053b-d1ntfs | Pixel 7 Pro | `20b582c` | D1NTFS | 12:30 | ALL PASSED | 2.2 GB at 2.79 MB/s; read back 33.62 MB/s; tree 244 ✓ | ALL 21052 MATCHED |
| px-053b-d1ext4 | Pixel 7 Pro | `20b582c` | D1EXT4 | 12:52 | ALL PASSED | 2.2 GB at 5.75 MB/s; read back 40.63 MB/s; tree 244 ✓ | ALL 20854 MATCHED |
| px-053b-d1blexfat | Pixel 7 Pro | `20b582c` | D1BLEXFAT | 13:06 | ALL PASSED | 2.2 GB at 7.11 MB/s; read back 35.97 MB/s; tree 248 ✓ | ALL 20898 MATCHED |
| px-053b-d1blntfs | Pixel 7 Pro | `20b582c` | D1BLNTFS | 13:19 | ALL PASSED | 2.2 GB at 2.68 MB/s; read back 29.06 MB/s; tree 246 ✓ | ALL 20905 MATCHED |
| px-053b-d1apfsci | Pixel 7 Pro | `20b582c` | D1APFSCI | 13:43 | SKIPPED — read-only: OTG Master reads AP | 2.2 GB at ; read back ; SKIPPED — read-only: OTG Master reads APFS but cannot write  | ALL 22129 MATCHED |
| px-053b-d1apfscs | Pixel 7 Pro | `20b582c` | D1APFSCS | 13:54 | SKIPPED — read-only: OTG Master reads AP | 2.2 GB at ; read back ; SKIPPED — read-only: OTG Master reads APFS but cannot write  | ALL 22024 MATCHED |
| px-053b-d1apfseci | Pixel 7 Pro | `20b582c` | D1APFSECI | 14:03 | SKIPPED — read-only: OTG Master reads AP | 2.2 GB at ; read back ; SKIPPED — read-only: OTG Master reads APFS but cannot write  | ALL 21777 MATCHED |
| px-053b-d1apfsecs | Pixel 7 Pro | `20b582c` | D1APFSECS | 14:13 | SKIPPED — read-only: OTG Master reads AP | 2.2 GB at ; read back ; SKIPPED — read-only: OTG Master reads APFS but cannot write  | ALL 21911 MATCHED |
| px-053a-d4vcext2 | Pixel 7 Pro | `20b582c` | D4VCEXT2 | 18:11 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21948 MATCHED |
| px-053a-d4vcext3 | Pixel 7 Pro | `20b582c` | D4VCEXT3 | 18:15 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21956 MATCHED |
| px-053a-d4l1ext2 | Pixel 7 Pro | `20b582c` | D4L1EXT2 | 18:20 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21870 MATCHED |
| px-053a-d4l1ext3 | Pixel 7 Pro | `20b582c` | D4L1EXT3 | 18:24 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21875 MATCHED |
| px-053a-d4l2ext2 | Pixel 7 Pro | `20b582c` | D4L2EXT2 | 18:29 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21678 MATCHED |
| px-053a-d4l2ext3 | Pixel 7 Pro | `20b582c` | D4L2EXT3 | 18:33 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21971 MATCHED |
| px-053a-d4l4ext2 | Pixel 7 Pro | `20b582c` | D4L4EXT2 | 18:38 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21916 MATCHED |
| px-053a-d4l4ext3 | Pixel 7 Pro | `20b582c` | D4L4EXT3 | 18:43 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21846 MATCHED |
| px-053a-d4blfat32 | Pixel 7 Pro | `20b582c` | D4BLFAT32 | 18:47 | ALL PASSED | 2.2 GB at 6.70 MB/s; read back 29.54 MB/s; tree 249 ✓ | ALL 20918 MATCHED |
| px-053a-d4blexfat | Pixel 7 Pro | `20b582c` | D4BLEXFAT | 19:00 | ALL PASSED | 2.2 GB at 7.39 MB/s; read back 30.30 MB/s; tree 252 ✓ | ALL 21073 MATCHED |
| px-053a-d2blfat32 | Pixel 7 Pro | `20b582c` | D2BLFAT32 | 21:29 | ALL PASSED | 2.2 GB at 6.29 MB/s; read back 31.10 MB/s; tree 246 ✓ | ALL 20974 MATCHED |
| px-053a-d2vcfat32 | Pixel 7 Pro | `20b582c` | D2VCFAT32 | 21:43 | ALL PASSED | 2.2 GB at 6.54 MB/s; read back 31.90 MB/s; tree 245 ✓ | ALL 20958 MATCHED |
| px-053a-d2vcexfat | Pixel 7 Pro | `20b582c` | D2VCEXFAT | 21:56 | ALL PASSED | 2.2 GB at 7.16 MB/s; read back 31.59 MB/s; tree 248 ✓ | ALL 20974 MATCHED |
| px-053a-d2vcntfs | Pixel 7 Pro | `20b582c` | D2VCNTFS | 22:10 | ALL PASSED | 2.2 GB at 2.84 MB/s; read back 30.10 MB/s; tree 244 ✓ | ALL 20919 MATCHED |
| px-053a-d2vcext4 | Pixel 7 Pro | `20b582c` | D2VCEXT4 | 22:34 | ALL PASSED | 2.2 GB at 5.41 MB/s; read back 31.86 MB/s; tree 247 ✓ | ALL 21071 MATCHED |
| px-053a-d2l1fat32 | Pixel 7 Pro | `20b582c` | D2L1FAT32 | 22:49 | ALL PASSED | 2.2 GB at 6.97 MB/s; read back 32.55 MB/s; tree 250 ✓ | ALL 20953 MATCHED |
| px-053a-d2l1ext4 | Pixel 7 Pro | `20b582c` | D2L1EXT4 | 23:01 | ALL PASSED | 2.2 GB at 5.27 MB/s; read back 34.27 MB/s; tree 247 ✓ | ALL 21024 MATCHED |
| px-053a-d2l2exfat | Pixel 7 Pro | `20b582c` | D2L2EXFAT | 23:16 | ALL PASSED | 2.2 GB at 7.26 MB/s; read back 30.64 MB/s; tree 248 ✓ | ALL 20942 MATCHED |
| px-053a-d2l4ext4 | Pixel 7 Pro | `20b582c` | D2L4EXT4 | 23:31 | ALL PASSED | 2.2 GB at 5.23 MB/s; read back 29.07 MB/s; tree 247 ✓ | ALL 20888 MATCHED |
| px-053a-d2l4ntfs | Pixel 7 Pro | `20b582c` | D2L4NTFS | 23:46 | ALL PASSED | 2.2 GB at 2.65 MB/s; read back 28.37 MB/s; tree 245 ✓ | ALL 20927 MATCHED |
| px-053a-d3ext2 | Pixel 7 Pro | `20b582c` | D3EXT2 | 05:14 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21821 MATCHED |
| px-053a-d3ext3 | Pixel 7 Pro | `20b582c` | D3EXT3 | 05:18 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21883 MATCHED |
| px-053a-d3l1exfat | Pixel 7 Pro | `20b582c` | D3L1EXFAT | 05:22 | ALL PASSED | 2.2 GB at 7.20 MB/s; read back 31.27 MB/s; tree 250 ✓ | ALL 20929 MATCHED |
| px-053a-d3l1ntfs | Pixel 7 Pro | `20b582c` | D3L1NTFS | 05:38 | ALL PASSED | 2.2 GB at 2.68 MB/s; read back 27.84 MB/s; tree 247 ✓ | ALL 20920 MATCHED |
| px-053a-d3l2fat32 | Pixel 7 Pro | `20b582c` | D3L2FAT32 | 06:02 | ALL PASSED | 2.2 GB at 6.81 MB/s; read back 32.77 MB/s; tree 251 ✓ | ALL 20913 MATCHED |
| px-053a-d3l2ntfs | Pixel 7 Pro | `20b582c` | D3L2NTFS | 06:16 | ALL PASSED | 2.2 GB at 2.56 MB/s; read back 26.41 MB/s; tree 247 ✓ | ALL 20925 MATCHED |
| px-053a-d3l2ext4 | Pixel 7 Pro | `20b582c` | D3L2EXT4 | 06:42 | ALL PASSED | 2.2 GB at 5.10 MB/s; read back 31.12 MB/s; tree 250 ✓ | ALL 20939 MATCHED |
| px-053a-d3l4fat32 | Pixel 7 Pro | `20b582c` | D3L4FAT32 | 06:58 | ALL PASSED | 2.2 GB at 4.63 MB/s; read back 31.66 MB/s; tree 250 ✓ | ALL 20972 MATCHED |
| px-053a-d3l4exfat | Pixel 7 Pro | `20b582c` | D3L4EXFAT | 07:14 | ALL PASSED | 2.2 GB at 4.48 MB/s; read back 29.93 MB/s; tree 246 ✓ | ALL 20910 MATCHED |
| px-053a-d3blntfs | Pixel 7 Pro | `20b582c` | D3BLNTFS | 07:34 | ALL PASSED | 2.2 GB at 2.71 MB/s; read back 27.74 MB/s; tree 245 ✓ | ALL 21023 MATCHED |
| px-053b-vc_ats_argon_pim0 | Pixel 7 Pro | `20b582c` | VC_ATS_ARGON_PIM0 | 09:43 | ALL PASSED | 2.2 GB at 6.32 MB/s; read back 24.95 MB/s; tree 251 ✓ | ALL 20902 MATCHED |
| px-053b-vc_sta_argon_pim1 | Pixel 7 Pro | `20b582c` | VC_STA_ARGON_PIM1 | 09:59 | ALL PASSED | 2.2 GB at 6.55 MB/s; read back 25.89 MB/s; tree 245 ✓ | ALL 20965 MATCHED |
| px-053b-vc_two_sha512_pim0 | Pixel 7 Pro | `20b582c` | VC_TWO_SHA512_PIM0 | 10:13 | ALL PASSED | 2.2 GB at 2.83 MB/s; read back 25.93 MB/s; tree 251 ✓ | ALL 20962 MATCHED |
| px-053b-vc_at_argon_pim1 | Pixel 7 Pro | `20b582c` | VC_AT_ARGON_PIM1 | 10:46 | ALL PASSED | 2.2 GB at 6.27 MB/s; read back 29.10 MB/s; tree 245 ✓ | ALL 20950 MATCHED |
| px-053b-vc_sa_sha512_pim1 | Pixel 7 Pro | `20b582c` | VC_SA_SHA512_PIM1 | 11:02 | ALL PASSED | 2.2 GB at 4.86 MB/s; read back 29.12 MB/s; tree 251 ✓ | ALL 20027 MATCHED |
| px-053b-vc_ts_argon_pim31 | Pixel 7 Pro | `20b582c` | VC_TS_ARGON_PIM31 | 11:17 | ALL PASSED | 2.2 GB at 7.58 MB/s; read back 27.69 MB/s; tree 245 ✓ | ALL 20984 MATCHED |
| px-053b-fmt_exfat | Pixel 7 Pro | `20b582c` | FMT_EXFAT | 11:38 | ALL PASSED | **FAILED** java.io.IOException: exFAT write failed at offset 0 (0 of 2012930 bytes written): -28 | ALL 20027 MATCHED |
| px-053c-fmt_exfat | Pixel 7 Pro | `20b582c` | FMT_EXFAT | 16:00 | **FAILED** exFAT write failed at offset 786432 (0 of 65536 bytes written): -28 (ENOSPC) | not reached | ALL 20027 MATCHED |
| px-053d-fmt_exfat | Pixel 7 Pro | `20b582c` | FMT_EXFAT | 16:17 | ALL PASSED | not run | ALL 20027 MATCHED |
| px-053d-fmt_fat32 | Pixel 7 Pro | `20b582c` | FMT_FAT32 | 16:22 | ALL PASSED | not run | ALL 20027 MATCHED |
| px-053d-enc_to_exfat | Pixel 7 Pro | `20b582c` | ENC_TO_EXFAT | 16:27 | ALL PASSED | not run | ALL 20027 MATCHED |
| px-053d-enc_to_fat32 | Pixel 7 Pro | `20b582c` | ENC_TO_FAT32 | 16:30 | ALL PASSED | not run | ALL 20027 MATCHED |
| op-053b-d2blfat32 | OnePlus 7 | `20b582c` | D2BLFAT32 | 11:09 | ALL PASSED | 2.2 GB at 7.44 MB/s; read back 33.22 MB/s; tree 246 ✓ | ALL 20974 MATCHED |
| op-053b-d2vcfat32 | OnePlus 7 | `20b582c` | D2VCFAT32 | 11:21 | ALL PASSED | 2.2 GB at 7.84 MB/s; read back 31.79 MB/s; tree 245 ✓ | ALL 20958 MATCHED |
| op-053b-d2vcexfat | OnePlus 7 | `20b582c` | D2VCEXFAT | 11:33 | ALL PASSED | 2.2 GB at 8.30 MB/s; read back 32.89 MB/s; tree 248 ✓ | ALL 20974 MATCHED |
| op-053b-d2vcntfs | OnePlus 7 | `20b582c` | D2VCNTFS | 11:47 | ALL PASSED | 2.2 GB at 3.12 MB/s; read back 34.20 MB/s; tree 244 ✓ | ALL 20919 MATCHED |
| op-053b-d2vcext4 | OnePlus 7 | `20b582c` | D2VCEXT4 | 12:09 | ALL PASSED | 2.2 GB at 6.39 MB/s; read back 33.07 MB/s; tree 247 ✓ | ALL 21071 MATCHED |
| op-053b-d2l1fat32 | OnePlus 7 | `20b582c` | D2L1FAT32 | 12:23 | ALL PASSED | 2.2 GB at 8.11 MB/s; read back 32.80 MB/s; tree 250 ✓ | ALL 20953 MATCHED |
| op-053b-d2l1ext4 | OnePlus 7 | `20b582c` | D2L1EXT4 | 12:35 | ALL PASSED | 2.2 GB at 5.98 MB/s; read back 32.54 MB/s; tree 247 ✓ | ALL 21024 MATCHED |
| op-053b-d2l2exfat | OnePlus 7 | `20b582c` | D2L2EXFAT | 12:49 | ALL PASSED | 2.2 GB at 8.32 MB/s; read back 32.02 MB/s; tree 248 ✓ | ALL 20942 MATCHED |
| op-053b-d2l4ext4 | OnePlus 7 | `20b582c` | D2L4EXT4 | 13:03 | ALL PASSED | 2.2 GB at 6.05 MB/s; read back 31.28 MB/s; tree 247 ✓ | ALL 20888 MATCHED |
| op-053b-d2l4ntfs | OnePlus 7 | `20b582c` | D2L4NTFS | 13:17 | ALL PASSED | 2.2 GB at 2.92 MB/s; read back 33.61 MB/s; tree 245 ✓ | ALL 20927 MATCHED |
| op-053a-d3ext2 | OnePlus 7 | `20b582c` | D3EXT2 | 18:10 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21821 MATCHED |
| op-053a-d3ext3 | OnePlus 7 | `20b582c` | D3EXT3 | 18:13 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21883 MATCHED |
| op-053a-d3l1exfat | OnePlus 7 | `20b582c` | D3L1EXFAT | 18:17 | ALL PASSED | 2.2 GB at 7.85 MB/s; read back 33.10 MB/s; tree 250 ✓ | ALL 20929 MATCHED |
| op-053a-d3l1ntfs | OnePlus 7 | `20b582c` | D3L1NTFS | 18:31 | ALL PASSED | 2.2 GB at 3.03 MB/s; read back 33.58 MB/s; tree 247 ✓ | ALL 20920 MATCHED |
| op-053a-d3l2fat32 | OnePlus 7 | `20b582c` | D3L2FAT32 | 18:54 | ALL PASSED | 2.2 GB at 8.32 MB/s; read back 32.94 MB/s; tree 251 ✓ | ALL 20913 MATCHED |
| op-053a-d3l2ntfs | OnePlus 7 | `20b582c` | D3L2NTFS | 19:06 | ALL PASSED | 2.2 GB at 2.97 MB/s; read back 32.65 MB/s; tree 247 ✓ | ALL 20925 MATCHED |
| op-053a-d3l2ext4 | OnePlus 7 | `20b582c` | D3L2EXT4 | 19:30 | ALL PASSED | 2.2 GB at 5.66 MB/s; read back 31.66 MB/s; tree 250 ✓ | ALL 20939 MATCHED |
| op-053a-d3l4fat32 | OnePlus 7 | `20b582c` | D3L4FAT32 | 19:45 | ALL PASSED | 2.2 GB at 5.54 MB/s; read back 31.92 MB/s; tree 250 ✓ | ALL 20972 MATCHED |
| op-053a-d3l4exfat | OnePlus 7 | `20b582c` | D3L4EXFAT | 20:00 | ALL PASSED | 2.2 GB at 5.62 MB/s; read back 32.24 MB/s; tree 246 ✓ | ALL 20910 MATCHED |
| op-053a-d3blntfs | OnePlus 7 | `20b582c` | D3BLNTFS | 20:17 | ALL PASSED | 2.2 GB at 3.07 MB/s; read back 34.34 MB/s; tree 245 ✓ | ALL 21023 MATCHED |
| op-053a-d1fat32 | OnePlus 7 | `20b582c` | D1FAT32 | 21:57 | ALL PASSED | 2.2 GB at 9.51 MB/s; read back 45.91 MB/s; tree 240 ✓ | ALL 20995 MATCHED |
| op-053a-d1exfat | OnePlus 7 | `20b582c` | D1EXFAT | 22:07 | ALL PASSED | 2.2 GB at 10.95 MB/s; read back 50.46 MB/s; tree 250 ✓ | ALL 20963 MATCHED |
| op-053a-d1ntfs | OnePlus 7 | `20b582c` | D1NTFS | 22:17 | ALL PASSED | 2.2 GB at 2.97 MB/s; read back 45.60 MB/s; tree 244 ✓ | ALL 21052 MATCHED |
| op-053a-d1ext4 | OnePlus 7 | `20b582c` | D1EXT4 | 22:37 | ALL PASSED | 2.2 GB at 6.78 MB/s; read back 48.50 MB/s; tree 244 ✓ | ALL 20854 MATCHED |
| op-053a-d1blexfat | OnePlus 7 | `20b582c` | D1BLEXFAT | 22:49 | ALL PASSED | 2.2 GB at 8.19 MB/s; read back 35.15 MB/s; tree 248 ✓ | ALL 20898 MATCHED |
| op-053a-d1blntfs | OnePlus 7 | `20b582c` | D1BLNTFS | 23:01 | ALL PASSED | 2.2 GB at 2.98 MB/s; read back 34.45 MB/s; tree 246 ✓ | ALL 20905 MATCHED |
| op-053a-d1apfsci | OnePlus 7 | `20b582c` | D1APFSCI | 23:24 | SKIPPED — read-only: OTG Master reads AP | 2.2 GB at ; read back ; SKIPPED — read-only: OTG Master reads APFS but cannot write  | ALL 22129 MATCHED |
| op-053a-d1apfscs | OnePlus 7 | `20b582c` | D1APFSCS | 23:30 | SKIPPED — read-only: OTG Master reads AP | 2.2 GB at ; read back ; SKIPPED — read-only: OTG Master reads APFS but cannot write  | ALL 22024 MATCHED |
| op-053a-d1apfseci | OnePlus 7 | `20b582c` | D1APFSECI | 23:37 | SKIPPED — read-only: OTG Master reads AP | 2.2 GB at ; read back ; SKIPPED — read-only: OTG Master reads APFS but cannot write  | ALL 21777 MATCHED |
| op-053a-d1apfsecs | OnePlus 7 | `20b582c` | D1APFSECS | 23:44 | SKIPPED — read-only: OTG Master reads AP | 2.2 GB at ; read back ; SKIPPED — read-only: OTG Master reads APFS but cannot write  | ALL 21911 MATCHED |
| op-053a-d4vcext2 | OnePlus 7 | `20b582c` | D4VCEXT2 | 05:14 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21948 MATCHED |
| op-053a-d4vcext3 | OnePlus 7 | `20b582c` | D4VCEXT3 | 05:19 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21956 MATCHED |
| op-053a-d4l1ext2 | OnePlus 7 | `20b582c` | D4L1EXT2 | 05:23 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21870 MATCHED |
| op-053a-d4l1ext3 | OnePlus 7 | `20b582c` | D4L1EXT3 | 05:28 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21875 MATCHED |
| op-053a-d4l2ext2 | OnePlus 7 | `20b582c` | D4L2EXT2 | 05:33 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21678 MATCHED |
| op-053a-d4l2ext3 | OnePlus 7 | `20b582c` | D4L2EXT3 | 05:37 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21971 MATCHED |
| op-053a-d4l4ext2 | OnePlus 7 | `20b582c` | D4L4EXT2 | 05:42 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21916 MATCHED |
| op-053a-d4l4ext3 | OnePlus 7 | `20b582c` | D4L4EXT3 | 05:46 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21846 MATCHED |
| op-053a-d4blfat32 | OnePlus 7 | `20b582c` | D4BLFAT32 | 05:51 | ALL PASSED | 2.2 GB at 7.66 MB/s; read back 30.97 MB/s; tree 249 ✓ | ALL 20918 MATCHED |
| op-053a-d4blexfat | OnePlus 7 | `20b582c` | D4BLEXFAT | 06:04 | ALL PASSED | 2.2 GB at 8.42 MB/s; read back 32.86 MB/s; tree 252 ✓ | ALL 21073 MATCHED |
| op-053a-vc_ats_argon_pim0 | OnePlus 7 | `20b582c` | VC_ATS_ARGON_PIM0 | 07:39 | ALL PASSED | 2.2 GB at 7.29 MB/s; read back 19.94 MB/s; tree 251 ✓ | ALL 20902 MATCHED |
| op-053a-vc_sta_argon_pim1 | OnePlus 7 | `20b582c` | VC_STA_ARGON_PIM1 | 07:54 | ALL PASSED | 2.2 GB at 6.41 MB/s; read back 23.22 MB/s; tree 245 ✓ | ALL 20965 MATCHED |
| op-053a-vc_two_sha512_pim0 | OnePlus 7 | `20b582c` | VC_TWO_SHA512_PIM0 | 08:08 | ALL PASSED | 2.2 GB at 3.06 MB/s; read back 31.23 MB/s; tree 251 ✓ | ALL 20962 MATCHED |
| op-053a-vc_at_argon_pim1 | OnePlus 7 | `20b582c` | VC_AT_ARGON_PIM1 | 08:40 | ALL PASSED | 2.2 GB at 6.89 MB/s; read back 28.16 MB/s; tree 245 ✓ | ALL 20950 MATCHED |
| op-053a-vc_sa_sha512_pim1 | OnePlus 7 | `20b582c` | VC_SA_SHA512_PIM1 | 08:55 | ALL PASSED | 2.2 GB at 6.02 MB/s; read back 23.70 MB/s; tree 251 ✓ | ALL 20915 MATCHED |
| op-053a-vc_ts_argon_pim31 | OnePlus 7 | `20b582c` | VC_TS_ARGON_PIM31 | 09:09 | ALL PASSED | 2.2 GB at 8.05 MB/s; read back 26.80 MB/s; tree 245 ✓ | ALL 20984 MATCHED |
| op-053a-fmt_exfat | OnePlus 7 | `20b582c` | FMT_EXFAT | 09:31 | ALL PASSED | not run | ALL 20027 MATCHED |
| op-053a-fmt_fat32 | OnePlus 7 | `20b582c` | FMT_FAT32 | 09:35 | ALL PASSED | not run | ALL 20027 MATCHED |
| op-053a-enc_to_exfat | OnePlus 7 | `20b582c` | ENC_TO_EXFAT | 09:39 | ALL PASSED | not run | ALL 20027 MATCHED |
| op-053a-enc_to_fat32 | OnePlus 7 | `20b582c` | ENC_TO_FAT32 | 09:42 | ALL PASSED | not run | ALL 20027 MATCHED |
| tab-053a-d2blfat32 | Galaxy Tab A9+ | `20b582c` | D2BLFAT32 | 08:42 | ALL PASSED | **FAILED** java.io.IOException: could not write the last 1024 KiB again after a failed write; data written just before it may not be on the drive: IOException: M | FAILED java.io.IOException: could not write the last 1024 KiB again af |
| tab-053b-d1fat32 | Galaxy Tab A9+ | `20b582c` | D1FAT32 | 09:58 | ALL PASSED | 2.2 GB at 5.79 MB/s; read back 18.60 MB/s; tree 240 ✓ | ALL 20995 MATCHED |
| tab-053b-d1exfat | Galaxy Tab A9+ | `20b582c` | D1EXFAT | 10:14 | ALL PASSED | **FAILED** java.io.IOException: exFAT write failed at offset 964432446 (0 of 3145728 bytes written): -5 | ALL 20963 MATCHED |
| tab-053c-vc_ats_argon_pim0 | Galaxy Tab A9+ | `20b582c` | VC_ATS_ARGON_PIM0 | 10:44 | ALL PASSED | 2.2 GB at 4.56 MB/s; read back 9.45 MB/s; tree 251 ✓ | ALL 20902 MATCHED |
| tab-053c-vc_sta_argon_pim1 | Galaxy Tab A9+ | `20b582c` | VC_STA_ARGON_PIM1 | 11:09 | ALL PASSED | 2.2 GB at 4.40 MB/s; read back 9.45 MB/s; tree 245 ✓ | ALL 20965 MATCHED |
| tab-053c-vc_two_sha512_pim0 | Galaxy Tab A9+ | `20b582c` | VC_TWO_SHA512_PIM0 | 11:33 | ALL PASSED | 2.2 GB at 2.22 MB/s; read back 15.24 MB/s; tree 251 ✓ | ALL 20962 MATCHED |
| tab-053c-vc_at_argon_pim1 | Galaxy Tab A9+ | `20b582c` | VC_AT_ARGON_PIM1 | 12:18 | ALL PASSED | 2.2 GB at 4.43 MB/s; read back 10.23 MB/s; tree 245 ✓ | ALL 20950 MATCHED |
| tab-053c-vc_sa_sha512_pim1 | Galaxy Tab A9+ | `20b582c` | VC_SA_SHA512_PIM1 | 12:44 | ALL PASSED | 2.2 GB at 3.95 MB/s; read back 9.24 MB/s; tree 251 ✓ | ALL 20915 MATCHED |
| tab-053c-vc_ts_argon_pim31 | Galaxy Tab A9+ | `20b582c` | VC_TS_ARGON_PIM31 | 13:09 | ALL PASSED | 2.2 GB at 4.62 MB/s; read back 8.96 MB/s; tree 245 ✓ | ALL 20984 MATCHED |
| tab-053c-fmt_exfat | Galaxy Tab A9+ | `20b582c` | FMT_EXFAT | 13:42 | ALL PASSED | **FAILED** java.io.IOException: exFAT write failed at offset 0 (0 of 2012930 bytes written): -28 | ALL 20027 MATCHED |
| tab-053d-d3ext2 | Galaxy Tab A9+ | `20b582c` | D3EXT2 | 15:57 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21821 MATCHED |
| tab-053d-d3ext3 | Galaxy Tab A9+ | `20b582c` | D3EXT3 | 16:03 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21883 MATCHED |
| tab-053d-d3l1exfat | Galaxy Tab A9+ | `20b582c` | D3L1EXFAT | 16:09 | ALL PASSED | **FAILED** java.io.IOException: exFAT write failed at offset 725792967 (0 of 1052673 bytes written): -5 | ALL 20929 MATCHED |
| tab-053e-d3l1exfat | Galaxy Tab A9+ | `20b582c` | D3L1EXFAT | 16:31 | ALL PASSED | 2.2 GB at 0.98 MB/s; read back 11.81 MB/s; tree 250 ✓ | ALL 20929 MATCHED |
| tab-053e-d3l1ntfs | Galaxy Tab A9+ | `20b582c` | D3L1NTFS | 17:22 | ALL PASSED | 2.2 GB at 2.11 MB/s; read back 15.76 MB/s; tree 247 ✓ | ALL 20920 MATCHED |
| tab-053e-d3l2fat32 | Galaxy Tab A9+ | `20b582c` | D3L2FAT32 | 17:55 | ALL PASSED | **FAILED** java.io.IOException: could not write the last 948 KiB again after a failed write; data written just before it may not be on the drive: IOException: MA | ALL 20913 MATCHED |
| tab-053f-d2blfat32 | Galaxy Tab A9+ | `20b582c` | D2BLFAT32 | 19:04 | ALL PASSED | 2.2 GB at 5.84 MB/s; read back 13.02 MB/s; tree 246 ✓ | ALL 20974 MATCHED |
| tab-053f-d2vcfat32 | Galaxy Tab A9+ | `20b582c` | D2VCFAT32 | 19:22 | ALL PASSED | 2.2 GB at 5.28 MB/s; read back 12.97 MB/s; tree 245 ✓ | ALL 20958 MATCHED |
| tab-053f-d2vcexfat | Galaxy Tab A9+ | `20b582c` | D2VCEXFAT | 19:41 | ALL PASSED | 2.2 GB at 5.09 MB/s; read back 12.30 MB/s; tree 248 ✓ | ALL 20974 MATCHED |
| tab-053f-d2vcntfs | Galaxy Tab A9+ | `20b582c` | D2VCNTFS | 20:03 | ALL PASSED | 2.2 GB at 2.16 MB/s; read back 15.56 MB/s; tree 244 ✓ | ALL 20919 MATCHED |
| tab-053f-d2vcext4 | Galaxy Tab A9+ | `20b582c` | D2VCEXT4 | 20:36 | ALL PASSED | 2.2 GB at 4.28 MB/s; read back 11.90 MB/s; tree 247 ✓ | ALL 21071 MATCHED |
| tab-053f-d2l1fat32 | Galaxy Tab A9+ | `20b582c` | D2L1FAT32 | 20:58 | ALL PASSED | 2.2 GB at 5.23 MB/s; read back 13.30 MB/s; tree 250 ✓ | ALL 20953 MATCHED |
| tab-053f-d2l1ext4 | Galaxy Tab A9+ | `20b582c` | D2L1EXT4 | 21:17 | ALL PASSED | 2.2 GB at 4.02 MB/s; read back 11.96 MB/s; tree 247 ✓ | ALL 21024 MATCHED |
| tab-053f-d2l2exfat | Galaxy Tab A9+ | `20b582c` | D2L2EXFAT | 21:40 | ALL PASSED | 2.2 GB at 5.05 MB/s; read back 12.07 MB/s; tree 248 ✓ | ALL 20942 MATCHED |
| tab-053f-d2l4ext4 | Galaxy Tab A9+ | `20b582c` | D2L4EXT4 | 22:03 | ALL PASSED | 2.2 GB at 4.01 MB/s; read back 12.00 MB/s; tree 247 ✓ | ALL 20888 MATCHED |
| tab-053f-d2l4ntfs | Galaxy Tab A9+ | `20b582c` | D2L4NTFS | 22:26 | ALL PASSED | 2.2 GB at 2.17 MB/s; read back 15.64 MB/s; tree 245 ✓ | ALL 20927 MATCHED |
| tab-053g-d1exfat | Galaxy Tab A9+ | `20b582c` | D1EXFAT | 23:13 | ALL PASSED | 2.2 GB at 6.62 MB/s; read back 17.51 MB/s; tree 250 ✓ | ALL 20963 MATCHED |
| tab-053g-d1ntfs | Galaxy Tab A9+ | `20b582c` | D1NTFS | 23:29 | ALL PASSED | 2.2 GB at 2.14 MB/s; read back 21.07 MB/s; tree 244 ✓ | ALL 21052 MATCHED |
| tab-053g-d1ext4 | Galaxy Tab A9+ | `20b582c` | D1EXT4 | 23:59 | ALL PASSED | **FAILED** java.io.IOException: could not write the last 970 KiB again after a failed write; data written just before it may not be on the drive: IOException: MA | ALL 20854 MATCHED |
| tab-053h-d3l2fat32 | Galaxy Tab A9+ | `20b582c` | D3L2FAT32 | 07:10 | ALL PASSED | big file skipped (space); tree 251 ✓ | ALL 20913 MATCHED |
| tab-053h-d3l2ntfs | Galaxy Tab A9+ | `20b582c` | D3L2NTFS | 07:19 | ALL PASSED | **FAILED** java.io.IOException: NTFS write to /BENCH_BIG/big.bin at 744063834 (1052673 bytes) failed: I/O error (EIO) | ALL 20925 MATCHED |
| tab-053i-d4l1ext2 | Galaxy Tab A9+ | `20b582c` | D4L1EXT2 | 08:38 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21870 MATCHED |
| tab-053i-d4l1ext3 | Galaxy Tab A9+ | `20b582c` | D4L1EXT3 | 08:46 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21875 MATCHED |
| tab-053i-d4l2ext2 | Galaxy Tab A9+ | `20b582c` | D4L2EXT2 | 08:55 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21678 MATCHED |
| tab-053i-d4l2ext3 | Galaxy Tab A9+ | `20b582c` | D4L2EXT3 | 09:03 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21971 MATCHED |
| tab-053i-d4l4ext2 | Galaxy Tab A9+ | `20b582c` | D4L4EXT2 | 09:11 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21916 MATCHED |
| tab-053i-d4l4ext3 | Galaxy Tab A9+ | `20b582c` | D4L4EXT3 | 09:19 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21846 MATCHED |
| tab-053i-d4vcext2 | Galaxy Tab A9+ | `20b582c` | D4VCEXT2 | 09:27 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21948 MATCHED |
| tab-053i-d4vcext3 | Galaxy Tab A9+ | `20b582c` | D4VCEXT3 | 09:35 | SKIPPED — read-only: it is ext2/ext3 (no | 2.2 GB at ; read back ; SKIPPED — read-only: it is ext2/ext3 (no extents), which thi | ALL 21956 MATCHED |
| tab-053i-d4blfat32 | Galaxy Tab A9+ | `20b582c` | D4BLFAT32 | 09:43 | ALL PASSED | 2.2 GB at 5.02 MB/s; read back 12.34 MB/s; tree 249 ✓ | ALL 20918 MATCHED |
| tab-053i-d4blexfat | Galaxy Tab A9+ | `20b582c` | D4BLEXFAT | 10:04 | ALL PASSED | 2.2 GB at 4.84 MB/s; read back 11.90 MB/s; tree 252 ✓ | ALL 21073 MATCHED |
| tab-053j-fmt_exfat | Galaxy Tab A9+ | `20b582c` | FMT_EXFAT | 10:48 | ALL PASSED | not run | ALL 20027 MATCHED |
| tab-053j-fmt_fat32 | Galaxy Tab A9+ | `20b582c` | FMT_FAT32 | 10:53 | ALL PASSED | not run | ALL 20027 MATCHED |
| tab-053j-enc_to_exfat | Galaxy Tab A9+ | `20b582c` | ENC_TO_EXFAT | 10:59 | ALL PASSED | not run | ALL 20027 MATCHED |
| tab-053j-enc_to_fat32 | Galaxy Tab A9+ | `20b582c` | ENC_TO_FAT32 | 11:03 | ALL PASSED | not run | ALL 20027 MATCHED |
| tab-053k-d1ext4 | Galaxy Tab A9+ | `20b582c` | D1EXT4 | 11:10 | ALL PASSED | 2.2 GB at 4.87 MB/s; read back 17.64 MB/s; tree 244 ✓ | ALL 20854 MATCHED |
| tab-053k-d1blntfs | Galaxy Tab A9+ | `20b582c` | D1BLNTFS | 11:26 | ALL PASSED | 2.2 GB at 2.13 MB/s; read back 16.25 MB/s; tree 246 ✓ | ALL 20905 MATCHED |
| tab-053k-d1blexfat | Galaxy Tab A9+ | `20b582c` | D1BLEXFAT | 11:58 | ALL PASSED | 2.2 GB at 5.00 MB/s; read back 12.11 MB/s; tree 248 ✓ | ALL 20898 MATCHED |
| tab-053k-d1apfsci | Galaxy Tab A9+ | `20b582c` | D1APFSCI | 12:21 | SKIPPED — read-only: OTG Master reads AP | 2.2 GB at ; read back ; SKIPPED — read-only: OTG Master reads APFS but cannot write  | ALL 22129 MATCHED |
| tab-053k-d1apfscs | Galaxy Tab A9+ | `20b582c` | D1APFSCS | 12:33 | SKIPPED — read-only: OTG Master reads AP | 2.2 GB at ; read back ; SKIPPED — read-only: OTG Master reads APFS but cannot write  | ALL 22024 MATCHED |
| tab-053k-d1apfseci | Galaxy Tab A9+ | `20b582c` | D1APFSECI | 12:46 | SKIPPED — read-only: OTG Master reads AP | 2.2 GB at ; read back ; SKIPPED — read-only: OTG Master reads APFS but cannot write  | ALL 21777 MATCHED |
| tab-053k-d1apfsecs | Galaxy Tab A9+ | `20b582c` | D1APFSECS | 13:00 | SKIPPED — read-only: OTG Master reads AP | 2.2 GB at ; read back ; SKIPPED — read-only: OTG Master reads APFS but cannot write  | ALL 21911 MATCHED |
| tab-053l-d3-d3l2ntfs | Galaxy Tab A9+ | `20b582c` | D3L2NTFS | 13:56 | ALL PASSED | 2.2 GB at 2.31 MB/s; read back 15.63 MB/s; tree 247 ✓ | ALL 20925 MATCHED |
| tab-053l-d3-d3l2ext4 | Galaxy Tab A9+ | `20b582c` | D3L2EXT4 | 14:28 | ALL PASSED | **FAILED** java.io.IOException: could not write the last 925 KiB again after a failed write; data written just before it may not be on the drive: IOException: MA | ALL 20939 MATCHED |
| tab-053m-d3-d3l4exfat | Galaxy Tab A9+ | `20b582c` | D3L4EXFAT | 15:15 | ALL PASSED | 2.2 GB at 3.42 MB/s; read back 12.02 MB/s; tree 246 ✓ | ALL 20910 MATCHED |
| tab-053m-d3-d3l4fat32 | Galaxy Tab A9+ | `20b582c` | D3L4FAT32 | 15:43 | ALL PASSED | 2.2 GB at 3.77 MB/s; read back 13.26 MB/s; tree 250 ✓ | ALL 20972 MATCHED |
| tab-053m-d3-d3blntfs | Galaxy Tab A9+ | `20b582c` | D3BLNTFS | 16:06 | ALL PASSED | 2.2 GB at 2.04 MB/s; read back 15.95 MB/s; tree 245 ✓ | ALL 21023 MATCHED |
| tab-053n-d3-d3l2ext4 | Galaxy Tab A9+ | `20b582c` | D3L2EXT4 | 18:14 | ALL PASSED | 2.2 GB at 3.88 MB/s; read back 11.86 MB/s; tree 250 ✓ | ALL 20939 MATCHED |
| tab-042ab-d1fat32 | Galaxy Tab A9+ | `cae0e9e` | D1FAT32 | 20:30 | ALL PASSED | 2.2 GB at 6.31 MB/s; read back 17.10 MB/s; tree 240 ✓ | ALL 20995 MATCHED |
| tab-042ab-d1exfat | Galaxy Tab A9+ | `cae0e9e` | D1EXFAT | 20:47 | ALL PASSED | 2.2 GB at 5.99 MB/s; read back 14.54 MB/s; tree 250 ✓ | ALL 20963 MATCHED |
| tab-042ab-d1ntfs | Galaxy Tab A9+ | `cae0e9e` | D1NTFS | 21:06 | ALL PASSED | **FAILED** java.io.IOException: NTFS write to /BENCH_BIG/big.bin at 711786036 (777777 bytes) failed: I/O error (EIO) | ALL 21052 MATCHED |

Failures, all kept above:

- **Galaxy Tab A9+, seven USB failures in bigwrite** (`tab-053a` D2BLFAT32, `tab-053b` D1EXFAT, `tab-053d` D3L1EXFAT, `tab-053e` D3L2FAT32, `tab-053g` D1EXT4, `tab-053h` D3L2NTFS, `tab-053l` D3L2EXT4): libaums `MAX_RECOVERY_ATTEMPTS Exceeded`, then EIO (-5) or `could not write the last N KiB again`. Each partition passed in a later sequence. `tab-053a` D2BLFAT32's fixtures also failed: the drive stopped answering after the write. The Pixel and the OnePlus had none on the same build and sticks.
- **D5 FMT_EXFAT (p7) with bigwrite**, `px-053b` and `tab-053c`: ENOSPC (-28) at offset 0. The 2 GiB exFAT partition with 32 KiB clusters has about 95 MB free after the fixtures. `px-053c` then failed its write section with ENOSPC on the same partition. p7 to p10 were rerun without bigwrite (`px-053d`, `tab-053j`, `op-053a`) and passed.

**`tab-042ab`, 0.4.2 on the Tab (11-16).** To see whether 0.5.3 caused the Tab's failures, the 0.4.2 debug APK from the 0.5.0 matrix (`cae0e9e`, package `app.fayaz.otgmaster`, which passed bigwrite on 32 of 32 Tab partitions on 11-04) was installed beside the benchmark build, with the benchmark build disabled, and run on Drive 1 with the same hub and cable. D1FAT32 and D1EXFAT passed; D1NTFS's bigwrite failed with `MAX_RECOVERY_ATTEMPTS` and EIO at 711 MB, the same failure. `LibaumsRawBlockDevice` and libaums' SCSI and USB code are identical between `cae0e9e` and `20b582c`. The failures come from the Tab's USB link, not the release. Debug build, so its figures are not comparable with the benchmark rows.

Laptop checks:

| Drive | After | Result |
|---|---|---|
| D1 | `px-053a`, `op-053a` | 9 of 10 CLEAN; D1FAT32 dirty bit from Android's mount, everything verified |
| D1 | `px-053b` | ALL CLEAN |
| D1 | `tab-053b` | 9 of 10 CLEAN; D1EXFAT big.bin differs (partial, the USB failure), `fsck.exfat` clean |
| D1 | Tab, all ten | ALL CLEAN |
| D1 | `tab-042ab` | ALL CLEAN; D1NTFS big.bin 711,786,036 B as written |
| D2/2 | `px-053a`, `op-053b` | ALL CLEAN |
| D2/2 | `tab-053a` | 9 of 10 CLEAN; D2BLFAT32 FAILED after the USB failure; restored from its image and rerun |
| D2/2 | `tab-053f` | ALL CLEAN |
| D3 | `px-053a` | ALL CLEAN |
| D3 | `op-053a` | 8 of 10 CLEAN; D3EXT2 and D3EXT3 metadata changed by Android's mount, restored |
| D3 | Tab | 8 of 10 CLEAN; **D3L2EXT4 `e2fsck -fn` rc=4, Block bitmap differences -(879218--879407)** (190 blocks leaked by the interrupted write, every file intact; fix filed for 0.5.4); D3L2FAT32 stray `FSCK0000.REC` from a laptop `fsck.fat` repair |
| D4 | `px-053a`, `op-053a`, `tab-053i` | ALL CLEAN |
| D5 | each device | p1 to p10 fsck clean, every fixture matched |

Unlock times (request to mounted, Drive 5) are in the report; all within 5% of 0.5.2 on the same phone.

## 2026-11-11: 0.5.3 on the Pixel 7 Pro, D1 with bigwrite

Benchmark build `35b57d6` (= `c00fe8e` on `main`; the later commits change tests only), every section including bigwrite (`px-053a`).

| Partition | Finished | Write verify | bigwrite | Fixtures |
|---|---|---|---|---|
| D1FAT32 | 21:47 | ALL PASSED | 2.2 GB at 8.06 MB/s; read back 36.35 MB/s after remount; tree 240 ✓ | ALL 20995 MATCHED |
| D1EXFAT | 21:58 | ALL PASSED | 2.2 GB at 9.57 MB/s; read back 40.92 MB/s after remount; tree 250 ✓ | ALL 20963 MATCHED |

Laptop (`matrix/d1-after-px-053a.md`): 9 of 10 CLEAN, with every fixture, big.bin and tree verified on every writable partition. D1FAT32: `fsck.fat` reports only the dirty bit (boot sector offset 65, 01/00), Android's mount of the plain partition at plug-in; big.bin, the tree and all fixtures verified. The sequence's eject step found no Eject button (the Pixel's screen dump came back empty) and left the drive mounted; `eject_drive.sh` now collapses the shade and retries the dump.

### Commit hashes after the merge of #147

Rebase-merged. The E2E report and the Pixel 7 Pro check in #147 name `efc5aed`.

| At the PR head | On `main` | PR | Commit |
|---|---|---|---|
| `92204d9` | `7487633` | #147 | test(e2e): a waited Unmount must not say unmounted before the teardown runs |
| `efc5aed` | `64d220c` | #147 | fix(ui): a waited Unmount says unmounted only after the teardown |

## 2026-11-09 to 11-11: 0.5.2 on the OnePlus 7, without bigwrite

Benchmark builds (release-optimised and minified, package `app.fayaz.otgmaster.bench`), installed after uninstalling the previous one. The owner waived the four-device rule for 0.5.2, which changes no filesystem or I/O code, and left bigwrite out. Sections: free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures. One partition per run via `sequence_runs.sh` → `start_run.sh`; the OnePlus is kept awake and unlocked between runs at the owner's request (`KEEP_AWAKE=1`). Unlock is request to mounted, from the logcat stream. Every drive was read back on the laptop: `read_matrix_drive.sh` + `verify_matrix_drive.py` for Drives 1 to 4, `hostcheck_d5.sh` for Drive 5/1.

OnePlus 7 (GM1901, LineageOS, Android 16, SDK 36, over Tailscale).

### OnePlus 7 · Drive 1 on `27523c9` (op-052b, op-052c, 11-10)

| Partition | Finished | Unlock | Fixtures | Verdict |
|---|---|---|---|---|
| D1FAT32 (op-052b) | 08:24 | 5.4 s | ALL 20995 MATCHED | write verify ✓; correctness ✓ |
| D1EXFAT (op-052b) | 08:26 | 60.6 s | — | stopped: the ext4 Repair prompt (vold) interrupted the run; no result, rerun in op-052c |
| D1EXFAT (op-052c) | 09:03 | 5.4 s | ALL 20963 MATCHED | write verify ✓; correctness ✓ |
| D1NTFS (op-052c) | 09:07 | 5.4 s | ALL 21052 MATCHED | write verify ✓; correctness ✓ |
| D1EXT4 (op-052c) | 09:11 | 5.4 s | ALL 20854 MATCHED | write verify ✓; correctness ✓ |
| D1BLEXFAT (op-052c) | 09:16 | 5.4 s | ALL 20898 MATCHED | write verify ✓; correctness ✓ |
| D1BLNTFS (op-052c) | 09:20 | 5.4 s | ALL 20905 MATCHED | write verify ✓; correctness ✓ |
| D1APFSCI (op-052c) | 09:26 | 5.4 s | ALL 22129 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSCS (op-052c) | 09:33 | 5.4 s | ALL 22024 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECI (op-052c) | 09:41 | 5.4 s | ALL 21777 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECS (op-052c) | 09:48 | 5.4 s | ALL 21911 MATCHED | read sections ✓; writes SKIPPED (ro) |

Laptop: **ALL CLEAN** on all ten partitions (`matrix/d1-after-op-052.md`), D1FAT32 without a dirty bit. The checker does not apply to the two encrypted APFS partitions, so those rest on every file matching. D1FAT32 came from `op-052b`; D1EXFAT there was stopped by the ext4 Repair prompt (vold had mounted D1EXT4 read-write at plug-in and the app's claim aborted its journal) and has no result. From `op-052c` on, `start_run.sh` runs `sm unmount` on vold's volumes before launching the app.

### OnePlus 7 · Drive 2/2 on `0502f57` (op-052d, op-052e, 11-10)

| Partition | Finished | Unlock | Fixtures | Verdict |
|---|---|---|---|---|
| D2BLFAT32 (op-052d) | 21:04 | — | - | no mount (USB permission prompt); no result, rerun as op-052e |
| D2VCFAT32 (op-052d) | 21:09 | 20.4 s | ALL 20958 MATCHED | write verify ✓; correctness ✓ |
| D2VCEXFAT (op-052d) | 21:15 | 20.7 s | ALL 20974 MATCHED | write verify ✓; correctness ✓ |
| D2VCNTFS (op-052d) | 21:20 | 20.7 s | ALL 20919 MATCHED | write verify ✓; correctness ✓ |
| D2VCEXT4 (op-052d) | 21:26 | 20.4 s | ALL 21071 MATCHED | write verify ✓; correctness ✓ |
| D2L1FAT32 (op-052d) | 21:31 | 20.4 s | ALL 20953 MATCHED | write verify ✓; correctness ✓ |
| D2L1EXT4 (op-052d) | 21:36 | 20.7 s | ALL 21024 MATCHED | write verify ✓; correctness ✓ |
| D2L2EXFAT (op-052d) | 21:42 | 20.4 s | ALL 20942 MATCHED | write verify ✓; correctness ✓ |
| D2L4EXT4 (op-052d) | 21:48 | 20.4 s | ALL 20888 MATCHED | write verify ✓; correctness ✓ |
| D2L4NTFS (op-052d) | 21:53 | 20.4 s | ALL 20927 MATCHED | write verify ✓; correctness ✓ |
| D2BLFAT32 (op-052e) | 22:32 | 20.7 s | ALL 20974 MATCHED | write verify ✓; correctness ✓ |

Laptop: **ALL CLEAN** on all ten partitions (`matrix/d2copy-after-op-052.md`). D2BLFAT32 in `op-052d` never mounted: the reinstall had cleared the USB permission, and Android's prompt was answered after the mount request gave up (600 s), so it has no result and was rerun alone as `op-052e`. From this drive on, each sequence ends by ejecting the drive in the app (`matrix/helpers/eject_drive.sh`) and unmounting whatever vold mounts after it.

### OnePlus 7 · Drive 3 on `0502f57` (op-052f, 11-11)

| Partition | Finished | Unlock | Fixtures | Verdict |
|---|---|---|---|---|
| D3EXT2 (op-052f) | 06:01 | 24.6 s | ALL 21821 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3EXT3 (op-052f) | 06:06 | 24.6 s | ALL 21883 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3L1EXFAT (op-052f) | 06:12 | 24.3 s | ALL 20929 MATCHED | write verify ✓; correctness ✓ |
| D3L1NTFS (op-052f) | 06:17 | 24.6 s | ALL 20920 MATCHED | write verify ✓; correctness ✓ |
| D3L2FAT32 (op-052f) | 06:22 | 24.3 s | ALL 20913 MATCHED | write verify ✓; correctness ✓ |
| D3L2NTFS (op-052f) | 06:28 | 24.6 s | ALL 20925 MATCHED | write verify ✓; correctness ✓ |
| D3L2EXT4 (op-052f) | 06:34 | 24.6 s | ALL 20939 MATCHED | write verify ✓; correctness ✓ |
| D3L4FAT32 (op-052f) | 06:39 | 24.3 s | ALL 20972 MATCHED | write verify ✓; correctness ✓ |
| D3L4EXFAT (op-052f) | 06:46 | 24.3 s | ALL 20910 MATCHED | write verify ✓; correctness ✓ |
| D3BLNTFS (op-052f) | 06:51 | 24.6 s | ALL 21023 MATCHED | write verify ✓; correctness ✓ |

Laptop: fsck clean and every fixture matched on all ten (`matrix/d3-after-op-052.md`). **D3EXT2 and D3EXT3 changed in their first MiB only**, the superblock: Android's vold mounted both read-write at plug-in (11-11 05:56, kernel log `EXT4-fs (sdg9): mounting ext3 … recovery complete`) and again at 06:51:57, the second after the app's Eject released the drive; the superblocks record 4 mounts. The app only reads these partitions. Accepted by the owner on 11-11 (`matrix/accepted-052.json`); their baselines now hold the current superblock (the old ones are `.chunks.prev`). The first verify pass ran out of disk (19 GB free, about 6 GB per decryption); rerun with `-j 2`.

### OnePlus 7 · Drive 4 on `0502f57` (op-052g, 11-11)

| Partition | Finished | Unlock | Fixtures | Verdict |
|---|---|---|---|---|
| D4VCEXT2 (op-052g) | 06:58 | 23.4 s | ALL 21948 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4VCEXT3 (op-052g) | 07:02 | 23.4 s | ALL 21956 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L1EXT2 (op-052g) | 07:07 | 23.4 s | ALL 21870 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L1EXT3 (op-052g) | 07:12 | 23.1 s | ALL 21875 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L2EXT2 (op-052g) | 07:16 | 23.4 s | ALL 21678 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L2EXT3 (op-052g) | 07:21 | 23.4 s | ALL 21971 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L4EXT2 (op-052g) | 07:25 | 23.4 s | ALL 21916 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L4EXT3 (op-052g) | 07:30 | 23.4 s | ALL 21846 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4BLFAT32 (op-052g) | 07:35 | 23.4 s | ALL 20918 MATCHED | write verify ✓; correctness ✓ |
| D4BLEXFAT (op-052g) | 07:41 | 23.1 s | ALL 21073 MATCHED | write verify ✓; correctness ✓ |

Laptop: **ALL CLEAN** on all ten partitions (`matrix/d4-after-op-052.md`); every ext2/ext3 partition is encrypted, so vold mounted nothing and none changed (0 MiB).

### OnePlus 7 · Drive 5/1 on `1bd7c9e` (op-052a, 11-09)

| Partition | Finished | Unlock | Fixtures | Verdict |
|---|---|---|---|---|
| VC_ATS_ARGON_PIM0 (op-052a) | 21:22 | 21.3 s | ALL 20902 MATCHED | write verify ✓; correctness ✓ |
| VC_STA_ARGON_PIM1 (op-052a) | 21:27 | 3.9 s | ALL 20965 MATCHED | write verify ✓; correctness ✓ |
| VC_TWO_SHA512_PIM0 (op-052a) | 21:31 | 7.2 s | ALL 20962 MATCHED | write verify ✓; correctness ✓ |
| VC_AT_ARGON_PIM1 (op-052a) | 21:36 | 4.5 s | ALL 20950 MATCHED | write verify ✓; correctness ✓ |
| VC_SA_SHA512_PIM1 (op-052a) | 21:40 | 3.9 s | ALL 20027 MATCHED | write verify ✓; correctness ✓ |
| VC_TS_ARGON_PIM31 (op-052a) | 21:52 | 114.0 s | ALL 20984 MATCHED | write verify ✓; correctness ✓ |
| FMT_EXFAT (op-052a) | 21:55 | 3.6 s | ALL 20027 MATCHED | write verify ✓; correctness ✓ |
| FMT_FAT32 (op-052a) | 21:59 | 3.6 s | ALL 20027 MATCHED | write verify ✓; correctness ✓ |
| ENC_TO_EXFAT (op-052a) | 22:01 | 3.6 s | ALL 20027 MATCHED | write verify ✓; correctness ✓ |
| ENC_TO_FAT32 (op-052a) | 22:04 | 3.6 s | ALL 20027 MATCHED | write verify ✓; correctness ✓ |

Laptop after it: fsck clean and every manifest matched on all ten; p8 and p9 (plain FAT32) carried only the dirty bit, byte 66 of the reserved sectors (`matrix/hostcheck-052-after-op-EF449.log`, `…-p8p9.p8`/`.p9`).

### OnePlus 7 · Drive 5/1 on `0502f57` (op-052h, 11-11)

| Partition | Finished | Unlock | Fixtures | Verdict |
|---|---|---|---|---|
| VC_ATS_ARGON_PIM0 (op-052h) | 07:50 | 21.3 s | ALL 20902 MATCHED | write verify ✓; correctness ✓ |
| VC_STA_ARGON_PIM1 (op-052h) | 07:57 | 4.2 s | ALL 20965 MATCHED | write verify ✓; correctness ✓ |
| VC_TWO_SHA512_PIM0 (op-052h) | 08:01 | 7.2 s | ALL 20962 MATCHED | write verify ✓; correctness ✓ |
| VC_AT_ARGON_PIM1 (op-052h) | 08:07 | 4.5 s | ALL 20950 MATCHED | write verify ✓; correctness ✓ |
| VC_SA_SHA512_PIM1 (op-052h) | 08:12 | 3.9 s | ALL 20027 MATCHED | write verify ✓; correctness ✓ |
| VC_TS_ARGON_PIM31 (op-052h) | 08:25 | 114.0 s | ALL 20984 MATCHED | write verify ✓; correctness ✓ |
| FMT_EXFAT (op-052h) | 08:29 | 3.6 s | ALL 20027 MATCHED | write verify ✓; correctness ✓ |
| FMT_FAT32 (op-052h) | 08:33 | 3.6 s | ALL 20027 MATCHED | write verify ✓; correctness ✓ |
| ENC_TO_EXFAT (op-052h) | 08:36 | 3.6 s | ALL 20027 MATCHED | write verify ✓; correctness ✓ |
| ENC_TO_FAT32 (op-052h) | 08:39 | 3.6 s | ALL 20027 MATCHED | write verify ✓; correctness ✓ |

Laptop: **fsck clean on all ten**, p8 and p9 included, and every fixture matched (`matrix/hostcheck-052-after-op-052h.log`; p1 to p6 re-hashed against `matrix/vcx` in `…-manifests.log`, because the first pass looked in `matrix/vcx-EF449`, which holds no manifests). `volume_baseline compare --metadata-only` differs from the October baseline by what earlier runs left plus a few bytes (p1 FAT 1785736 bytes, 1785703 after the 0.5.1 round; p8 55652, 55638). VC_STA_ARGON_PIM1 unlocked in 4.2 s against 3.9 s on `1bd7c9e`, +8%, over the 5% rule; the owner accepted it ("+0.3 s is ok", `matrix/accepted-052.json`). Every other partition is within 0.1 s.

### Pixel 7 Pro · Drive 1 · the #147 Unmount check · 11-11

Benchmark build `efc5aed` (= `64d220c`). Not a benchmark run: D1's plain partitions mounted by the app on attach, the two BitLocker ones by `E2E_MOUNT` (password123), then D1BLEXFAT held busy by a slow `content read` of `BENCH/MANIFEST.txt` while Unmount and Dismiss were tapped on its card. Teardown `done` 09:26:59.663, "unmounted" notification first seen 09:26:59.941. Laptop (`matrix/d1-after-px-pr1.md`): 9 of 10 CLEAN, D1BLEXFAT included; D1FAT32 dirty bit only (offset 65, 01/00; Android's mount of the plain partition), clean after `fsck.fat -a` (`verify_volume.sh`, 21325 files).

### Unlock timing only: Pixel 7 Pro and Redmi 4, 11-09

Runs that timed the unlock and stopped; no section after the mount ran, so they carry no verdict and no laptop check.

| Run | Device | Build | Partition | Unlock |
|---|---|---|---|---|
| rm-052a | Redmi 4 · Android 16 | debug `4b16c56` (standard headers first) | D5/1 VC_ATS_ARGON_PIM0 | 598.7 s (this one also ran every section: write verify ✓, correctness ✓, ALL 20902 MATCHED) |
| rm-052b | Redmi 4 | debug `a0ac127` (Argon2 at -O2 in debug; not merged) | VC_ATS_ARGON_PIM0 | 99.3 s |
| rm-052c | Redmi 4 | debug `27417bd` (an earlier version of the NEON `fill_block` commit, `e292c74` in #141) | VC_ATS_ARGON_PIM0 | 72.1 s |
| px-052b | Pixel 7 Pro · Android 17 | bench `1bd7c9e` | D5/1 VC_TS_ARGON_PIM31 | 102.7 s |
| px-052d | Pixel 7 Pro | bench `1bd7c9e` | VC_ATS_ARGON_PIM0 / VC_TWO_SHA512_PIM0 / VC_AT_ARGON_PIM1 / VC_STA_ARGON_PIM1 / VC_SA_SHA512_PIM1 / FMT_EXFAT | 19.2 / 6.6 / 4.5 / 3.9 / 3.9 / 3.6 s |
| px-052e | Pixel 7 Pro | bench `1bd7c9e` | D3 D3L4EXFAT / D3BLNTFS / D3EXT2 | 19.2 / 19.2 / 19.5 s |

`rm-052a`'s stop during p2's unlock, `px-052a` (PIM 31, stopped with no result) and `px-052c` (replaced by `px-052d` before it started) produced nothing and are not rows.

## 2026-11-09: 0.5.1 on the Pixel 7 Pro, without bigwrite

Debug APK from `27a958e`. The owner waived the three-device matrix for 0.5.1 and left bigwrite out to save time, so these runs do not exercise large writes. Sections: free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures. Debug native code is not optimised, so no timing here compares with a release build. Unlock time per partition was not logged for D1 to D4: the rule that requires it landed after these runs. For D5/1 it was read from the logcat stream afterwards and compared with the 0.5.0 run (below).

### Pixel 7 Pro · Android 17 · Drive 1 · 11-09 07:53 – 08:57

| Partition | Finished | Fixtures | Verdict |
|---|---|---|---|
| D1FAT32 | 07:57 | ALL 20995 MATCHED | write verify ✓; correctness ✓ |
| D1EXFAT | 08:02 | ALL 20963 MATCHED | write verify ✓; correctness ✓ |
| D1NTFS | 08:05 | ALL 21052 MATCHED | write verify ✓; correctness ✓ |
| D1EXT4 | 08:09 | ALL 20854 MATCHED | write verify ✓; correctness ✓ |
| D1BLEXFAT | 08:14 | ALL 20898 MATCHED | write verify ✓; correctness ✓ |
| D1BLNTFS | 08:18 | ALL 20905 MATCHED | write verify ✓; correctness ✓ |
| D1APFSCI | 08:28 | ALL 22129 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSCS | 08:37 | ALL 22024 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECI | 08:47 | ALL 21777 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECS | 08:57 | ALL 21911 MATCHED | read sections ✓; writes SKIPPED (ro) |

Laptop: **ALL CLEAN** on all ten partitions (`matrix/d1-after-px-051a.md`). The filesystem checker does not apply to the two encrypted APFS partitions, so those rest on every file matching.

### Pixel 7 Pro · Android 17 · Drive 2/2 (…EF451) · 11-09 05:38 – 07:10

| Partition | Finished | Fixtures | Verdict |
|---|---|---|---|
| D2BLFAT32 | 05:47 | ALL 20974 MATCHED | write verify ✓; correctness ✓ |
| D2VCFAT32 | 05:55 | ALL 20958 MATCHED | write verify ✓; correctness ✓ |
| D2VCEXFAT | 06:06 | ALL 20974 MATCHED | write verify ✓; correctness ✓ |
| D2VCNTFS | 06:14 | ALL 20919 MATCHED | write verify ✓; correctness ✓ |
| D2VCEXT4 | 06:23 | ALL 21071 MATCHED | write verify ✓; correctness ✓ |
| D2L1FAT32 | 06:32 | ALL 20953 MATCHED | write verify ✓; correctness ✓ |
| D2L1EXT4 | 06:41 | ALL 21024 MATCHED | write verify ✓; correctness ✓ |
| D2L2EXFAT | 06:52 | ALL 20942 MATCHED | write verify ✓; correctness ✓ |
| D2L4EXT4 | 07:01 | ALL 20888 MATCHED | write verify ✓; correctness ✓ |
| D2L4NTFS | 07:10 | ALL 20927 MATCHED | write verify ✓; correctness ✓ |

Laptop: **ALL CLEAN** on all ten partitions (`matrix/d2copy-after-px-051b.md`).

### Pixel 7 Pro · Android 17 · Drive 3 · 11-09 09:11 – 10:47

| Partition | Finished | Fixtures | Verdict |
|---|---|---|---|
| D3EXT2 | 09:15 | ALL 21821 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3EXT3 | 09:20 | ALL 21883 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3L1EXFAT | 09:32 | ALL 20929 MATCHED | write verify ✓; correctness ✓ |
| D3L1NTFS | 09:42 | ALL 20920 MATCHED | write verify ✓; correctness ✓ |
| D3L2FAT32 | 09:52 | ALL 20913 MATCHED | write verify ✓; correctness ✓ |
| D3L2NTFS | 10:03 | ALL 20925 MATCHED | write verify ✓; correctness ✓ |
| D3L2EXT4 | 10:13 | ALL 20939 MATCHED | write verify ✓; correctness ✓ |
| D3L4FAT32 | 10:24 | ALL 20972 MATCHED | write verify ✓; correctness ✓ |
| D3L4EXFAT | 10:38 | ALL 20910 MATCHED | write verify ✓; correctness ✓ |
| D3BLNTFS | 10:47 | ALL 21023 MATCHED | write verify ✓; correctness ✓ |

Laptop: **ALL CLEAN** on all ten partitions (`matrix/d3-after-px-051a.md`).

### Pixel 7 Pro · Android 17 · Drive 4 · 11-09 11:01 – 12:05

| Partition | Finished | Fixtures | Verdict |
|---|---|---|---|
| D4VCEXT2 | 11:06 | ALL 21948 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4VCEXT3 | 11:12 | ALL 21956 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L1EXT2 | 11:17 | ALL 21870 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L1EXT3 | 11:22 | ALL 21875 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L2EXT2 | 11:28 | ALL 21678 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L2EXT3 | 11:33 | ALL 21971 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L4EXT2 | 11:38 | ALL 21916 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L4EXT3 | 11:44 | ALL 21846 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4BLFAT32 | 11:54 | ALL 20918 MATCHED | write verify ✓; correctness ✓ |
| D4BLEXFAT | 12:05 | ALL 21073 MATCHED | write verify ✓; correctness ✓ |

Laptop: **ALL CLEAN** on all ten partitions (`matrix/d4-after-px-051a.md`).

### Pixel 7 Pro · Android 17 · Drive 5/1 (…EF449) · 11-09 12:43 – 15:50 · FAILED (unlock time)

| Partition | Finished | Fixtures | Verdict |
|---|---|---|---|
| VC_ATS_ARGON_PIM0 | 13:13 | ALL 20902 MATCHED | write verify ✓; correctness ✓ |
| VC_STA_ARGON_PIM1 | 13:26 | ALL 20965 MATCHED | write verify ✓; correctness ✓ |
| VC_TWO_SHA512_PIM0 | 13:31 | ALL 20962 MATCHED | write verify ✓; correctness ✓ |
| VC_AT_ARGON_PIM1 | 13:40 | ALL 20950 MATCHED | write verify ✓; correctness ✓ |
| VC_SA_SHA512_PIM1 | 13:47 | ALL 20027 MATCHED | write verify ✓; correctness ✓ |
| VC_TS_ARGON_PIM31 | 15:37 | ALL 20984 MATCHED | write verify ✓; correctness ✓ |
| FMT_EXFAT | 15:40 | ALL 20027 MATCHED | write verify ✓; correctness ✓ |
| FMT_FAT32 | 15:44 | ALL 20027 MATCHED | write verify ✓; correctness ✓ |
| ENC_TO_EXFAT | 15:47 | ALL 20027 MATCHED | write verify ✓; correctness ✓ |
| ENC_TO_FAT32 | 15:50 | ALL 20027 MATCHED | write verify ✓; correctness ✓ |

Laptop: p1 to p7, p9 and p10 fsck-clean with every fixture matched. p8 (plain FAT32) is **NOT CLEAN** by `fsck.fat -n`: the dirty bit is set and nothing else is reported. `reserved.bin` differs in 7 bytes, the first at byte 66 (0x41) and the rest FSInfo's free count, which is the vold mount at plug-in, not app damage (the same cause as Drive 5 p8 on 0.5.0). All 20027 fixtures matched. `laptop-check` itself reported p7 to p10 not clean because the matrix config points Drive 5 at `matrix/vcx` instead of `matrix/vcx-EF449`; checked again with the right manifests in `matrix/hostcheck-051-after-px-EF449-p7to10.log`. Both are in `matrix/ISSUES-051.md`.

**Unlock time fails the 5% rule.** Request to mount, from the logcat stream, against the 0.5.0 run on the same phone and drive (`cae0e9e`, `px-050a`):

| Partition | 0.5.0 | 0.5.1 |
|---|---|---|
| VC_ATS_ARGON_PIM0 | 118 s | 217 s |
| VC_STA_ARGON_PIM1 | 10 s | 17 s |
| VC_TWO_SHA512_PIM0 | 12 s | 21 s |
| VC_AT_ARGON_PIM1 | 9 s | 17 s |
| VC_SA_SHA512_PIM1 | 5 s | 5 s |
| VC_TS_ARGON_PIM31 | 732 s | 1399 s |

A mount request tries the password on every locked partition at once, and since the hidden volume work (`8e82a40`) each failed standard header is followed by a hidden header try, so a request now runs 11 key derivations where 0.5.0 ran 6. That is the likely cause; it is not proven. The owner shipped 0.5.1 with this known and will fix it afterwards. The phone's CPU clocks were also lower during this run than during the 0.5.0 one.

## 2026-11-04: Deleting a folder on real ext4 and exFAT, Galaxy Tab A9+

Not a benchmark: no sections ran. Deleting a non-empty folder through the provider failed on ext4
and exFAT, and ext4's single-file delete was unsafe on hard links and symlinks. This is the hardware
check of those fixes.

| Field | Value |
|---|---|
| Device | Samsung Galaxy Tab A9+ (SM-X210), Android 16 / One UI 8.0, arm64-v8a, over a USB-C hub |
| Drive | D5/2, serial `071C48F5FB0EF455`: p7 plain ext4, p4 VeraCrypt AES-Twofish / Argon2 / PIM 1, exFAT |
| Commit | `a186428`, clean tree, test flow `am instrument -e backup_flow delete_tree` |
| Prepared | p7 and p4 checked clean and baselined first. `delete_linux` and `delete_keep` made on p7 by Linux |

`delete_linux` held a 3,000 entry folder, 32 MiB and 5 MiB files, a hard link pair inside it, a hard
link to `delete_keep/linked.bin`, short and long symlinks, a FIFO and a 2,000 byte xattr.

| Partition | Deleted | Time | In-app |
|---|---|---|---|
| p7 ext4 | 300 small files + 32 MiB, made by the app | 12.9 s | free space back exactly |
| p7 ext4 | `delete_linux` | 143.2 s | gone, 47,108,096 bytes back, `linked.bin` hash unchanged |
| p4 exFAT | 300 small files + 32 MiB, made by the app | 11.9 s | free space back exactly |

Host check afterwards:

| Check | p7 ext4 | p4 exFAT |
|---|---|---|
| `verify_volume.sh` | e2fsck -fn CLEAN | fsck.exfat CLEAN |
| `volume_baseline.sh compare`, full | 3,005 removed, 0 added, 0 modified: only `delete_linux`'s regular files | NO CHANGE, every file and metadata region byte-identical |
| Other | `delete_keep/linked.bin` SHA-256 equals the hash taken at creation, now 1 link. 40,756 blocks and 563 inodes used before the folders were made, 42,037 and 565 now: exactly `delete_keep` and its 5 MiB file | |

p8 NTFS was also clean with `verify_volume.sh` before this run, closing the fsck half of the check
the 2026-11-02 row left open. **`restic check` was not run** on p7's `otgbk` and `fresh`: their
passwords were generated on the tablet, which no longer holds those jobs, and the E2E passwords do
not open them. Their last check is the 2026-11-01 row.

About 40 to 50 ms per file on both filesystems, so a 20,000 file folder would take around 15
minutes. `delete_keep` stays on p7.

### Commit hashes after the merge of #116

Rebase-merged, so the E2E report in the PR names the head commit `5a4aca3`, which is `84fab6c` on `main`.

| At the PR head | On `main` | Commit |
|---|---|---|
| `c0fa4a3` | `42ee43a` | Manage backups and its three buttons sit in one panel |
| `99d284a` | `26b4bb6` | Schedules is now Reminders |
| `7170765` | `3977326` | A backup's actions go in More actions; Settings rows open dialogs |
| `2a461f1` | `984fbe1` | Look for a backup's Unmount with a fresh accessibility tree |
| `1cfb2cc` | `e3d6123` | Manage backups is a card like Mount encrypted drive |
| `9aa5119` | `c31f3c8` | The frequency is a dropdown; reminders and History have Mount |
| `ab45f25` | `84a0ac3` | A repository already mounted is not mounted again |
| `fb0f5cd` | `339bdb2` | A mount flashes its card in the slider, already mounted or not |
| `5a4aca3` | `84fab6c` | Mount still opens the slider after a flash was cut short |

## 2026-11-01 — A desktop restic repository on the Galaxy Tab A9+

Not a benchmark. The `backup_mount` E2E case found that a compressed repository crashed the
app, and the E2E emulators are x86-64, so the replacement decoder was checked on ARM.

| Field | Value |
|---|---|
| Device | Samsung Galaxy Tab A9+ (SM-X210), Android 16 / One UI 8.0, arm64-v8a |
| Commit | `b1eb85b` |
| Repository | desktop restic 0.18.1, format 2, compression at its default; `restic check --read-data` clean before it was pushed |
| Location | the tablet's internal storage, `Documents/otg_desktop_repo`, then removed |
| Path | Browse for backup, the Files picker, a typed password, the card's Open Files App, Copy to… on the snapshot |
| Result | Mounted read-only with no crash, card tagged ENCRYPTED and BACKUP. `big.bin` (12 MiB, random), `repeat.txt` (2.4 MB, compresses) and `sub/note.txt`, copied out by the Files app, match the source by SHA-256, 3 of 3 |
| Mount time | about 9 s from Mount to the card, with no sign of progress but a disabled button |
| Host `fsck` | not applicable: no USB volume in this run |

The same day, with `b1eb85b`'s test on emulators: `backup_mount` passes with the host finding
the drive byte for byte unchanged, and fails when either guarded bug is put back
(`clearCallingIdentity` removed: the Files app does not list the snapshot; reads on the shared
proxy thread: "Handler must be different from the current thread").

## 2026-11-02: Backups over real USB on the Galaxy Tab A9+

Not a benchmark. The E2E emulators have no USB permission and a drive with no serial, so a real
foreground notification and sibling matching can only be seen on hardware.

| Field | Value |
|---|---|
| Device | Samsung Galaxy Tab A9+ (SM-X210), Android 16 / One UI 8.0, arm64-v8a |
| Drive | Drive 5's second copy, serial `071C48F5FB0EF455`, Partition 7, plain ext4 written by the app's Format |
| Commit | `872ab40`, test flow `am instrument -e backup_flow device`; the installed APK matches the build by SHA-256 |
| Backup | 32 MiB of random data, 37.9 s, `1 files, 32.0 MB added`; a second run stored nothing |
| Verify | `Repository OK: 2 snapshots, 21 data blobs read and verified`, 4.3 s |
| Restore | the restored file matches by SHA-256 |
| Mount | the Mount tab mounts it, and the file reads back through the provider by SHA-256 |
| Notification | the real foreground service's notification shows the run; its intent opens the dialog; Hide leaves the run going |
| Sibling | a job on a partition of this device that is not mounted asks and names what is missing, matched by serial |
| Due while mounted | a notification with Start now, Later and Not now, and no run; Not now snoozes |
| Later, screen off | 5 minutes chosen, screen off, began 300 s later |
| Corrupted | a damaged pack reads as Corrupted; Recreate makes a backup that verifies |
| Host `fsck` | **not run.** The drive is on the tablet with its owner asleep; `restic check` from the host not run either |

The same flow also passed on the commit before this one's last test fixes. Before that, attempts
stopped on the test's own mistakes, on NTFS or ext4 as the drive came up: wrong path in a mounted
snapshot, a card not refreshed, the notification shade tapped on One UI, a leftover folder. The ones
that got that far passed backup, Verify and restore. The attempts on Partition 8 (NTFS) may have
left a folder named `otg_e2e_device` there.

Found on the way, and not fixed: deleting a non-empty folder through the provider fails on ext4
with "Directory not empty".

### Commit hashes after the merge of #114

Rebase-merged, so the E2E report in the PR names the head commit `7b71d39`, which is `5ce404c` on `main`.

| At the PR head | On `main` | Commit |
|---|---|---|
| `e19bb83` | `8474456` | A slider for what is mounted; the bell for due backups; one unlock per partition |
| `d31fac7` | `8f712c2` | The top bar's drive icon opens the slider, and so does a swipe to the left |
| `7551295` | `8f14b45` | Mount backup goes straight to the Files picker; the Mount tab goes |
| `7b71d39` | `5ce404c` | A run's own prune no longer calls its new snapshot damaged |

### Commit hashes after the merge of #112

Rebase-merged, so the E2E report in the PR names the head commit `1ca3f4b`, which is `b2872aa` on `main`.

| At the PR head | On `main` | Commit |
|---|---|---|
| `5016ebb` | `1dcded1` | Two schedule columns on big screens; plainer wording |
| `ec507d1` | `0314687` | A backup mount lands on the main screen like a partition |
| `1ca3f4b` | `b2872aa` | The two-column check no longer leaves a taskbar behind |

### Commit hashes after the merge of #109

The run above cites a hash from before the rebase-merge, so this table gives both.

| At the PR head (cited) | On `main` | Commit |
|---|---|---|
| `c215476` | `32a5bcf` | From and To boxes; Mount needs its drive |
| `f6a318a` | `79d56c8` | App text reworded |
| `b9f7d64` | `9179527` | "exactly" and "automatically" restored |
| `1aa9b67` | `3acc7d2` | Ask before a USB backup; progress dialog; Corrupted; target rules |
| `872ab40` | `db67bd8` | E2E for backups and the VeraCrypt forms; the bugs they found |
| `0528657` | `dba6476` | The tablet run names its commit |
| `f20c122` | `d8c3dc3` | Notification actions fired directly in the test |

### Commit hashes after the merge of #106

The rows and reports above cite hashes from before the branch was rebased onto `main`, so this table gives both.

| Before the rebase (cited) | At the PR head | On `main` | PR | Commit |
|---|---|---|---|---|
| none | `7bbc625` | `eed1ca9` | #106 | test: fix the two unit tests CI failed on PR #106; CI installs the checkers |
| `db7d3a8` | `4e76342` | `7d60708` | #106 | docs: record the desktop restic repository on the tablet |
| `b1eb85b` | `305d284` | `886e20e` | #106 | test(e2e): backup_mount, a desktop restic repository browsed to and mounted |
| `d5bbb40` | `3b70d53` | `b482879` | #106 | fix(backup): read compressed restic repositories on Android |
| `e7fd7e6` | `6c2381a` | `f6413e6` | #106 | docs: record the tablet run of the backup screens and mounted backups |
| `21d607e` | `184742f` | `59f60a6` | #106 | fix(backup): "Last backup" follows the clock on the Schedules tab |
| `1fbeeae` | `2febcfe` | `707bd66` | #106 | fix(backup): a source that lists nothing fails the run, instead of an empty snapshot |
| `b531eae` | `ccdd716` | `a9f7fcb` | #106 | fix(backup): files can be read from a mounted backup; its card says what it is |
| `b6dc2c5` | `393de27` | `33e347a` | #106 | fix(backup): a mounted backup opens in the Files app and has its card; Create schedule, Browse for backup |
| `426ad6b` | `49f8d53` | `4c12b9c` | #106 | feat(backup): source and target ends, Plain/Incremental, Manage backups, mount a backup |
| `18e2713` | `93f01e3` | `2311028` | #106 | ui: the volume-label limit follows the chosen filesystem |
| `6589dc5` | `f848fb1` | `7e025f2` | #106 | docs: record the ext4/NTFS/LUKS2 Format and Encrypt device run |
| `57df1d0` | `356e00e` | `025c916` | #106 | feat: Format and Encrypt write ext4 and NTFS, and Encrypt creates LUKS2 |
| `c973eea` | `91072e5` | `4282eb2` | #106 | feat(format): ext4 and NTFS formatters, and a LUKS2 volume creator |
| `ac41ffd` | `d35c3f2` | `1746784` | #106 | fix(usb): a failed transfer waits a second before the drive is asked again |
| `01af1f5` | `ea03a7c` | `869906c` | #106 | ui: action labels without a trailing ellipsis |
| `d59650a` | `c5c1bf4` | `b89bb26` | #106 | fix(ui): the tablet layout no longer flips to two panes when the keyboard opens |
| `7b86f3d` | `65c5d45` | `fd15a57` | #106 | fix: a drive plugged in at the lock screen is picked up on unlock without Scan USB |
| `0f20e12` | `a231f2e` | `f8a42bd` | #106 | ui: shorter notifications dialog text |
| `570be97` | `9126197` | `37af1f6` | #106 | feat: OTG Master explains why before Android asks for notifications |
| `f942d88` | `51d7a98` | `8ea4f63` | #106 | fix: the notifications toast shows only after a refusal |
| `2791fe9` | `6d69b25` | `3e52fce` | #106 | ui: the notifications toast in the user's wording |
| `8ac02b5` | `25fd610` | `c9958b2` | #106 | feat: a toast says why notifications are asked for, alongside the question |
| `9c6f0f1` | `19fce65` | `8fe32ba` | #106 | feat: notifications are asked for at every plug-in while they are off, with the app's own dialog when Android no longer shows one |
| `6b48b3e` | `9bccf1c` | `ac0decd` | #106 | feat: a drive plugged in that Android did not open OTG Master for gets a notification to open it |
| `38d92f0` | `5585cb3` | `bf1374d` | #106 | test(e2e): tap a picker again when its menu did not open |
| `4c7bdc0` | `b7a3805` | `87d9134` | #106 | fix(ui): pickers open on the first tap after another picker was used |
| `f3d79d3` | `e7c153c` | `f814b6d` | #106 | test(e2e): save a screen when a picker's option is missing |
| `229819b` | `725a628` | `e44730a` | #106 | test(e2e): pickers in the Encrypt dialog scroll into view before they are opened |
| `41b754b` | `fbb7408` | `447c565` | #106 | fix: a USB plug-in no longer opens a second copy of the app over a dialog |
| `a8482a5` | `b96db72` | `a6c3218` | #106 | fix: a notifications question closed unanswered is asked again, and mounts wait while it is open |
| `5311c48` | `4abf21d` | `e8a09af` | #106 | fix: a drive plugged in at the lock screen waits for unlock; notifications asked before the first mount |
| `3d2310b` | `55636ce` | `2b04fba` | #106 | ui(recovery): scan progress with Stop, why nothing was found, type filters, PDF thumbnails |
| `eee357f` | `07e9221` | `089ea3c` | #106 | ui(recovery): full screen, Select all / Select none, and photo thumbnails |
| `7aeeaac` | `ce9a562` | `de3a118` | #106 | feat: password fields work with password managers; Compose 1.8 for autofill |
| `9a5e7f5` | `f84912d` | `c27e855` | #106 | feat(encrypt): confirm the PIM; clear only the encrypted partition's credentials |
| `1a3bc04` | `494322a` | `b3e4a33` | #106 | feat(log): USB permission says what is pending: asked for which device, still waiting, granted after how long, denied, or unplugged unanswered |

## 2026-11-01 — Backup screens and mounted backups: D5/2 on the Galaxy Tab A9+

Device: Samsung Galaxy Tab A9+ (SM-X210), Android 16 / One UI 8.0, over a USB-C hub with its
power supply unplugged. Drive: D5/2 (PNY USB 3.2.1 FD, serial 071C48F5FB0EF455), p7 ext4 and
p8 NTFS, plain. Not a benchmark run: the app's own screens, driven over adb, source folder of 5
files (20.3 MiB random, a 0-byte file, a nested folder). Each build was committed, built and
installed before its row. `4672e6d` was then amended to `1fbeeae`, which changes only the wording
of the failure message: its APK is kept as `matrix/apk-050all-4672e6d.apk`.

| APK | What ran | In-app | Checked |
|---|---|---|---|
| `426ad6b` | Incremental, phone folder → p7 | success, 4 files, 20.3 MB | below |
| `426ad6b` | Mount the backup, open in Files | **"Can't load content"**; no card on the main screen | fixed in `b6dc2c5` |
| `b6dc2c5` | Browse: p7 root, then p7/otgbk | "No backups found at this location."; mounted with the saved password | |
| `b6dc2c5` | Copy a.bin out of the mount | **"Couldn't copy 1 item"**, sendfile EBADF | fixed in `b531eae` |
| `b531eae` | The same copy | 20,971,520 bytes in about 3 s | SHA-256 equals the source |
| `b531eae` | Unmount from the card | card gone | |
| `b531eae` | Create schedule, swap, Plain, p7/otgbk → phone | success, 6 files | 5 of 5 hash-named files equal their SHA-256 |
| `b531eae` | Check on the incremental job | Repository OK | |
| `b531eae` | Back up now, 5 files in the source | **success, 0 files, 331 B: empty snapshot `089fe875`** | empty in the mount and in restic; see below |
| `b531eae` | Plain again, phone target listed empty | failed, `provider created 'plainbk (1)'`; the stray folder was removed | the same fault |
| `4672e6d` | Back up now, fault live, twice | failed, "listed no files", still 2 snapshots | the guard |
| `4672e6d` | New job on the same folder, then the old job | success, 5 files each; old job 2.1 KB added | fault gone by 09:01 |
| `1fbeeae` | After 15 idle minutes, screen on | success, 5 files, 0 B added | no fault |
| `1fbeeae` | Restore newest → p7 | finished | 5 of 5 files equal the source, by SHA-256 |
| `1fbeeae` | Browse a repository with no job | wrong password: "That password does not open this backup."; right one mounted | |
| `1fbeeae` | Unplug with a backup mounted, Schedules on screen | backup, p7, p8 unmounted; Create schedule disabled, "No devices mounted to create a backup schedule" | |

The fault: from 08:51 to 08:59 ExternalStorageProvider logged "Error in checking file equality
check", NoSuchFileException: /storage/emulated, from isRestrictedPath, then FileSystemProvider
"Queried directory ... is hidden", and returned an empty list with no error. The files were on
disk and the folder grant intact. Force-stopping the provider did not clear it; the Files picker
listed the same folder at 09:00; it was gone by 09:01. What starts and ends it is not known. A
screen-off scheduled run was not tried.

Host check afterwards (read-only; p7 mounted `ro,noload`): `verify_volume.sh` p7 e2fsck -fn CLEAN,
p8 ntfsfix -n + ntfs_check CLEAN. `restic check --read-data` (0.18.1) no errors on both
repositories (3 and 2 snapshots). `restic restore latest` on the laptop: 5 of 5 files equal the
source. `089fe875` lists only its top folder. volume_baseline was not compared: these partitions
were reformatted on 10-31 and have no baseline since.

## 2026-10-31 — Format and Encrypt write ext4, NTFS and LUKS2: D5/2 on the Galaxy Tab A9+

Device: Samsung Galaxy Tab A9+ (SM-X210), Android 16 / One UI 8.0, over a USB-C hub.
Drive: D5/2 (PNY USB 3.2.1 FD, serial 071C48F5FB0EF455), its four 2 GiB Format/Encrypt
partitions. APK `57df1d0` (the build the E2E run below used), installed before the run.
Each operation was driven through the app's own screens (More actions → Format/Encrypt →
ERASE), quick, then the new volume was opened in the Files app and a folder created on it.
The encrypted ones were unlocked with the new password first and unmounted at the end; the
plain ones were removed by unplugging. Host check afterwards with `verify_volume.sh` (read-only).

| Partition | Before | Operation | In-app | Host check |
|---|---|---|---|---|
| p7 FMT_EXFAT | exFAT | Format → ext4, quick | mounted, `device_check_ext4` created | e2fsck -fn CLEAN, 12 inodes (11 reserved + the folder) |
| p8 FMT_FAT32 | FAT32 | Format → NTFS, quick | mounted, `device_check_ntfs` created | ntfsfix -n + ntfs_check CLEAN |
| p9 ENC_TO_EXFAT | FAT32 | Encrypt → LUKS2 (AES-XTS, Argon2id), ext4 inside, quick, 28 s | unlocked (Argon2id 10 s), `device_check_luks2` created | opened by cryptsetup/dm-crypt; e2fsck -fn CLEAN, 12 inodes |
| p10 ENC_TO_FAT32 | exFAT | Encrypt → VeraCrypt AES / SHA-512, NTFS inside, quick, 61 s | unlocked, `device_check_vc_ntfs` created | opened by VeraCrypt (PIM 0); ntfsfix -n + ntfs_check CLEAN |

E2E on the emulators at the same commit: `v0.4.2-73-g57df1d0`, 10 of 10 passed, 0 flaky,
all host-verified — format_plain_ext4, format_plain_ntfs, encrypt_plain_ext4 (VeraCrypt +
NTFS), encrypt_plain_ntfs (VeraCrypt + ext4), encrypt_luks2_ext4 (cryptsetup opened it),
format_vc_exfat, encrypt_plain_exfat, m_luks1_exfat, m_luks2_ext4, m_luks2_4k_ntfs (the
last three after LUKS2 unlocking moved to the vendored Argon2id).

## 2026-10-30 — another phone over MTP (M30 with the realme attached)

Galaxy M30 (Android 10), the 0.5.0 build `b3b79f8`, then `a9fc0a2`, with a realme 8 (RMX3085, Android 13)
attached by OTG cable, unlocked, in File transfer mode. Its one USB interface is class 6/1/1 ("MTP").

- `f3c52d4` asked for permission and then handed the device to the mass-storage opener, which found no
  interface and logged only "Could not open RawBlockDevice via libaums." Fixed in `b3b79f8`: an MTP device goes
  to the MTP path after the grant, and every device the opener skips or fails is logged with its reason.
- `b3b79f8`: "Mounted realme RMX3085 over MTP, read-only: Internal shared storage", 108.2 GB with used and
  free space as the realme reports them. The Files app listed the storage's folders and DCIM/Camera through
  OTG Master's provider, and a 3.54 MB photo opened in full, which reads the whole file with
  GetPartialObject64. No error in the app's log.
- `a9fc0a2`: the card offers Open Files App only.

---

## 2026-10-30 — first device backups: restic repository written by the app, checked by restic

Galaxy M30 (Android 10), Drive 5 (…EF449), the debug build `cf31657`/`546f4a2` of `feat/restic`, driven by
the debug `RUN_BACKUP` broadcast (bench/BackupTestReceiver). Source: `BENCH/edge` on the plain exFAT partition
ENC2EXFAT (22 fixture files, 67.2 MiB, including a 64 MiB file of zeros). Destination: the folder `restic-test`
on the plain FAT32 partition FMT_FAT32, through the app's own DocumentsProvider.

| Step | Result |
|---|---|
| First backup | SUCCESS: 22 files, 3.7 MB added (the zeros deduplicate), snapshot `43e6de35` |
| Second backup, nothing changed | SUCCESS: 22 files, 16.6 KB added (tree blobs only; the parent snapshot let every file be skipped unread) |
| Check, reading all data | Repository OK: 2 snapshots, 22 data blobs read and verified |
| Restore of the newest snapshot to `restic-test-restored` on the same partition | SUCCESS: 22 files, 67.2 MB |

On the laptop, the repository folder and the restored folder were copied off the drive by the debug export (a
whole-partition dump over Wi-Fi adb ran at 0.4 MB/s and was abandoned) and checked with restic 0.18.1:
`snapshots` lists both, with the job's tags and path `/edge`; `check --read-data` finds no errors; `restore latest`
gives the same 22 files, byte for byte, as the app's own restore. Host fsck of FMT_FAT32 is pending with Drive 5's
next read-back.
## 2026-10-30 — the USB pipelining A/B, the write lost after a reset, and the write-replay fix (V25)

OnePlus 7 (Android 16), Drive 2, `start_run.sh` with the matrix credentials, one partition per run. Each report's
`build:` line was checked against the APK installed before the run. Builds:

- **`e68f230`** (`perf/usb-pipeline`, not merged): `PrefetchingBlockDevice`, a read-ahead that overlaps the next USB
  read with the app's work, switched by the `pipeline` bench extra (off/on), plus the V24 phase timers.
- **`066daaf`, `92d3b6e`** (`fix/write-replay`): the replay of the last 1 MiB written after any reset (V25);
  `92d3b6e` reuses the window's buffers instead of allocating one per write.
- **`6bd4eb1`**: the control for the A/B, the published `test-usbfix-6bd4eb1` (#93 + #96's first commit).

"Failed attempts" counts libaums' `Could not read/write` lines in the run's logcat.

| Partition | Build | Sections | seq read 128 KiB (MB/s) | bigwrite write / read-back (MB/s) | Verdict | Failed attempts | Host check |
|---|---|---|---|---|---|---|---|
| D2VCEXFAT | `e68f230`, pipeline off | seq, bigwrite | 24.73 | 7.55 / 22.62 | ALL PASSED | 18 | ALL CLEAN except this partition's big.bin, from run 4 below (09:22) |
| D2VCEXFAT | `e68f230`, pipeline on | seq, bigwrite | 25.93 | 7.56 / 20.50 | ALL PASSED | 19 | as above |
| D2VCEXFAT | `e68f230`, pipeline off | seq, bigwrite | 22.65 | 7.58 / 22.64 | ALL PASSED | 18 | as above |
| D2VCEXFAT | `e68f230`, pipeline on | seq, bigwrite | 29.12 | 6.95 / — | **FAILED: big.bin DIFFERS at byte 44,732,416** | 43 | **D2VCEXFAT FAILED**: big.bin wrong in one sector (fsck clean); the other 9 partitions CLEAN |
| D2VCFAT32 | `066daaf` | bigwrite | — | 4.41 / 11.19 | ALL PASSED | 0 | Drive 2 CLEAN (17:20 read-back) |
| D2VCEXFAT | `066daaf` | bigwrite | — | 4.15 / 10.49 | ALL PASSED | 0 | Drive 2 CLEAN |
| D2VCFAT32 | `066daaf` | write, correct, fixtures, bigwrite | — | 4.53 / 11.26 | ALL PASSED | 0 | Drive 2 CLEAN |
| D2VCEXFAT | `6bd4eb1` (A/B control) | bigwrite | — | 4.22 / 10.58 | ALL PASSED | 0 | Drive 2 CLEAN |
| D2VCEXFAT | `92d3b6e` (A/B fix) | bigwrite | — | 4.35 / 10.95 | ALL PASSED | 0 | Drive 2 CLEAN |
| D2VCEXFAT | `6bd4eb1` (A/B control) | bigwrite | — | 4.42 / 10.59 | ALL PASSED | 0 | Drive 2 CLEAN |
| D2VCEXFAT | `92d3b6e` (A/B fix) | bigwrite | — | 4.34 / 10.53 | ALL PASSED | 0 | Drive 2 CLEAN |

**Pipelining: not merged.** Sequential reads rose 5–20% with the prefetch on (25.93 and 29.12 against 24.73 and
22.65), inconsistently, and the bigwrite read-back fell about 9%. The phase timers put USB gaps at 71.4% of read wall
time with it and 71.5% without, so it overlapped almost nothing. A second reader of the device is a concurrency risk
for a gain that small, and correctness comes first. The next speed lead is the app's per-chunk CPU cost, about 1.9 ms
per 64 KiB.

**Run 4's mismatch is a drive losing an acknowledged write after a reset, and it is not new.** The host read-back
(`d2-verify-pipe`, 09:22) found `BENCH_BIG/big.bin` wrong in exactly one 512-byte sector at file offset 44,732,416;
fsck clean, every neighbouring sector identical to that morning's copy. That sector, LBA 17,607,920, was all zeros on
the drive. At 08:52:12 a 64 KiB write at block 17,607,921 failed, and libaums sent its Bulk-Only reset six times before
the app's recovery retried it. Block 17,607,920 was written and confirmed by the command before; it starts the 4 KiB
unit holding the failed write's first seven blocks, and the drive lost the whole unit. The retry rewrote the failed
write's blocks, and nothing rewrote the one before. The prefetch only reads, and the sector matches no data the app
produced. 0.4.2 retries the same way. The fix (`066daaf`, V25) writes the last 1 MiB again after any reset;
`WriteReplayTest` reproduces the loss and fails 4 of 5 cases without it.

**The fix costs no speed.** The four A/B runs alternate builds on the same partition: 4.22 and 4.42 MB/s without it,
4.35 and 4.34 with it; read-back 10.58/10.59 against 10.95/10.53. No reset happened in them, so no replay ran. That
day the phone wrote at about 4.3 MB/s on every build, against 7.5 that morning, and read back at half speed too, so
the drop is the phone or its link: the control build was as slow.

Laptop, 10-30 17:20 (`d2-verify-1030b`), after every run above and the `7148f3c` check: all 10 partitions checker
clean, every file matched, every bigwrite file and tree intact, D2VCEXFAT's big.bin included (a later run
rewrote it). The verifier marks D2VCEXFAT not clean for one reason only: `BENCH/file with spaces.txt`, below.

The run-4 sector stays damaged until a run rewrites big.bin; the later runs on D2VCEXFAT did. D2VCEXFAT also has the
file `BENCH/file with spaces.txt`, copied there in the `6bd4eb1` smoke test, which the verifier reports as unexplained.

### Commit hashes after the merge of #93

| On the branch (cited) | On `main` | PR | Commit |
|---|---|---|---|
| `ea69d7b` | `be05e84` | #93 | fix: a drive the USB transfer leaves stuck is reset, not retried into (#88, #71) |
| `9978050` | `3f095ee` | #93 | fix(usb): retry at the same size after a port reset; every recovery step in the app's log |
| `4b05bad` | `0251b00` | #93 | fix(usb): any failure is retried once at the same size before the size is blamed |
| `36c0065` | `4bf80c2` | #93 | fix(usb): keep a lowered transfer size only when the drive needed a port reset |
| `4eae31e` | `4712685` | #93 | docs: record the #93/#96 device runs and the V22 phase timers; hash table for #82 |

### Commit hashes after the merge of #96

| On the branch (cited) | On `main` | PR | Commit |
|---|---|---|---|
| `d055cb1` (`6bd4eb1` before the rebase onto `main`) | `e4afba6` | #96 | fix(usb): drives over 2 TiB open and are addressed with 16-byte SCSI commands (#87) |
| `2beb34e` | `1bb18aa` | #96 | fix(usb): ask READ CAPACITY(10) again before believing 0xFFFFFFFF (#87) |
| `7148f3c` | `069d7a6` | #96 | fix(log): a mount that fails says why: libexfat's messages and swallowed exceptions (#98) |
| `573aea6` | `0ce2fb6` | #96 | docs: record Drive 5 on 6bd4eb1 (M30, realme) and the 7148f3c device checks |

### Commit hashes after the merge of #99

| On the branch (cited) | On `main` | PR | Commit |
|---|---|---|---|
| `69cafee` (`066daaf` before the rebase onto `main`) | `1a9f5ec` | #99 | fix(usb): write the last 1 MiB again after any reset, so a drive cannot silently drop acknowledged writes (libaums V25) |
| `4864b3d` (`92d3b6e`) | `5d562a5` | #99 | perf(usb): reuse the replay window's buffers instead of allocating one per write |
| `1e09561` | `1bc28dd` | #99 | docs: record the pipelining A/B, the lost-write root cause and the write-replay A/B; hash table for #93 |

### Commit hashes after the merge of #100

| On the branch (cited) | On `main` | PR | Commit |
|---|---|---|---|
| `f7a9dce` | `bb58b42` | #100 | test(e2e): click the disconnect history again when the click expanded nothing |
| `18d7a2e` | `d9696ce` | #100 | feat(log): say why each partition a scan found was neither mounted nor offered |
| `d783722` | `c38a7db` | #100 | feat(report): USB lines that scrolled out of the log still reach Report issue |
| `d9d8c73` | `6e2d7c2` | #100 | feat(encrypt): the new volume is unlocked with its password before it is used, not mounted with the key in memory |
| `cf2f7c4` | `3369cf4` | #100 | feat: Format and Encrypt run in the foreground, with progress and a result in notifications |
| `8f47095` | `6863756` | #100 | ui: the More actions list takes its button's colours and text size |
| `1bf7a4e` | `8db87b2` | #100 | feat(log): 200 time-stamped lines with repeats folded, every failure's reason, and all of it in Report issue |
| `97ffd5e` | `584d5c4` | #100 | docs: hash table for #99; changelog for everything since v0.4.2 on this branch |

---

## 2026-10-22, 10-29 and 10-30 — USB recovery for #88/#71 and the 2 TB fix for #87 (#93, #96), and the V22 phase timers

Each run used `regress_chain.sh` (Drives 2 and 3) or `sequence_runs.sh` (Drive 5) → `start_run.sh` with the "full"
section set and the matrix credentials. Each report's `build:` line was checked against the APK installed
before the run. Builds:

- **`31acb7f`:** #93 and #96 before #93's last commit. It has the reset, probe, quirks and same-size retry, but a
  lowered size was still remembered without a port reset.
- **`6275ed9`, `6bd4eb1`:** all of #93 and #96. They differ only in versionName ("0.4.3" vs "0.4.2") and
  AGENTS.md text: `git diff --stat 6275ed9 6bd4eb1` touches nothing else. Rebased onto `main`, the
  code is the same, as #96's commit on top of this one. `6bd4eb1` is the build published as the `test-usbfix-6bd4eb1` pre-release.

"Failed attempts" counts libaums' `Could not read/write` retries in the run's logcat. Each was recovered,
because every run below completed all its sections.

| Device | Partition | Build | Sections | bigwrite write / read-back (MB/s) | Fixtures | Failed attempts, recovery | Host check |
|---|---|---|---|---|---|---|---|
| OnePlus 7 (Android 16) | D2VCFAT32 | `31acb7f` | full, all ✓ | 6.33 / 24.33 | ALL 20958 MATCHED | 16; one read failed twice at 120 KiB → 60 KiB **and remembered** (the bug `4b05bad`/`36c0065` fix) | Drive 2 ALL CLEAN |
| OnePlus 7 | D2VCFAT32 | `6275ed9` | full, all ✓ | 7.44 / 24.31 | ALL 20958 MATCHED | 16; one write failed twice at 120 KiB → 60 KiB for the session, not remembered | Drive 2 ALL CLEAN |
| OnePlus 7 | D2L1EXT4 | `6275ed9` | full, all ✓ | 5.22 / 22.53 | ALL 21024 MATCHED | 23; two same-size retries, one → 60 KiB | Drive 2 ALL CLEAN (e2fsck clean) |
| OnePlus 7 | D2VCFAT32 | 0.4.2 `6e281db` (A/B) | full, all ✓ | 7.77 / 25.14 | ALL 20958 MATCHED | 12; 1 step-down (0.4.2's bare step-down) | Drive 2 ALL CLEAN |
| Samsung M30 (Android 10) | D3L1EXFAT | `6275ed9` | full, all ✓ | 3.63 / 9.06 | ALL 20929 MATCHED | 0 | Drive 3 ALL CLEAN |
| Samsung M30 | D3L4EXFAT | `6275ed9` | full, all ✓ | 2.49 / 9.18 | ALL 20910 MATCHED | 0 | Drive 3 ALL CLEAN |
| Samsung M30 | D5 p1 VC_ATS_ARGON_PIM0 (…EF449) | `6bd4eb1` | full, all ✓ | 1.94 / 2.59 | ALL 20902 MATCHED | 0 | EF449 CLEAN (10-30) |
| Samsung M30 | D5 p2 VC_STA_ARGON_PIM1 (…EF449) | `6bd4eb1` | full, all ✓ | 1.37 / 2.82 | ALL 20965 MATCHED | 0 | EF449 CLEAN (10-30) |
| Samsung M30 | D5 p3 VC_TWO_SHA512_PIM0 (…EF449) | `6bd4eb1` | full, all ✓ | 2.01 / 8.82 | ALL 20962 MATCHED | 11; one 120 KiB write gave up, the drive answered, and the same-size retry went through | EF449 CLEAN (10-30) |
| Samsung M30 | D5 p4 VC_AT_ARGON_PIM1 (…EF449) | `6bd4eb1` | full, all ✓ | 2.59 / 6.22 | ALL 20950 MATCHED | 0 | EF449 CLEAN (10-30) |
| Samsung M30 | D5 p5 VC_SA_SHA512_PIM1 (…EF449) | `6bd4eb1` | full, all ✓ | 2.15 / 3.27 | ALL 20027 MATCHED | 0 | EF449 CLEAN (10-30) |
| Samsung M30 | D5 p6 VC_TS_ARGON_PIM31 (…EF449) | `6bd4eb1` | full, all ✓ | 1.52 / 3.22 | ALL 20984 MATCHED | 0 | EF449 CLEAN (10-30) |
| realme 8 (RMX3085, Android 13, Realme UI 4.0) | D5 p1 VC_ATS_ARGON_PIM0 (…EF455) | `6bd4eb1` | full, all ✓ | 2.58 / 3.65 | ALL 20902 MATCHED | 23; a 64 KiB read at block 100665344 (partition 7's start, auto-mounted) failed twice → 32 KiB for the session | EF455 CLEAN except FMT_FAT32 (an Android mount, below) |
| realme 8 | D5 p2 VC_STA_ARGON_PIM1 (…EF455) | `6bd4eb1` | full, all ✓ | 1.74 / 3.84 | ALL 20965 MATCHED | 36; a 120 KiB read and a 60 KiB write each failed twice and were stepped down for the session | EF455 CLEAN except FMT_FAT32 (an Android mount, below) |
| realme 8 | D5 p3 VC_TWO_SHA512_PIM0 (…EF455) | `6bd4eb1` | full, all ✓ | 1.78 / 7.92 | ALL 20962 MATCHED | 73; five writes (60 and 120 KiB) gave up, each recovered by a same-size retry after the drive answered | EF455 CLEAN except FMT_FAT32 (an Android mount, below) |
| realme 8 | D5 p4 VC_AT_ARGON_PIM1 (…EF455) | `6bd4eb1` | full, all ✓ | 2.63 / 7.55 | ALL 20950 MATCHED | 23; one 64 KiB write failed twice → stepped down; one read recovered at the same size | EF455 CLEAN except FMT_FAT32 (an Android mount, below) |
| realme 8 | D5 p5 VC_SA_SHA512_PIM1 (…EF455) | `6bd4eb1` | full, all ✓ | 2.48 / 4.36 | ALL 20915 MATCHED | 66; six writes (60–120 KiB) gave up, five recovered by a same-size retry | EF455 CLEAN except FMT_FAT32 (an Android mount, below) |
| realme 8 | D5 p6 VC_TS_ARGON_PIM31 (…EF455) | `6bd4eb1` | full, all ✓ | 2.04 / 4.43 | ALL 20984 MATCHED | 32; a 64 KiB read failed twice → 32 KiB; two reads recovered at the same size | EF455 CLEAN except FMT_FAT32 (an Android mount, below) |

What these show:

- **On the OnePlus, the retries come from the phone, not the change.** 0.4.2 retried 12 times on the same partition.
  The PR build retries a similar number and recovers them the same way. Write speed is within run-to-run spread:
  7.44 vs 7.77 MB/s.
- **The M30 on Drive 3 and Drive 5 had no failed transfers at all.** On 0.4.2 it lost both Drive 3 exFAT partitions in
  the bigwrite, and broke with USB read/write failures in every Drive 5 attempt (10-18 to 10-22, the section
  below). One clean night doesn't prove those dropouts are gone, but they didn't happen.
- **The realme run is the first on that phone to complete** (#71's OnePlus CPH2585 is an OPPO-family phone, like the realme). Its one stuck
  read was recovered by a same-size retry and then a step-down, with no reset needed.
- **No drive went dead on any of these runs, so `USBDEVFS_RESET` has still run only in unit tests.**

Drive 5 finished on both phones on 10-30, every partition with all sections passing. The realme's runs recovered
between 23 and 73 failed transfers each, many of them writes. The write-loss mechanism found on 10-30 (a Reset Recovery
after a failed write can lose a 4 KiB unit the drive had already acknowledged, `fix/write-replay`) applies to those
writes, and bigwrite and fixtures sample only part of the volume. So **the host checks of both Drive 5 sticks are the
result that counts here**.

Laptop, 10-30 20:00 (`hostcheck_d5.sh`, all 10 partitions of each stick): **EF449 (M30) is clean**, every checker
clean and every fixture hash matching, the FAT32 partition the first device backups wrote to included. **EF455
(realme) is clean on 9 of 10**, every fixture hash matching on all 10. Its FMT_FAT32 checker exits 1 for a dirty
bit set in the primary boot sector only, FATs out of step and a free-cluster count one off, with a `LOST.DIR`
created 10-29 23:01, when the stick went into the realme. That is Android's own storage service mounting a FAT32
partition with the kernel's vfat (it creates `LOST.DIR`) and the stick leaving without an eject; OTG Master
creates no `LOST.DIR` and writes no dirty bit. The data is intact. Metadata compares against the baselines show
the changes the runs' writes explain.

Laptop, 10-30: Drive 2 (all 10 partitions) and Drive 3 (all 10) read back with `read_matrix_drive.sh` and
`verify_matrix_drive.py`. Both are **ALL CLEAN**: checker clean, every file matched, every bigwrite and tree intact.

After the Drive 2 read-back, the published minified APK (`6bd4eb1`, R8) was smoke-tested on the OnePlus with
Drive 2. D2VCFAT32 opened read-only (a read-only choice saved for that partition on this phone). D2VCEXFAT opened
read-write. The Files app browsed `BENCH/edge`, opened `file with spaces.txt` ("Hello World", the manifest's hash),
and copied it into `BENCH/`, where it read back. That copy is the one change Drive 2's next host check should
report on D2VCEXFAT.

**V22 phase timers, `feature/async-usbfs` `a52d526`, 10-22, OnePlus 7, bigwrite only:**

| Partition | bigwrite write / read-back (MB/s) | Write: data / CSW wait / gaps, share of wall time | Result |
|---|---|---|---|
| D2VCFAT32 | 6.91 / 23.35 | 10.8% / 55.6% / 30.2% (33,202 commands, 65 KiB each) | ALL PASSED after remount |
| D2VCEXFAT | 7.89 / 24.12 | 12.4% / 31.7% / 41.4% (19,509 commands, 110 KiB each) | ALL PASSED after remount |

Data moves at 67 MB/s while the drive is taking it, and the drive's CSW wait is most of a write. So async URBs could
save at most the CBW and data phases, ~2% of writes, and ~6% of reads, whose gaps are 74–75% of wall time. Overlapping
the app's own work (cache, crypto, filesystem) with the transfer could save up to ~40%. Those numbers come from these
two runs. Host check: Drive 2's 10-30 read-back above came after these runs and the #93 runs, and is ALL CLEAN.

**`7148f3c` (#96's head: the READ CAPACITY(10) re-ask, V26, and the libexfat messages, E3), 10-30:**

- OnePlus 7, D2VCEXFAT, sections `free,write,correct,fixtures`: the drive opened and all six Drive 2 partitions
  mounted on the new init path. `write verify` ALL PASSED and `correctness` ALL PASSED. The 16 MiB write section ran
  at 0.18 MB/s, the bottom of that section's 0.20–1.51 MB/s range on earlier runs, on a day this phone's bigwrite ran
  at about half its usual speed on every build (the A/B in `fix/write-replay`). The phone left the network at 14:45
  during `fixtures` (16,000 entries matched by then), so the run did not complete and has no row. No `exFAT (…)` line
  appeared: a clean volume has nothing to report, and libexfat's routine reference-count warnings stay out of the
  log while in use, as intended. Host check of D2VCEXFAT: pending, with Drive 2's next read-back.
- Galaxy M30, Drive 5, the published minified APK (`test-diag-7148f3c`): the drive opened (`Initialized LUN 0:
  blocks=121145344`) and its plain exFAT and FAT32 partitions auto-mounted read-write. The minified build has no
  benchmark receiver, so this is a smoke test, not a run.

Not completed, so no result: OnePlus D2VCFAT32 on `d133498` (stopped in the read sections, to rebuild with the
same-size retry); the start of D2L1EXT4 on `31acb7f` (stopped to move to `6275ed9`).

### Commit hashes after the merge of #82

| On the branch (cited) | On `main` | PR | Commit |
|---|---|---|---|
| `d52add3` | `cae7d2b` | #82 | chore: bump version to 0.4.3 (49) |
| `2cfa3a9` | `f615e4e` | #82 | docs: hash table for #81, the v0.4.2 records |
| `19c13f8` | `01b1f3f` | #82 | chore: keep versionName 0.4.2 until the next tag; the rule checks versionCode |

#93 and #96 were rebased from `19c13f8` onto `01b1f3f`. Those two commits have the same tree, so `d4fa8e2` → `36c0065`
is the same code, and so is `6bd4eb1` → #96's rebased commit.

---

## 2026-10-18 (night) to 2026-10-22 — the 0.4.2 release matrix on `6e281db` (= `de98da6`)

The matrix restarted on the final 0.4.2 tree once #74–#78 were in. Every report below says
`build: 0.4.2 (48) commit 6e281db`, checked against the APK installed before each drive; `6e281db`
is #78's head and landed on `main` as `de98da6` with an identical tree (hash table in the section
below). Same procedure as the round below: one partition per run via `sequence_runs.sh` →
`start_run.sh`, the "full" section set, password123 / PIM 1 / AES / SHA-512 unless the partition
says otherwise (Drive 5 partitions carry their own cipher, KDF and PIM). After each drive's runs
it went to the laptop: `read_matrix_drive.sh` + `verify_matrix_drive.py` (Drives 1–4), or
`verify_volume.sh` + manifest hashes per partition (Drive 5, `hostcheck_d5.sh`).

Devices: **Pixel 7 Pro** (Android 17, SDK 37), **OnePlus 7** (GM1901, LineageOS 23.2, Android 16),
**Samsung M30** (SM-M305F, Android 10). Drive 5 exists twice: the original (…EF449) and a copy
built from the same script (…EF455).

| | Drive 1 | Drive 2 | Drive 3 | Drive 4 | Drive 5 |
|---|---|---|---|---|---|
| Pixel 7 Pro | 10/10 ✓ · host: D1FAT32 NOT CLEAN (vold, below) | 10/10 ✓ · ALL CLEAN | 10/10 ✓ · ALL CLEAN | 10/10 ✓ · ALL CLEAN | 10/10 ✓ (…EF455) · ALL CLEAN |
| OnePlus 7 | 10/10 ✓ · ALL CLEAN | 10/10 ✓ · ALL CLEAN | 10/10 ✓ · ALL CLEAN | 10/10 ✓ · ALL CLEAN | 10/10 ✓ (…EF449, p10 rerun) · ALL CLEAN |
| Samsung M30 | 10/10 ✓ (D1EXT4 rerun) · ALL CLEAN | 10/10 ✓ · ALL CLEAN | 10/10 ✓ (two reruns) · ALL CLEAN | not run | **FAILED** — 2 partitions passed, then USB dropouts (below) |

### Pixel 7 Pro · Drive 1 · 10-20 07:21 – 09:34

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D1FAT32 | 07:34 | 8.17 / 35.75 | ALL 20995 MATCHED | all ✓ |
| D1EXFAT | 07:45 | 9.38 / 38.46 | ALL 20963 MATCHED | all ✓ |
| D1NTFS | 08:05 | 3.16 / 35.27 | ALL 21052 MATCHED | all ✓ |
| D1EXT4 | 08:18 | 6.17 / 41.87 | ALL 20854 MATCHED | all ✓ |
| D1BLEXFAT | 08:32 | 6.61 / 27.22 | ALL 20898 MATCHED | all ✓ |
| D1BLNTFS | 08:55 | 2.81 / 27.99 | ALL 20905 MATCHED | all ✓ |
| D1APFSCI | 09:05 | — | ALL 22129 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSCS | 09:14 | — | ALL 22024 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECI | 09:24 | — | ALL 21777 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECS | 09:34 | — | ALL 21911 MATCHED | read sections ✓; writes SKIPPED (ro) |
Laptop: 9 of 10 CLEAN. **D1FAT32 NOT CLEAN**: dirty bit set, boot sector and backup differ at
offset 65 (01/00 — the volume-dirty flag), free-cluster summary off by one (83612 vs 83611).
Every fixture and the big write matched. The Pixel's vold mounts a plain FAT32 partition with the
kernel's own vfat driver as soon as the drive is attached, which sets that flag; the drive was
pulled with vold's mount still up. The app's own writes go through its own driver, and the same
partition was clean after the OnePlus and M30 runs. Repaired with `fsck.fat -a` (the user), clean.

### Pixel 7 Pro · Drive 2 · 10-19 07:19 – 10:35

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D2VCFAT32 | 07:35 | 6.72 / 25.32 | ALL 20958 MATCHED | all ✓ |
| D2VCEXFAT | 07:53 | 7.32 / 26.74 | ALL 20974 MATCHED | all ✓ |
| D2VCNTFS | 08:21 | 2.76 / 26.33 | ALL 20919 MATCHED | all ✓ |
| D2VCEXT4 | 08:39 | 5.46 / 28.56 | ALL 21071 MATCHED | all ✓ |
| D2L1FAT32 | 08:55 | 7.05 / 27.62 | ALL 20953 MATCHED | all ✓ |
| D2L1EXT4 | 09:14 | 5.28 / 28.01 | ALL 21024 MATCHED | all ✓ |
| D2L2EXFAT | 09:32 | 7.47 / 26.29 | ALL 20942 MATCHED | all ✓ |
| D2L4EXT4 | 09:51 | 5.08 / 29.13 | ALL 20888 MATCHED | all ✓ |
| D2L4NTFS | 10:18 | 2.72 / 27.55 | ALL 20927 MATCHED | all ✓ |
| D2BLFAT32 | 10:35 | 5.88 / 28.93 | ALL 20974 MATCHED | all ✓ |
Laptop: ALL CLEAN.

### Pixel 7 Pro · Drive 3 · 10-19 19:16 – 22:33

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D3EXT2 | 19:21 | — | ALL 21821 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3EXT3 | 19:25 | — | ALL 21883 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3L1EXFAT | 19:44 | 7.47 / 26.14 | ALL 20929 MATCHED | all ✓ |
| D3L1NTFS | 20:11 | 2.83 / 26.90 | ALL 20920 MATCHED | all ✓ |
| D3L2FAT32 | 20:29 | 7.00 / 28.68 | ALL 20913 MATCHED | all ✓ |
| D3L2NTFS | 20:59 | 2.62 / 25.62 | ALL 20925 MATCHED | all ✓ |
| D3L2EXT4 | 21:18 | 5.17 / 26.62 | ALL 20939 MATCHED | all ✓ |
| D3L4FAT32 | 21:40 | 4.32 / 28.76 | ALL 20972 MATCHED | all ✓ |
| D3L4EXFAT | 22:05 | 4.36 / 27.05 | ALL 20910 MATCHED | all ✓ |
| D3BLNTFS | 22:33 | 2.72 / 27.48 | ALL 21023 MATCHED | all ✓ |
Laptop: ALL CLEAN.

### Pixel 7 Pro · Drive 4 · 10-19 17:43 – 19:00

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D4L1EXT2 | 17:48 | — | ALL 21870 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L1EXT3 | 17:53 | — | ALL 21875 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L2EXT2 | 17:58 | — | ALL 21678 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L2EXT3 | 18:03 | — | ALL 21971 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L4EXT2 | 18:08 | — | ALL 21916 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L4EXT3 | 18:13 | — | ALL 21846 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4VCEXT2 | 18:18 | — | ALL 21948 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4VCEXT3 | 18:23 | — | ALL 21956 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4BLFAT32 | 18:41 | 6.26 / 26.52 | ALL 20918 MATCHED | all ✓ |
| D4BLEXFAT | 19:00 | 7.40 / 25.96 | ALL 21073 MATCHED | all ✓ |
Laptop: ALL CLEAN.

### Pixel 7 Pro · Drive 5 (copy, …EF455) · 10-18 21:16 – 10-19 01:39

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| VC_ATS_ARGON_PIM0 | 21:58 | 3.82 / 5.86 | ALL 20902 MATCHED | all ✓ |
| VC_STA_ARGON_PIM1 | 22:31 | 3.08 / 6.82 | ALL 20965 MATCHED | all ✓ |
| VC_TWO_SHA512_PIM0 | 23:07 | 2.62 / 20.88 | ALL 20962 MATCHED | all ✓ |
| VC_AT_ARGON_PIM1 | 23:26 | 4.76 / 17.11 | ALL 20950 MATCHED | all ✓ |
| VC_SA_SHA512_PIM1 | 23:51 | 4.27 / 7.20 | ALL 20915 MATCHED | all ✓ |
| VC_TS_ARGON_PIM31 | 01:23 | 3.38 / 7.65 | ALL 20984 MATCHED | all ✓ |
| FMT_EXFAT | 01:28 | — | ALL 20027 MATCHED | all ✓ (no bigwrite: Format/Encrypt target) |
| FMT_FAT32 | 01:32 | — | ALL 20027 MATCHED | all ✓ (no bigwrite: Format/Encrypt target) |
| ENC_TO_EXFAT | 01:35 | — | ALL 20027 MATCHED | all ✓ (no bigwrite: Format/Encrypt target) |
| ENC_TO_FAT32 | 01:39 | — | ALL 20027 MATCHED | all ✓ (no bigwrite: Format/Encrypt target) |
FMT_* and ENC_TO_* are the Format/Encrypt targets: the app formats or encrypts them as the run's
first step, so they run the read sections and fixtures only. Laptop (`hostcheck-042g-EF455`):
all ten partitions CLEAN.

### OnePlus 7 · Drive 1 · 10-19 17:43 – 20:27

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D1FAT32 | 17:57 | 8.19 / 15.96 | ALL 20995 MATCHED | all ✓ |
| D1EXFAT | 18:12 | 8.87 / 18.15 | ALL 20963 MATCHED | all ✓ |
| D1NTFS | 18:34 | 3.03 / 26.65 | ALL 21052 MATCHED | all ✓ |
| D1EXT4 | 18:49 | 6.36 / 18.89 | ALL 20854 MATCHED | all ✓ |
| D1BLEXFAT | 19:08 | 5.74 / 12.92 | ALL 20898 MATCHED | all ✓ |
| D1BLNTFS | 19:34 | 2.76 / 17.52 | ALL 20905 MATCHED | all ✓ |
| D1APFSCI | 19:46 | — | ALL 22129 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSCS | 19:58 | — | ALL 22024 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECI | 20:13 | — | ALL 21777 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECS | 20:27 | — | ALL 21911 MATCHED | read sections ✓; writes SKIPPED (ro) |
Laptop: ALL CLEAN.

### OnePlus 7 · Drive 2 · 10-19 21:03 – 10-20 01:05

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D2VCFAT32 | 21:24 | 6.57 / 13.46 | ALL 20958 MATCHED | all ✓ |
| D2VCEXFAT | 21:48 | 6.21 / 12.90 | ALL 20974 MATCHED | all ✓ |
| D2VCNTFS | 22:19 | 2.80 / 16.91 | ALL 20919 MATCHED | all ✓ |
| D2VCEXT4 | 22:42 | 5.63 / 13.08 | ALL 21071 MATCHED | all ✓ |
| D2L1FAT32 | 23:03 | 6.65 / 14.14 | ALL 20953 MATCHED | all ✓ |
| D2L1EXT4 | 23:26 | 5.42 / 13.11 | ALL 21024 MATCHED | all ✓ |
| D2L2EXFAT | 23:50 | 6.30 / 12.84 | ALL 20942 MATCHED | all ✓ |
| D2L4EXT4 | 00:14 | 5.24 / 13.17 | ALL 20888 MATCHED | all ✓ |
| D2L4NTFS | 00:44 | 2.80 / 16.88 | ALL 20927 MATCHED | all ✓ |
| D2BLFAT32 | 01:05 | 6.70 / 14.83 | ALL 20974 MATCHED | all ✓ |
Laptop: ALL CLEAN.

### OnePlus 7 · Drive 3 · 10-19 07:19 – 11:15

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D3EXT2 | 07:27 | — | ALL 21821 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3EXT3 | 07:34 | — | ALL 21883 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3L1EXFAT | 07:59 | 6.29 / 12.88 | ALL 20929 MATCHED | all ✓ |
| D3L1NTFS | 08:30 | 2.85 / 16.94 | ALL 20920 MATCHED | all ✓ |
| D3L2FAT32 | 08:52 | 6.80 / 14.05 | ALL 20913 MATCHED | all ✓ |
| D3L2NTFS | 09:24 | 2.81 / 16.54 | ALL 20925 MATCHED | all ✓ |
| D3L2EXT4 | 09:48 | 5.46 / 13.06 | ALL 20939 MATCHED | all ✓ |
| D3L4FAT32 | 10:13 | 4.51 / 14.03 | ALL 20972 MATCHED | all ✓ |
| D3L4EXFAT | 10:44 | 4.29 / 13.02 | ALL 20910 MATCHED | all ✓ |
| D3BLNTFS | 11:15 | 2.75 / 17.51 | ALL 21023 MATCHED | all ✓ |
Laptop: ALL CLEAN.

### OnePlus 7 · Drive 4 · 10-20 07:22 – 09:11

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D4L1EXT2 | 07:30 | — | ALL 21870 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L1EXT3 | 07:38 | — | ALL 21875 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L2EXT2 | 07:46 | — | ALL 21678 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L2EXT3 | 07:54 | — | ALL 21971 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L4EXT2 | 08:01 | — | ALL 21916 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4L4EXT3 | 08:09 | — | ALL 21846 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4VCEXT2 | 08:17 | — | ALL 21948 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4VCEXT3 | 08:25 | — | ALL 21956 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D4BLFAT32 | 08:47 | 6.15 / 14.09 | ALL 20918 MATCHED | all ✓ |
| D4BLEXFAT | 09:11 | 6.61 / 13.58 | ALL 21073 MATCHED | all ✓ |
Laptop: ALL CLEAN.

### OnePlus 7 · Drive 5 (original, …EF449) · 10-18 21:28 – 10-20 10:10

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| VC_ATS_ARGON_PIM0 | 22:41 | 3.53 / 5.70 | ALL 20027 MATCHED | all ✓ |
| VC_STA_ARGON_PIM1 | 23:18 | 2.58 / 6.05 | ALL 20965 MATCHED | all ✓ |
| VC_TWO_SHA512_PIM0 | 23:56 | 2.80 / 13.62 | ALL 20962 MATCHED | all ✓ |
| VC_AT_ARGON_PIM1 | 00:20 | 3.71 / 10.30 | ALL 20950 MATCHED | all ✓ |
| VC_SA_SHA512_PIM1 | 00:46 | 3.88 / 6.57 | ALL 20027 MATCHED | all ✓ |
| VC_TS_ARGON_PIM31 | 02:21 | 2.99 / 6.74 | ALL 20984 MATCHED | all ✓ |
| FMT_EXFAT | 02:27 | — | ALL 20027 MATCHED | all ✓ (no bigwrite: Format/Encrypt target) |
| FMT_FAT32 | 02:32 | — | ALL 20027 MATCHED | all ✓ (no bigwrite: Format/Encrypt target) |
| ENC_TO_EXFAT | 02:35 | — | ALL 20027 MATCHED | all ✓ (no bigwrite: Format/Encrypt target) |
| ENC_TO_FAT32 | 02:37 | — | — | no result (nothing mounted; dropped) |
| ENC_TO_FAT32 | 10:10 | — | ALL 20027 MATCHED | all ✓ (no bigwrite: Format/Encrypt target) |
The first ENC_TO_FAT32 (02:37) mounted nothing — the phone had locked — and was rerun on 10-20.
VC_ATS_ARGON_PIM0 and VC_SA_SHA512_PIM1 matched 20027 fixtures rather than the copy's 20902/20915:
on this stick those two partitions held a 20027-file fixture set at the time (p5 still does; p1
was rebuilt with 20902 on 10-22), and the app checks against the manifest on the partition. Laptop (`hostcheck-042g-EF449`, `hostcheck-042h-op-EF449` for p10):
all ten CLEAN.

### Samsung M30 · Drive 1 · 10-21 06:09 – 10:08

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D1FAT32 | 06:28 | 5.25 / 13.58 | ALL 20995 MATCHED | all ✓ |
| D1EXFAT | 06:49 | 5.65 / 14.95 | ALL 20963 MATCHED | all ✓ |
| D1NTFS | 07:19 | 2.25 / 18.98 | ALL 21052 MATCHED | all ✓ |
| D1EXT4 | 07:26 | — | — | no result (nothing mounted; dropped) |
| D1BLEXFAT | 07:56 | 3.51 / 8.88 | ALL 20898 MATCHED | all ✓ |
| D1BLNTFS | 08:32 | 2.01 / 11.30 | ALL 20905 MATCHED | all ✓ |
| D1APFSCI | 08:49 | — | ALL 22129 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSCS | 09:05 | — | ALL 22024 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECI | 09:26 | — | ALL 21777 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1APFSECS | 09:47 | — | ALL 21911 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D1EXT4 | 10:08 | 4.42 / 15.88 | ALL 20854 MATCHED | all ✓ |
D1EXT4's first run mounted nothing: a burst of USB errors at unlock (75 retries); no result, rerun.
Laptop: ALL CLEAN.

### Samsung M30 · Drive 2 · 10-20 17:39 – 10-21 02:53

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D2VCFAT32 | 18:28 | 4.32 / 8.74 | ALL 20958 MATCHED | all ✓ |
| D2VCEXFAT | 19:25 | 3.59 / 8.89 | ALL 20974 MATCHED | all ✓ |
| D2VCNTFS | 20:30 | 1.91 / 10.57 | ALL 20919 MATCHED | all ✓ |
| D2VCEXT4 | 21:24 | 3.35 / 9.48 | ALL 21071 MATCHED | all ✓ |
| D2L1FAT32 | 22:16 | 4.32 / 9.34 | ALL 20953 MATCHED | all ✓ |
| D2L1EXT4 | 23:10 | 3.28 / 9.49 | ALL 21024 MATCHED | all ✓ |
| D2L2EXFAT | 00:06 | 3.58 / 8.99 | ALL 20942 MATCHED | all ✓ |
| D2L4EXT4 | 01:00 | 3.24 / 9.57 | ALL 20888 MATCHED | all ✓ |
| D2L4NTFS | 02:03 | 1.95 / 10.66 | ALL 20927 MATCHED | all ✓ |
| D2BLFAT32 | 02:53 | 4.35 / 10.28 | ALL 20974 MATCHED | all ✓ |
Laptop: ALL CLEAN.

### Samsung M30 · Drive 3 · 10-21 10:13 – 10-22 08:50

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| D3EXT2 | 10:25 | — | ALL 21821 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3EXT3 | 10:37 | — | ALL 21883 MATCHED | read sections ✓; writes SKIPPED (ro) |
| D3L1EXFAT | 11:11 | — | — | **FAILED** (bigwrite): java.io.IOException: exFAT write failed at offset 337132679 (0 of 3145728 bytes written):… |
| D3L1NTFS | 19:27 | 1.99 / 10.52 | ALL 20920 MATCHED | all ✓ |
| D3L2FAT32 | 20:24 | 4.04 / 9.10 | ALL 20913 MATCHED | all ✓ |
| D3L2NTFS | 21:33 | 1.95 / 10.49 | ALL 20925 MATCHED | all ✓ |
| D3L2EXT4 | 22:31 | 3.31 / 9.54 | ALL 20939 MATCHED | all ✓ |
| D3L4FAT32 | 23:31 | 2.90 / 9.45 | ALL 20972 MATCHED | all ✓ |
| D3L4EXFAT | 00:13 | — | — | **FAILED** (bigwrite): java.io.IOException: exFAT write failed at offset 1175425777 (0 of 1048576 bytes written):… |
| D3L1EXFAT | 06:37 | 3.87 / 8.95 | ALL 20929 MATCHED | all ✓ |
| D3L4EXFAT | 07:43 | 2.47 / 9.07 | ALL 20910 MATCHED | all ✓ |
| D3BLNTFS | 08:50 | 1.94 / 11.43 | ALL 21023 MATCHED | all ✓ |
D3L1EXFAT and D3L4EXFAT each lost the stick in the big write (36 failed transfers, the device
never answered again until replugged); both reran clean. Laptop after the failures and after the
reruns (two read-backs): ALL CLEAN.

### Samsung M30 · Drive 5 — **FAILED**, USB dropouts

| Partition | Finished | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|
| copy 10-19 · VC_ATS_ARGON_PIM0 | 21:42 | — | — | **FAILED** (seq read, random read, write verify, unaligned, correctness, bigwrite): java.io.IOException: Item already exists!… |
| copy 10-20 · VC_ATS_ARGON_PIM0 | 11:58 | 2.11 / 2.59 | ALL 20902 MATCHED | all ✓ |
| copy 10-20 · VC_STA_ARGON_PIM1 | 13:36 | 1.35 / 2.80 | ALL 20965 MATCHED | all ✓ |
| copy 10-20 · VC_TWO_SHA512_PIM0 | 14:43 | 1.84 / - | — | **FAILED** (bigwrite, fixtures): java.io.IOException: NTFS directory listing failed: I/O error (EIO)… |
| copy 10-22 · VC_TWO_SHA512_PIM0 | 09:07 | — | — | no result (nothing mounted; dropped) |
| copy 10-22 · VC_AT_ARGON_PIM1 | 09:24 | — | — | **FAILED** (bigwrite): java.io.IOException: exFAT write failed at offset 656973435 (0 of 777777 bytes written): -… |
| original 10-22 · VC_ATS_ARGON_PIM0 | 05:26 | — | — | **FAILED** (bigwrite, fixtures): java.io.IOException: read failed: chunk of 8 blocks at 5168648 (request was 8 blocks at 51… |
| original 10-22 · VC_ATS_ARGON_PIM0 | 11:50 | 1.07 / 1.08 | — | **FAILED** (fixtures): java.io.IOException: read failed: chunk of 32 blocks at 1062720 (request was 256 blocks at… |
The copy (…EF455) on 10-19, 10-20 and 10-22 09:03; the original (…EF449) on 10-22 04:45 and 09:28. Every
failure is the same event: a transfer times out (`result == -1 errno 0`), Reset Recovery and six
retries five seconds apart get no answer, and the stick stays enumerated on the bus (checked on
the M30 after the last one: `154b:1006 … 071C48F5FB0EF449`, 480 Mbit/s) but never responds again
until replugged. The same build and sticks pass all ten partitions on the Pixel and the OnePlus;
on the M30, Drives 1 and 2 see at most one or two recovered retries per run, while Drive 3 and
both Drive 5 sticks lose the link. Drive 5 is the most exposed: VeraCrypt cascades with Argon2
run at about 1 MB/s on this phone, so a partition takes over two hours. Run 3 on the copy passed two partitions
before losing the stick in the third; the last attempt on the original passed the big write and
dropped 47 minutes later in the fixture read.

What the cut-offs left, from the laptop:
- **…EF455 p3 (VC_TWO_SHA512_PIM0, NTFS), 10-20:** `ntfs_check`: 191 clusters in use but free in
  `$Bitmap` — the MFT record was written and the bitmap was not. Restored with `make_d5_stick.sh`,
  CLEAN, rebaselined. Writing the bitmap before the record would leave leaked clusters instead of
  doubly-owned ones; noted for 0.4.3.
- **…EF449 p1 (VC_ATS_ARGON_PIM0, FAT32), 10-22 05:26:** free-cluster summary wrong (917094 vs
  1451416) — FSInfo not rewritten. Restored, CLEAN (20902 fixtures), rebaselined.
- …EF455 p1/p2 after run 3: CLEAN.
- **Pending:** …EF455 p4 (cut off 10-22 09:24, exFAT) and …EF449 p1 (dropped in a read, 10-22
  11:50) have not been back on the laptop yet.

A full USB reset (`USBDEVFS_RESET`) after Reset Recovery fails is the one recovery step libaums
does not try (`resetDevice()` exists and is never called). Planned for 0.4.3, to be tested on the
M30 since it reproduces there.

### Runs that produced no result

- **M30, D1EXT4, 10-21 07:26:** USB errors at unlock, nothing mounted.
- **M30, D5 copy VC_TWO_SHA512_PIM0, 10-22 09:07:** the same, at unlock.
- **M30, D5 copy VC_ATS_ARGON_PIM0, 10-19 22:11:** USB errors from the start; stopped, no report.
- **OnePlus 7, D5 ENC_TO_FAT32, 10-19 02:37:** the phone had locked; nothing mounted; rerun 10-20.

---

## 2026-10-16 (night) to 2026-10-18 — the 0.4.2 release-candidate matrix on `325548b` / `b7810ee`, and three changes measured on top

The first 0.4.2 matrix round. `325548b` and `b7810ee` are the same tree (#68 rebase-merged one onto
`main` as the other), so their rows belong together. Every run below is one partition by
`matrix/helpers/sequence_runs.sh` → `start_run.sh`: password123, PIM 1, AES/SHA-512 unless the
partition says otherwise, cache default, remount true, and **`free,block,dir,path,seq,random,opens,write,unaligned,correct,bigwrite,fixtures`** ("full"). Read-only
partitions (ext2/ext3, APFS) skip the write sections themselves (`writes SKIPPED(ro)`). Every
report's `commit` line was checked against the build installed. After each drive's runs it went to
the laptop: `read_matrix_drive.sh` + `verify_matrix_drive.py` (each partition's own checker,
read-only, plus a byte compare against the drive's baseline), or for Drive 5 `verify_volume.sh` +
`volume_baseline.sh compare`. Devices: **OnePlus 7** (GM1901, LineageOS 23.2, Android 16), **Samsung
M30** (SM-M305F, Android 10), **realme 8** (RMX3085, Android 13).

The round stopped on 2026-10-18 when PRs #74–#77 went into 0.4.2: the matrix restarts on the final
`main`, and these rows stay as the record of `b7810ee`.

### OnePlus 7 · Drive 2 (copy, …EF451) · 10-16 22:48 – 10-17 06:51

| Partition | Report | Build | Sections | Block read 4 MiB (MB/s) | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|---|---|---|
| D2L1EXT4 | `…0052` | `325548b` | full | 21.99 | 5.31 / 12.89 | ALL 21024 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D2L1FAT32 | `…0030` | `325548b` | full | 23.80 | 6.66 / 12.62 | ALL 20953 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D2L2EXFAT | `…0115` | `325548b` | full | 18.48 | 6.14 / 12.60 | ALL 20942 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D2L4EXT4 | `…0139` | `325548b` | full | 27.78 | 5.12 / 12.81 | ALL 20888 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D2L4NTFS | `…0203` | `325548b` | full | 21.49 | 2.71 / 16.67 | ALL 20927 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D2VCEXFAT | `…2311` | `325548b` | full | 23.49 | 6.14 / 12.68 | ALL 20974 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D2VCEXT4 | `…0007` | `325548b` | full | 20.98 | 5.56 / 12.90 | ALL 21071 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D2VCFAT32 | `…2248` | `325548b` | full | 19.62 | 5.65 / 13.22 | ALL 20958 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D2VCNTFS | `…2336` | `325548b` | full | 21.42 | 2.74 / 16.80 | ALL 20919 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D2BLFAT32 | `…0651` | `b7810ee` | full | 29.68 | 6.27 / 13.36 | ALL 20974 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |

Laptop after the ten runs: **ALL CLEAN**, every fixture present, each partition's checker clean.

### OnePlus 7 · Drive 3 · 10-17 08:05 – 11:33

| Partition | Report | Build | Sections | Block read 4 MiB (MB/s) | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|---|---|---|
| D3BLNTFS | `…1133` | `b7810ee` | full | 24.92 | 2.82 / 17.31 | ALL 21023 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D3EXT2 | `…0805` | `b7810ee` | read-only (writes SKIPPED, ro) | 45.24 | — | ALL 21821 MATCHED | read sections ✓ |
| D3EXT3 | `…0811` | `b7810ee` | read-only (writes SKIPPED, ro) | 45.92 | — | ALL 21883 MATCHED | read sections ✓ |
| D3L1EXFAT | `…0818` | `b7810ee` | full | 21.81 | 6.22 / 12.72 | ALL 20929 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D3L1NTFS | `…0844` | `b7810ee` | full | 23.34 | 2.86 / 16.68 | ALL 20920 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D3L2EXT4 | `…1011` | `b7810ee` | full | 23.03 | 5.29 / 12.71 | ALL 20939 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D3L2FAT32 | `…0915` | `b7810ee` | full | 18.59 | 5.98 / 13.12 | ALL 20913 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D3L2NTFS | `…0938` | `b7810ee` | full | 20.10 | 2.81 / 16.42 | ALL 20925 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D3L4EXFAT | `…1102` | `b7810ee` | full | 19.65 | 4.18 / 12.76 | ALL 20910 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D3L4FAT32 | `…1036` | `b7810ee` | full | 22.82 | 4.50 / 12.70 | ALL 20972 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |

Laptop after the runs: 8 of 10 CLEAN. **D3EXT2 and D3EXT3, never written by the app, had 1 MiB
changed** — the superblock. LineageOS's vold mounts every partition it recognises when a stick is
plugged in, ext2/ext3 included, and stamps `s_mtime`/`s_wtime`/`s_mnt_count` (and the ext2 state).
Not the app; its reads of those partitions are read-only by construction. Both restored with
`write_matrix_drive.sh --only` (user-approved) and re-verified **ALL CLEAN** with new baselines.

### OnePlus 7 · Drive 4 · 10-17 12:12 – 13:37

| Partition | Report | Build | Sections | Block read 4 MiB (MB/s) | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|---|---|---|
| D4BLEXFAT | `…1337` | `b7810ee` | full | 23.50 | 6.62 / 13.51 | ALL 21073 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D4BLFAT32 | `…1314` | `b7810ee` | full | 22.94 | 6.11 / 13.02 | ALL 20918 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D4L1EXT2 | `…1212` | `b7810ee` | read-only (writes SKIPPED, ro) | 20.12 | — | ALL 21870 MATCHED | read sections ✓ |
| D4L1EXT3 | `…1219` | `b7810ee` | read-only (writes SKIPPED, ro) | 20.58 | — | ALL 21875 MATCHED | read sections ✓ |
| D4L2EXT2 | `…1227` | `b7810ee` | read-only (writes SKIPPED, ro) | 27.36 | — | ALL 21678 MATCHED | read sections ✓ |
| D4L2EXT3 | `…1235` | `b7810ee` | read-only (writes SKIPPED, ro) | 23.31 | — | ALL 21971 MATCHED | read sections ✓ |
| D4L4EXT2 | `…1243` | `b7810ee` | read-only (writes SKIPPED, ro) | 21.77 | — | ALL 21916 MATCHED | read sections ✓ |
| D4L4EXT3 | `…1251` | `b7810ee` | read-only (writes SKIPPED, ro) | 21.44 | — | ALL 21846 MATCHED | read sections ✓ |
| D4VCEXT2 | `…1259` | `b7810ee` | read-only (writes SKIPPED, ro) | 23.67 | — | ALL 21948 MATCHED | read sections ✓ |
| D4VCEXT3 | `…1306` | `b7810ee` | read-only (writes SKIPPED, ro) | 23.44 | — | ALL 21956 MATCHED | read sections ✓ |

Laptop after the runs: **ALL CLEAN**; the eight read-only partitions byte-identical to their baselines.

### Samsung M30 · Drive 1 · 10-16 22:48 – 10-17 11:58

| Partition | Report | Build | Sections | Block read 4 MiB (MB/s) | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|---|---|---|
| D1FAT32 | `…2248` | `325548b` | read-only (writes SKIPPED, ro) | 27.31 | — | — | **FAILED** (see below) |
| D1BLEXFAT | `…0740` | `b7810ee` | full | 10.35 | 3.67 / 9.50 | ALL 20898 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D1BLNTFS | `…0808` | `b7810ee` | full | 11.07 | 1.97 / 11.25 | ALL 20905 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D1EXFAT | `…0648` | `b7810ee` | full | 24.53 | 5.79 / 16.01 | — | write verify ✓; correctness ✓; bigwrite ✓ after remount; **FAILED** (see below) |
| D1EXT4 | `…0706` | `b7810ee` | full | 29.41 | 4.87 / 15.87 | ALL 20854 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D1FAT32 | `…0630` | `b7810ee` | full | 28.43 | 5.32 / 16.37 | ALL 20995 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D1NTFS | `…0724` | `b7810ee` | full | 29.17 | — | — | write verify ✓; correctness ✓; **FAILED** (see below) |
| D1APFSCI | `…1103` | `b7810ee` | read-only (writes SKIPPED, ro) | 26.92 | — | ALL 22129 MATCHED | read sections ✓ |
| D1APFSCS | `…1120` | `b7810ee` | read-only (writes SKIPPED, ro) | 26.51 | — | ALL 22024 MATCHED | read sections ✓ |
| D1APFSECI | `…1138` | `b7810ee` | read-only (writes SKIPPED, ro) | 24.96 | — | ALL 21777 MATCHED | read sections ✓ |
| D1APFSECS | `…1158` | `b7810ee` | read-only (writes SKIPPED, ro) | 23.81 | — | ALL 21911 MATCHED | read sections ✓ |
| D1EXFAT | `…1013` | `b7810ee` | full | 24.22 | 5.63 / 15.61 | ALL 20963 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D1NTFS | `…1034` | `b7810ee` | full | 23.23 | 2.37 / 19.03 | ALL 21052 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |

**The FAILED rows are USB, not the file systems,** and all three were on a VIA USB-C multiport adapter
(LAN + hub): `MAX_RECOVERY_ATTEMPTS Exceeded` and EIO (-5) from libaums mid-transfer —
- D1FAT32 `…2248` (`325548b`): write verify failed reading a chunk (`MAX_RECOVERY`), and the rest
  followed from the dead handle ("could not create a working directory", "Item already exists!");
- D1EXFAT `…0648`: fixtures failed on an exFAT read (-5) after a passing bigwrite;
- D1NTFS `…0724`: bigwrite and fixtures failed with EIO.

The user changed to a direct adapter; D1EXFAT and D1NTFS were rerun (`…1013`, `…1034`) and passed.
Laptop after the runs: 9 CLEAN, **D1FAT32 NOT CLEAN — one orphan cluster** (`fsck.fat`: "Reclaimed 1
unused cluster"). FAT32 has no journal, and the 22:48 run lost the drive mid-operation, which is
exactly what leaves one. D1 restored (user-approved) and re-verified **ALL CLEAN**; the OnePlus
D1FAT32 run afterwards (next table) left it CLEAN — no leak in 0.4.2 on a working link.

### OnePlus 7 · Drive 1 · 10-17 15:11 – 17:40

| Partition | Report | Build | Sections | Block read 4 MiB (MB/s) | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|---|---|---|
| D1APFSCI | `…1701` | `b7810ee` | read-only (writes SKIPPED, ro) | 52.01 | — | ALL 22129 MATCHED | read sections ✓ |
| D1APFSCS | `…1713` | `b7810ee` | read-only (writes SKIPPED, ro) | 50.69 | — | ALL 22024 MATCHED | read sections ✓ |
| D1APFSECI | `…1725` | `b7810ee` | read-only (writes SKIPPED, ro) | 45.53 | — | ALL 21777 MATCHED | read sections ✓ |
| D1APFSECS | `…1740` | `b7810ee` | read-only (writes SKIPPED, ro) | 49.77 | — | ALL 21911 MATCHED | read sections ✓ |
| D1BLEXFAT | `…1616` | `b7810ee` | full | 27.48 | 5.70 / 12.70 | ALL 20898 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D1BLNTFS | `…1636` | `b7810ee` | full | 23.80 | 2.73 / 17.28 | ALL 20905 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D1EXFAT | `…1524` | `b7810ee` | full | 42.34 | 8.77 / 18.05 | ALL 20963 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D1EXT4 | `…1600` | `b7810ee` | full | 55.96 | 6.15 / 18.72 | ALL 20854 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D1FAT32 | `…1511` | `b7810ee` | full | 53.53 | 7.61 / 15.51 | ALL 20995 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D1NTFS | `…1539` | `b7810ee` | full | 53.64 | 3.03 / 26.29 | ALL 21052 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |

Laptop after the runs: **ALL CLEAN**, D1FAT32 included.

### Samsung M30 · Drive 3 · 10-17 15:11 – 10-18 10:40

| Partition | Report | Build | Sections | Block read 4 MiB (MB/s) | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|---|---|---|
| D3EXT2 | `…1511` | `b7810ee` | read-only (writes SKIPPED, ro) | 25.72 | — | ALL 21821 MATCHED | read sections ✓ |
| D3EXT3 | `…1523` | `b7810ee` | read-only (writes SKIPPED, ro) | 25.44 | — | ALL 21883 MATCHED | read sections ✓ |
| D3L1EXFAT | `…1536` | `b7810ee` | full | 10.51 | — | — | write verify ✓; correctness ✓; **FAILED** (see below) |
| D3L1EXFAT | `…1902` | `b7810ee` | full | 10.31 | 3.87 / 8.29 | ALL 20929 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D3L1NTFS | `…0923` | `b7810ee` | full | 10.43 | 1.58 / 8.93 | ALL 20920 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| D3L2FAT32 | `…1040` | `b7810ee` | full | 10.20 | 3.98 / 8.52 | ALL 20913 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |

D3L1EXFAT `…1536` **FAILED** in bigwrite: the stick stopped answering 380 MB into the 2.2 GB write
(`exFAT write failed at offset 379764702 … -5`), again on the VIA multiport adapter; the app then
could not write its report to the drive. Laptop: **ALL CLEAN** (the partition kept a 0-byte
`big.bin` and its fixtures). Rerun at the user's request on the same adapter (`…1902`): passed, with
three `MAX_RECOVERY` reads that libaums recovered. D3L1NTFS and D3L2FAT32 passed; the sequence was
then stopped for the 0.4.2 additions. Laptop after: **ALL CLEAN**.

### OnePlus 7 · Drive 5 (copy, …EF455) · 10-18

| Partition | Report | Build | Sections | Block read 4 MiB (MB/s) | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|---|---|---|
| VC_ATS_ARGON_PIM0 | `…0939` | `b7810ee` | reduced¹ | 0.08 | — | — | write verify ✓; correctness ✓ |
| VC_STA_ARGON_PIM1 | `…1006` | `b7810ee` | reduced¹ | 0.08 | — | — | write verify ✓; correctness ✓ |
| VC_TWO_SHA512_PIM0 | `…1026` | `b7810ee` | full | 18.49 | 2.84 / 13.80 | ALL 20962 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| VC_SA_SHA512_PIM1 | `…1541` | `7837d2d` | full | 7.87 | 3.69 / 6.63 | ALL 20915 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |
| VC_ATS_ARGON_PIM0 | `…1608` | `7837d2d` | full | 6.47 | 3.77 / 5.43 | ALL 20902 MATCHED | write verify ✓; correctness ✓; bigwrite ✓ after remount |

¹ `free,block,dir,path,write,unaligned,correct`: every cipher with Serpent read at **0.08 MB/s** —
the vendored 1998 reference implementation — where bigwrite and fixtures would each have taken
hours. The last two rows are build **`7837d2d`** (PR #77), where the Linux kernel's bitsliced
Serpent replaces it: Serpent-AES now runs the full suite at 7.87 MB/s, the three-cipher cascade at
6.47. Laptop after all five: p1, p3 and p5 `fsck` **CLEAN**; the allocation tables changed only as
the runs wrote (p1/p5 ≈ 446,000 FAT entries ≈ 2.2 GB of clusters; p3's NTFS bitmap); exFAT p2/p7/p10
changed one byte, the "percent in use" field, from being mounted; the rest identical.

### realme 8 · Drive 2 (…2D62) · 10-18 13:13 — issue #71

| Partition | Report | Build | Sections | Block read 4 MiB (MB/s) | bigwrite write / read-back (MB/s) | Fixtures | Verdict |
|---|---|---|---|---|---|---|---|
| D2VCEXFAT | `…1313` | `26ef076` | read-only (writes SKIPPED, ro) | 9.27 | — | ALL 20974 MATCHED | read sections ✓ |

Read-only, on `26ef076`, to look at issue #71 (large USB transfers failing on realme/OnePlus
Android 16 phones). The first 64 KiB read failed with `MAX_RECOVERY`, also with the stick plugged in
directly; 0.4.1's step-down to 32 KiB then carried the whole run, including the 2.1 GB sequential
read. Nothing written, so no laptop check.

### Runs that produced no result (dropped, listed so the gaps are explained)

- **M30, D1EXFAT, 10-17:** stalled before its first section — the phone, on an adapter that does not
  charge it, let the screen doze.
- **OnePlus 7, D2BLFAT32, 10-17:** hung on the USB permission dialog after a reinstall; restarted.
- **M30, D3L1NTFS, 10-18 09:21:** Android killed the app as it started, straight after a reinstall
  ("timeout publishing content providers"); the benchmark ran without the activity and mounted nothing.
- **OnePlus 7, D5 p1, 10-18 09:35:** stopped after the block reads to give the Serpent partitions the
  reduced set (0.08 MB/s).
- **realme 8, D2VCEXFAT, 10-18 12:55:** the run helper sent no PIM (a bug in the helper, fixed); stopped
  before the unlock finished. **12:56:** the USB-C hub dropped off the port at 13:04 (power
  renegotiation, all three devices on it removed); the mount never completed.
- **OnePlus 7, D5 p5, 10-18 15:39:** the phone had locked (a secure lock screen, now that phones sleep
  between runs); the app opened behind it and mounted nothing. `start_run.sh` now waits for an unlock.

### Commit hashes after the merges of #68, #74–#78 and #81

`main` requires linear history, so each PR was rebase-merged and its commits given new hashes.
Same order, same subjects; each change identical to the one tested (#77 was based on `6cde6eb` and landed on `47b4f04`, so its tree also carries #76 — `git diff 6cde6eb 7837d2d` equals `git diff 47b4f04 4b5b630`)). #78 was based on `4b5b630`, the tip of `main`, so its tree is unchanged by the merge: the D5 runs on APKs stamped `6e281db` measured exactly `de98da6`.

| On the branch (cited) | On `main` | PR | Commit |
|---|---|---|---|
| `7a42e7d` | `0cdaf2a` | #68 | bench: time the USB layer in bigwrite; xfer extra to try transfer sizes |
| `2a184b5` | `27efed5` | #68 | libaums: a partial-sector write tail reads one sector, not the span (V21) |
| `76d28be` | `a3dc383` | #68 | bench: the xfer extra applies to USB devices already open |
| `2a79076` | `2509489` | #68 | experiment: V19's FAT32 write runs back, measured with V21 |
| `325548b` | `b7810ee` | #68 | docs: record the FAT32 write-run A/B; ship V19 with V21 |
| `5ebcb43` | `26ef076` | #74 | feat(ui): Encrypt picks a type and takes keyfiles; Format picks a filesystem; ERASE in a dialog |
| `9de8b29` | `6cde6eb` | #75 | fix: drives over 1 TiB showed "Unknown"; videos would not play from the Files app |
| `b38f3c6` | `47b4f04` | #76 | feat: say "OTG is switched off" only when it is, on OPPO/realme/OnePlus |
| `7837d2d` | `4b5b630` | #77 | perf: Serpent ~140x faster - the Linux kernel's bitsliced code replaces the 1998 reference |
| `6e281db` | `de98da6` | #78 | fix: the app stopped responding while a long write held a drive |
| `5150d64` | `4c6a02d` | #81 | docs: record the 0.4.2 matrix round on b7810ee and the runs since; hash table for #68, #74-#77 |
| `3b42309` | `c7b130e` | #81 | docs: v0.4.2 regression report, the release matrix on 6e281db, store screenshots |

---

## 2026-10-16 (night) — FAT32 write runs again (V19 + V21): D1FAT32 on the OnePlus 7, six runs

Measurement runs for `perf/fat32-speed`. Each run: `--es tests free,bigwrite --es drive D1FAT32`,
password123, cache default, remount true, and `--es xfer` named explicitly. Phone on USB power,
100%, interactive, no power save, at start and end. Each header names its commit (clean
tree). `2a79076` is V19 + V21 with the USB timing. `76d28be` is the same branch one commit
earlier: V21 and the timing, upstream's four-cluster writes. The last four runs alternate the
two builds, so the drive's state over the evening cannot favour either.

| Run · build · transfer | Report | bigwrite write / read after remount | USB layer during the write | Verdict |
|---|---|---|---|---|
| `2a79076` · 120 KiB · 19:46 | `…-195430.txt` | **8.46** / 15.62 | 15.8 commands per MiB; 85.3% inside them, 10.45 MB/s there; 11.5 MiB read | ALL PASSED after remount (240 tree files) |
| `2a79076` · 1 MiB · 19:54 | `…-200212.txt` | 7.96 / 21.14 | **1024 KiB transfers**, 7.9 per MiB; 86.3%, 9.72 MB/s; 11.5 MiB read | ALL PASSED after remount |
| A1 `76d28be` · 120 KiB · 20:03 | `…-201349.txt` | **5.71** / 16.69 | 71.3 per MiB; 88.0%, 6.83 MB/s; 11.5 MiB read | ALL PASSED after remount |
| B1 `2a79076` · 120 KiB · 20:14 | `…-202239.txt` | **7.80** / 17.22 | 15.8 per MiB; 86.7%, 9.47 MB/s; 11.2 MiB read | ALL PASSED after remount |
| A2 `76d28be` · 120 KiB · 20:23 | `…-203352.txt` | **5.15** / 17.93 | 71.3 per MiB; 89.0%, 6.09 MB/s; 11.0 MiB read | ALL PASSED after remount |
| B2 `2a79076` · 120 KiB · 20:34 | `…-204236.txt` | **7.66** / 18.63 | 15.8 per MiB; 87.1%, 9.26 MB/s; 10.7 MiB read | ALL PASSED after remount |

Host after the six runs (laptop, `verify_volume.sh /dev/sda6`): **CLEAN**, `fsck.fat 4.2`
read-only, 21322 files, 1347186/1430796 clusters. No baseline exists for D1FAT32, so there
is no allocation-table compare.

**V19 + V21 against upstream's writes, alternated: 7.80 and 7.66 MB/s against 5.71 and
5.15, about 1.4×.** The tree step dropped from 57 s to 42–43 s. Without V21 the same V19
read 1 GB more and measured 7.31 MB/s (`9092017`, the earlier entry).

- **V21 works.** Reads during the write fell from 1017.9 MiB to 11.5 MiB.
- **A larger transfer does not help.** At 1 MiB the rate inside USB commands was 9.72 MB/s
  against 10.45 at 120 KiB. The link to this stick tops out at about 10 MB/s on this phone,
  whatever the command size. The app keeps 120 KiB, and `xfer` stays a debug-only knob.
- **What is left is metadata.** Of 15.8 commands per MiB, about 8 are data and the rest
  are FAT and FsInfo updates at the start of the partition. Removing those means deferring
  metadata writes, the trade-off already declined for ext4 (#36 phase 4).
- **Earlier days' upstream figures (7.73–8.45) are not this baseline.** They come from
  other sessions, and the alternated runs are the comparison.

## 2026-10-16 (evening) — V20, the FAT32 directory-copy fix: D1FAT32 on the OnePlus 7

One run, on the build of `e2c8d10` (clean tree; the report's header reads `commit e2c8d10`),
`--es drive D1FAT32`, password123, cache default, remount true. Sections, all named:
`free,block,dir,path,seq,random,opens,write,unaligned,correct,bigwrite,fixtures`. Phone on
USB power, 100%, interactive, no power save, at start and end. Started 17:38:37 (phone clock).
Report `BENCH/reports/otgbench-GM1901-20261016-175237.txt`. D1FAT32 had just been
restored from the build image after the failed run below (19.6 MB/s; fsck.fat CLEAN, 21051 files).

| Device · Android | Drive · when | On the phone | Host |
|---|---|---|---|
| OnePlus 7 · 16 | D1FAT32 (plain) · 10-16 17:38 | write verify ALL PASSED, 16 MiB at 2.29 MB/s; unaligned A+B PASS; correctness A–G ALL PASSED; bigwrite 6.03 / 14.86, ALL PASSED after remount (240 tree files); fixtures ALL 20995 MATCHED | `verify_volume.sh /dev/sda6`: fsck.fat **CLEAN**, 21316 files, 1347180/1430796 clusters |

A pass does not prove the fix: the failure needs a GC in a narrow window. `Fat32HandleAliasTest`
is the proof. It forces the collection, fails on the old code and passes on this one. This run
shows that V20 changes nothing else on the device's FAT32 path.

**Commit hashes after the merge of #67** (rebase-merge):

| On the branch (cited) | On `main` | Commit |
|---|---|---|
| `bc3f2a8` | `d8a7d17` | test: a GC can leave two copies of a FAT32 directory, and one loses entries |
| `e2c8d10` | `23fc40b` | fix: a GC could leave two copies of a FAT32 directory, losing entries (V20) |
| `5677c3a` | `8527f76` | docs: record V20's D1FAT32 run on the OnePlus |

## 2026-10-16 (later) — where FAT32's write time goes: D1FAT32 on the OnePlus 7, three runs

These runs were for measurement. They used builds from `perf/fat32-writes`, which time the USB layer inside
`bigwrite` (commands, bytes, ms inside `driver.write`). Each run: `--es tests free,bigwrite
--es drive D1FAT32`, password123, cache default, remount true. Phone on USB power, 100%, interactive.
Each header names its commit (clean tree).

| Build · when | Report | bigwrite write / read after remount | USB layer during the write | Verdict |
|---|---|---|---|---|
| `b26241c` (upstream four-cluster writes) · 08:47–08:58 | `…-085819.txt` | 5.62 / 15.68 | 120 KiB limit; 149,684 write commands, **71.3 per MiB**; 88.1% of the time inside them, 6.71 MB/s there; 12.3 MiB read | ALL PASSED after remount (240 tree files) |
| `9092017` (V19's runs put back) · 08:59–09:08 | `…-090809.txt` | 7.31 / 16.22 | 120 KiB; 33,199 write commands, **15.8 per MiB**; 76.3%, 10.09 MB/s inside; **1017.9 MiB read** | ALL PASSED after remount (240 tree files) |
| `9092017`, `--es xfer 1048576` · 09:08–09:16 | `…-091653.txt` | 7.11 / 17.32 | **still 120 KiB**: the override did not apply, because the open USB device was reused; 33,200 commands, 77.1%, 9.71 MB/s inside, 1016.7 MiB read | **FAILED — `d2/e2/f71.bin` missing** after remount; big file verified |

Host after the failed run: **D1FAT32 NOT CLEAN**. `verify_volume.sh` on `/dev/sda6` →
fsck.fat "Reclaimed 355 unused clusters (1454080 bytes)", "Free cluster summary wrong
(83611 vs. really 83966)". The file's data is still allocated, but its directory entry is gone.
`fsck.vfat -l` on the read-back image lists neither `d2/e2/f71.bin` nor `d3/e1/f71.bin`.

**Cause: two in-memory copies of one directory, found by `Fat32HandleAliasTest`, on main's
libaums code.** Every FatDirectory holds its entry list as read from disk and writes the whole
list back on each change. libaums finds handles again through `fs.fileCache`, a
`WeakHashMap<String, UsbFile>` keyed by path strings nothing else holds. Any GC
empties it while the directory objects are still referenced, for example by a file handle's `parent`.
The next lookup then reads a second copy. Here `f71.bin` was moved into one copy of
`d2/e2`. A delete through an older handle then wrote the other copy, which had never seen
f71. The test clears the cache by reflection, as a GC does, and fails with
`d/e/moved.bin was lost`.
`FatDirectory.kt` and `Fat32FileSystem.kt` are identical on main (`53d2b6d`), and the test fails
there too, so this is not V19. Fixed by V20 (`e2c8d10`, the entry above). It is GC-timed. The V19 builds read 1 GB more than they needed
(below), and allocating that much keeps the collector busy, which made the window likely.
The same build passed the same tree 10 minutes earlier.

**What the numbers say:**
- FAT32 writes are bound by USB time. 76–88% of the wall clock is inside SCSI commands,
  about 2.2 ms per command at 71 per MiB.
- Merging runs (V19) raised the rate inside USB from 6.7 to 10.1 MB/s, as commands went from
  71 to 16 per MiB. A new cost ate the gain: 1 GB of reads.
- The reads come from `ByteBlockDevice.write` (V1). When a write ends partway through a
  sector it reads the **whole** span before overlaying, not just its last sector. That was cheap at
  16 KiB and costs a 1 MiB read at V19's run size.
- The 1 MiB transfer comparison did not happen and has to be rerun. The override must take
  effect when the USB device is opened.

## 2026-10-16 — exFAT and FAT32 write in runs (E2, V19): D1 on the OnePlus 7

One run, on the build of `3971906` (clean tree; the report's header reads `commit 3971906`),
`--es drive D1FAT32,D1EXFAT,D1BLEXFAT`, password123, cache default, remount true.
Sections, all named: `free,block,dir,path,seq,random,opens,write,unaligned,correct,bigwrite,fixtures`.
Phone on USB power, 100%, interactive, no power save, at start and end. Started
04:51:03 and ended about 05:34. Report `BENCH/reports/otgbench-GM1901-20261016-053441.txt`
on the drive.

D1FAT32 had been restored from the build images the day before (19.4 MB/s raw write
over the laptop's USB, fsck CLEAN, 21051 files). This time vold's `fsck_msdos` at
plug-in did not leave it dirty.

| Device · Android | Drive · when | On the phone | Host |
|---|---|---|---|
| OnePlus 7 · 16 | D1: FAT32, EXFAT, BLEXFAT (BitLocker XTS-256) · 10-16 04:51–05:34 | All three: write verify ALL PASSED, unaligned A+B PASS, correctness ALL PASSED (F skipped on D1EXFAT: no cache in the stack), bigwrite ALL PASSED after remount, fixtures ALL MATCHED (20995 / 20963 / 20898). **bigwrite: FAT32 7.79 / 14.76, EXFAT 8.95 / 18.68, BLEXFAT 5.66 / 12.74**. 16 MiB `write`: 1.90 / 0.47 / 0.50 MB/s | `verify_volume.sh`: `/dev/sda6` fsck.fat CLEAN (21316 files), `/dev/sda7` fsck.exfat CLEAN (21219 files). Read-back and `verify_matrix_drive.py` (07:29, laptop clock): **Drive 1: ALL CLEAN**, all 10 partitions. D1BLEXFAT bitlocker/exfat clean, big.bin 2,200,000,000 B OK, tree 248/248 |

bigwrite write MB/s against the same phone and drive on earlier builds:

| | D1EXFAT | D1BLEXFAT | D1FAT32 |
|---|---|---|---|
| 10-04, `23480de` (run 7) | 0.78 | 0.71 | 8.45 |
| 10-07, `2a6fe4f` | 0.88 | skipped | 8.01 |
| 10-10, `ae25575` (0.4.1) | 1.76 | 1.53 | 7.73 |
| **10-16, `3971906`** | **8.95** | **5.66** | **7.79** |

Write commands per MiB on the host (`ExFatWriteRunsTest`, `Fat32WriteRunsTest`, 16 MiB
in 1 MiB calls, 4 KiB clusters): exFAT 256 → 1.0, FAT32 69.1 → 6.1 (the FAT32 test left with V19, below).

**exFAT: 5.1× the 0.4.1 figure, and now faster than FAT32 on this drive.** BitLocker
exFAT 3.7×. libexfat used to make one device call per cluster, 256 per MiB, each one
a JNI upcall. That cost about 5 ms per call at 0.78–1.76 MB/s.

**FAT32: no change.** 7.79 lies inside the 7.73–8.45 spread of the earlier rows.
The 64 data commands per MiB it no longer sends were evidently cheap. At 8.45 MB/s
they could have cost at most about 1.8 ms each, all sequential on the stick.
What FAT32 spends its time on is not measured. At 7.79 MB/s one MiB takes
about 128 ms, against about 52 ms at the stick's raw 19.4 MB/s. Possible causes,
none tested: the FAT and FsInfo writes each call makes (about 5 per MiB, at the start
of the partition), CPU work in libaums, or a lower USB ceiling on the phone than on
the laptop. **V19 was dropped after this run**: no measured gain is not a reason to
carry a vendored patch. The PR ships E2 only, and `ClusterChain.write` is upstream's
again. The FAT32 row above measured `3971906`, which still contained V19. The exFAT
rows measured the same `io.c` the PR ships.

**Reads were slower on this day, including files this change never wrote.** The host-written
`large/seq_2100m.bin` fixture read at 15.55 / 19.74 / 12.94 MB/s, against 27.73 /
48.39 / 26.96 on 10-10. bigwrite's read after remount is down by about the same factor.
The patches change only write paths (`exfat_generic_pwrite`, `ClusterChain.write`).
The 10-15 ext4 run on the same phone showed the same drop (17.74 against 40–44) before
this branch existed. So the drop comes from the phone or the drive on these days, not
from this change. Its cause is not known.

**Commit hashes after the merge of #66** (rebase-merge, so new hashes). The rows above,
the PR and the commit messages cite the branch hashes:

| On the branch (cited) | On `main` | Commit |
|---|---|---|
| `3971906` | `b0f0385` | perf: exFAT and FAT32 write in runs of consecutive clusters |
| `51f8b5a` | `fba5a05` | docs: record the D1 run of the exFAT/FAT32 write runs; FAT32 did not speed up |
| `e49ee6b` | `e45a0d1` | libaums: drop V19, keep upstream's four-cluster FAT32 writes |

## 2026-10-15 — ext4 writes in runs (#36), journal repair: D1EXT4 on the OnePlus 7

One run, on the build of `e32a6b3` (clean tree; the report's header reads `commit e32a6b3`),
`--es drive D1EXT4`, password123, cache default, remount true. Sections, all named:
`free,block,dir,path,seq,random,opens,write,unaligned,correct,bigwrite,fixtures`. Phone on
USB power, 100%, interactive, no power save, at start and end. Report
`BENCH/reports/otgbench-GM1901-20261015-082354.txt` on the drive.

| Device · Android | Drive · when | On the phone | Host |
|---|---|---|---|
| OnePlus 7 · 16 | D1: EXT4 (plain) · 10-15 08:10–08:24 | write verify ALL PASSED (cached, cache dropped, remounted), 16 MiB at 0.82 MB/s; unaligned A+B PASS; correctness A–G ALL PASSED; **bigwrite 6.09 / 17.74**, ALL PASSED after remount (244 tree files); fixtures ALL 20854 MATCHED | D1EXT4 CLEAN: e2fsck -fn on `/dev/sda9` clean, 0.1% non-contiguous; matrix verify (08:58): fixtures 20854/20854, big.bin 2,200,000,000 B OK, tree 244/244 OK, 8 reports. **Drive 1: 1 of 10 NOT CLEAN — D1FAT32**, see below |

Then the journal repair, on the same drive and phone, in two cycles, each one a
Linux mount pulled out:

| Device · Android | Drive · when | On the phone | Host |
|---|---|---|---|
| OnePlus 7 · 16 | D1EXT4 · 09:14, build `a2202be` | Mounted read-only with the repair dialog: **"3 journal transaction(s) replayed, 97 block(s) written. It is writable now."** Then `free,write,unaligned,correct`: write verify ALL PASSED (0.91 MB/s), unaligned A+B PASS, correctness A–G ALL PASSED | e2fsck exit 0, but "Free blocks count wrong (60314, counted=57259)", "Free inodes count wrong (337846, counted=337643)" — stale superblock totals from the pull, fixed in `83e318f` by recounting after the replay; "orphan_present is set but orphan file is clean" (a note, Linux clears it). All 202 files written before the pull matched their hashes |

| OnePlus 7 · 16 | D1EXT4 · 09:59, build `87d26f2` | Dialog, then **"3 journal transaction(s) replayed, 79 block(s) written. It is writable now."** Then `free,write,unaligned,correct`: write verify ALL PASSED (0.91 MB/s), unaligned A+B PASS, correctness A–G ALL PASSED | e2fsck -fn clean with **no wrong totals**: the recount works. Only the orphan_present note remains. All 261 files written before the second pull matched, and so did the 91 first-cycle files left after its deletes |

How the state was made: on the laptop, `udisksctl mount` of D1EXT4 (kernel ext4,
no root), files written over two syncs, then the stick pulled without unmounting.
Cycle 1 wrote 202 files into `BENCH/reports/journal_test/`: 12 blobs of 150 KB–1.8 MB,
and 300 small files with 111 deleted, plus a rename. Cycle 2 wrote 261 into
`journal_test2/` (10 blobs to 2.1 MB, 250 small files, a rename) and deleted 111
from cycle 1's. Plugged into the OnePlus, the partition mounted read-only
with `needs_recovery` and the dialog opened by itself.

**D1FAT32, NOT CLEAN, from before the ext4 run.** fsck.fat: dirty bit set, the
backup boot sector differs at offset 65 (01/00), FATs differ, and the free-cluster
summary is off by one. This change does not touch FAT32, and today's run did not
name it. When D1 was plugged into the OnePlus at 08:05, vold ran `fsck_msdos` on it,
which it does before mounting a FAT volume itself; the app then claimed the drive
and cut that mount off. It was last CLEAN on 10-10 (21:49). Not restored yet.

What changed against the same drive, phone and section on earlier builds:

| | bigwrite write MB/s | ext4 write commands per MiB |
|---|---|---|
| 10-07, `2a6fe4f` | 1.22 | not counted |
| 10-10 (0.4.1 matrix) | 1.21 | not counted |
| **10-15, `e32a6b3`** | **6.09** | **5.0** (10,532 for 2,127.7 MiB) |
| FAT32 on D1, same phone, 10-07 / 10-10 | 8.01 / 7.73 | — |

About 5× faster, and 76–79% of FAT32 on the same drive. FAT32 sets the practical
ceiling: the same USB layer with no metadata of its own to write. Issue #36's target
was ≥80% of the measured ceiling and never below FAT32. That target is close, but
not met.

The 64 KiB-chunk `write` section did not improve: 0.82 MB/s against 0.73–0.82 on
earlier ext4 rows. A 64 KiB call now costs one data command plus the bitmap,
descriptor, superblock count and inode, about 77 ms in all at ~15 ms per USB command.
That fixed cost per call is what #36's phase 4 (a write-back window for metadata)
would amortise, and it was left undone pending a decision, because it weakens the
crash-safety guarantee #33 depends on.

**Commit hashes after the merge of #61** (rebase-merge, so new hashes). The rows above,
the PR and the commit messages cite the branch hashes:

| On the branch (cited) | On `main` | Commit |
|---|---|---|
| `e32a6b3` | `c01036e` | ext4: write in runs from a goal block; repair a journal needing recovery |
| `a2202be` | `11c37f0` | ext4 repair: replay block 0; offer the dialog from every mount path |
| `83e318f` | `ae74882` | ext4 repair: recount free totals after a replay; s_free_blocks_hi at 0x158 |
| `87d26f2` | `0058dd0` | docs: record the D1EXT4 ext4 run and the first on-device journal repair |
| `3235849` | `150c17b` | docs: record the second on-device journal repair (87d26f2) |

The tree of `150c17b` is identical to `3235849`, the commit the parallel E2E run (56/56)
and CI passed on.

## 2026-10-14 — PR #53, disconnected cards: no benchmark rows

PR #53 (a drive that drops while mounted stays on screen as a DISCONNECTED card) changed no
I/O path, so no benchmark ran and there are no rows. It was checked by hand on the OnePlus 7
(Android 16) with the debug build of `29675dc`: Drive 5's plain exFAT partition 7 pulled
from a powered hub and plugged back in; the record is in the PR description. Its E2E runs
(`5452716`, 55/55) and the minified `disconnect` runs are recorded there as well.

**Commit hashes after the merge of #53** (rebase-merge, so new hashes). The PR and the
commit messages cite the branch hashes:

| On the branch (cited) | On `main` | Commit |
|---|---|---|
| `d36a78b` | `2ac5d84` | feat(ui): a drive that drops stays on screen, with advice; help when a scan finds none |
| `29675dc` | `4ed3fa8` | test(e2e): pull the drive out from under a mount, twice (disconnect case) |
| `1c11590` | `03db824` | test(e2e): run the disconnect case from testMountUsbDrive, not its own @Test |
| `44707e3` | `f57c67e` | store: add 6_disconnected, a drive's card after it was pulled while mounted |
| `4d362a6` | `aaf1e3e` | test(e2e): keep OtgMasterState for the minified test APK |
| `47bda5c` | `109e456` | test(e2e): keep MountedDrive.getSourceDeviceName for the minified test APK |
| `5452716` | `48451c5` | test(e2e): find the history line again at the click, and scroll to its entries |

## 2026-10-11 — 0.4.2 on `cafdf24`: VeraCrypt cascades and Argon2, Format and Encrypt (Drive 5)

Drive 5 is stick `071C48F5FB0EF449` (TEST_DATA.md §16.6): six VeraCrypt volumes made by
desktop VeraCrypt 1.26 — one per cipher/KDF shape the release adds — and four plain
partitions for Format and Encrypt. The APK is `cafdf24` (the PR's code; the commits after
it are tests, docs and screenshots), installed on the Pixel 7 Pro before the runs; every
report's `build:` line says `0.4.2 (48) commit cafdf24`.

**Scope, set by the user:** cipher and KDF correctness, not bulk transfer. Sections
`free,block,dir,path,write,unaligned,correct` — no `seq`, `random`, `opens`, `bigwrite`,
and no `fixtures` (it hashes the 2.1 GB `large/` files, at 0.07 MB/s through the USB-C
multiport adapter the stick hung off: one p1 attempt spent 83 min there). Content
correctness is `write verify` on all three passes, `unaligned` and `correctness`; the
fixture trees were checked instead by the laptop's fsck after the run. Throughput figures
are the adapter's, not the app's (0.07–8.45 MB/s on the same stick, minutes apart), and
are not comparable with anything.

| Device · Android | Partition · cipher / KDF / PIM · FS · start | On the phone | Host (20:16, `verify_volume.sh`) |
|---|---|---|---|
| Pixel 7 Pro · 17 | p1 · AES-Twofish-Serpent / Argon2 / default (416 MiB, 6 passes) · FAT32 · 17:34 | write verify ALL PASSED (3 passes), unaligned A+B PASS, correctness ALL PASSED | VeraCrypt opens it; vfat CLEAN |
| Pixel 7 Pro · 17 | p2 · Serpent-Twofish-AES / Argon2 / 1 · exFAT · 18:04 | all PASSED | exfat CLEAN, 20,966 files |
| Pixel 7 Pro · 17 | p3 · Twofish / SHA-512 / default · NTFS · 18:26 | all PASSED | ntfs CLEAN |
| Pixel 7 Pro · 17 | p4 · AES-Twofish / Argon2 / 1 · exFAT · 18:28 | all PASSED | exfat CLEAN, 20,951 files |
| Pixel 7 Pro · 17 | p5 · Serpent-AES / SHA-512 / 1 · FAT32 · 18:30 | all PASSED | vfat CLEAN |
| Pixel 7 Pro · 17 | p6 · Twofish-Serpent / Argon2 / 31 (1 GiB, 13 passes) · exFAT · 18:49 | all PASSED (76 min; the KDF itself is ~1 min of it) | exfat CLEAN, 20,985 files |

No PARTIAL, NOT VERIFIED or CONTAMINATED line in any of them.

**Format and Encrypt through the UI**, 20:06–20:11, driven by tapping the app as a user
would (the card's ⋮ menu, the confirmation screen checked to name the right partition,
ERASE typed): all four quick, because at the 0.92 MB/s the link gave then a full 2 GiB
overwrite would have taken ~40 min — full is covered by the E2E cases and host tests.

| Partition · before | Action | On the phone | Host |
|---|---|---|---|
| p7 · plain exFAT, 0.3 GB of files | Format | "Formatted as exFAT and mounted", 4 s | exfat CLEAN, 0 files |
| p8 · plain FAT32, 0.3 GB of files | Format, then Encrypt: Twofish / SHA-512 / default, FAT32 inside | 4 s, then "Encrypted (Twofish, SHA-512) with FAT32 inside, and mounted", 22 s | **desktop VeraCrypt opens the app-made volume**; vfat CLEAN |
| p9 · plain FAT32, 0.3 GB of files | Encrypt: AES-Twofish-Serpent / Argon2 / default, exFAT inside | "Encrypted (AES-Twofish-Serpent, Argon2) with exFAT inside, and mounted", 57 s | **desktop VeraCrypt opens it**; exfat CLEAN, 0 files |

p9 is the case no host tool could check before: cryptsetup has no Argon2 for VeraCrypt, so
`VeraCryptVolumeCreatorTest` opens Argon2 volumes only with the app's own reader. Desktop
VeraCrypt opening the app's Argon2 cascade volume is the independent check.

**Commit hashes after the merge of #46** (rebase-merge, so new hashes). The rows here and
the PR cite the branch hashes:

| On the branch (cited here) | On `main` | Commit |
|---|---|---|
| `b6d779e` | `803a187` | feat: VeraCrypt cascades, Twofish and Argon2id header keys |
| `d2b741e` | `1ef531a` | test(e2e): Twofish, cascade and Argon2 cases; a hash.txt per case |
| `1be5522` | `9bbf103` | test(e2e): generate_testdata.sh fails on VeraCrypt 1.26; use a 20+ character password |
| `f5f6188` | `3193ea1` | test(e2e): regenerated case files for the new password and cases |
| `4714961` | `7ae83af` | build: R8 shrinking and obfuscation for the release build |
| `241b903` | `dcb8356` | ui: edge-to-edge on every Android version, with insets handled |
| `f182d29` | `d73b019` | test(e2e): the minified run never started a test; a dead runner counted as a pass |
| `95f0e82` | `6f5c8bb` | feat: FAT32 and exFAT formatters, and VeraCrypt volume creation |
| `70b95ec` | `cbd1e26` | feat(ui): More actions menu with Format and Encrypt; two-pane tablet layout |
| `cafdf24` | `0a4dc4b` | store: 7" and 10" tablet screenshots for the two-pane layout and the More menu |
| `d7265e5` | `d8c45f0` | test(e2e): keep the Kotlin standard library in the minified build type |
| `32b3b2b` | `b6f5b86` | docs: Drive 5 runs on the Pixel — cascades, Argon2, Format and Encrypt; phone screenshots |

### Not rows: runs that did not complete

- **p1, 13:20 (`241b903`).** The phone was locked; the unlock waited 39 min for USB
  permission and the benchmark gave up at its 600 s mount timeout. No result.
- **p1, 14:00, and p2, 14:02 (`241b903`).** p1 lost the drive in its block-layer section
  (`MAX_RECOVERY_ATTEMPTS Exceeded`) while the multiport adapter re-enumerated its own audio
  and network interfaces; p2 then read at 0.09 MB/s and was stopped. No result.
- **p1, 15:40 (`241b903`).** Passed write verify, unaligned and correctness and matched all
  20,000 listing entries, then spent 83 min hashing the 2.1 GB fixture file and was stopped
  when the scope dropped `fixtures`. Not a result; p1 was re-run on `cafdf24` (above).

---

## 2026-10-10 to 10-11 — 0.4.1 on `ae25575`, completing the matrix

Every run here is `ae25575` (the release app code plus the per-partition report save; see
the next section), the same sections and the same laptop check as there. Runs were
driven one partition at a time by `matrix/helpers/sequence_runs.sh` unless a row says
otherwise, so each partition has its own report.

**The Drive 2 copy.** The Pixel 7 Pro's Drive 2 run used a second stick, serial
`071C48F5FB0EF451`, written from the same Drive 2 build images with
`write_matrix_drive.sh` and read back ALL CLEAN with **0 MiB changed against the build**
before the run — a byte-for-byte Drive 2, so the M30 and the Pixel could run Drive 2 at
once. (It had been the LUKS1+ext4 Drive B of `TEST_DATA.md` §10, which no longer exists.)

**A queue bug, found and fixed during these runs.** `sequence_runs.sh` copied a run's
`benchmark.txt` a fixed 60 s after its end line; on the Pixel's D2VCEXFAT the app took two
minutes to write it, so the queue copied the previous partition's report (and its
notification showed D2VCFAT32's figures). The run itself was complete: its own report,
`otgbench-Pixel_7_Pro-20261010-164537.txt`, was pulled from the phone into its place, and
the queue now waits for the app's "results written to" line. Every other report was
checked to name its own partition.

| Device · Android | Drive · when | On the phone | Host |
|---|---|---|---|
| Pixel 7 Pro · 17 | D1: FAT32, NTFS, EXT4, APFSECI, APFSECS, BLNTFS · 10-10 07:31 (one multi-partition run) | ro ×2 (fixtures ALL 21777 / 21911); FAT32 6.22 / 31.56, NTFS 3.03 / 37.12, EXT4 0.98 / 37.00, BLNTFS 2.72 / 27.08 — all PASSED | D1 ALL CLEAN (10:05) |
| Pixel 7 Pro · 17 | D4, all 10 · 10-10 09:56 (one run) | ro ×8; D4BLFAT32 5.00 / 25.37, D4BLEXFAT 1.34 / 30.00 — all PASSED | D4 ALL CLEAN (11:32), D4BLEXFAT < 1 MiB |
| Samsung M30 · 10 | D2: VCFAT32 · 10-10 08:37 | all PASSED, 3.40 / 7.52 | D2 ALL CLEAN (10:07, with the incomplete run below) |
| Samsung M30 · 10 | D2: VCEXFAT 10:10, VCNTFS 11:41, VCEXT4 12:44, L1EXT4 14:34 | all PASSED: VCEXFAT 0.91 / 9.52, VCNTFS 1.88 / 10.48, VCEXT4 0.60 / 9.55, L1EXT4 0.59 / 8.24 | D2 ALL CLEAN (16:43), D2VCEXFAT < 1 MiB |
| Pixel 7 Pro · 17 | D2 (the copy), all 10 · 10-10 15:43–21:51 | all PASSED: VCFAT32 5.97 / 23.21, VCEXFAT 1.17 / 27.18, VCNTFS 2.90 / 27.97, VCEXT4 0.89 / 26.82, L1FAT32 5.49 / 22.79, L1EXT4 0.90 / 26.77, L2EXFAT 1.31 / 27.24, L4EXT4 0.89 / 25.83, L4NTFS 2.74 / 26.06, BLFAT32 5.33 / 24.52 | ALL CLEAN (22:08), both exFAT < 1 MiB |
| OnePlus 7 · 16 | D1, all 10 · 10-10 18:00–21:25 | ro ×4 (fixtures ALL 22129 / 22024 / 21777 / 21911); FAT32 7.73 / 26.01, EXFAT 1.76 / 39.80, NTFS 3.19 / 41.71, EXT4 1.21 / 40.16, BLNTFS 2.90 / 26.79, BLEXFAT 1.53 / 24.66 — all PASSED | D1 ALL CLEAN (21:49), both exFAT < 1 MiB |
| Pixel 7 Pro · 17 | D1: APFSCS · 10-10 21:56 | ro, fixtures ALL 22024 — including `large/seq_2100m.bin`, whose read the 10-09 USB loss had cut | not re-read: APFS is read-only to the app, and the drive had been ALL CLEAN at 21:49 |
| Samsung M30 · 10 | D2: L1FAT32 18:23, L2EXFAT 19:17, L4EXT4 20:46, L4NTFS 22:35 | all PASSED: L1FAT32 3.33 / 8.45, L2EXFAT 0.91 / 9.57, L4EXT4 0.60 / 9.72, L4NTFS 1.97 / 10.64 | D2 ALL CLEAN (10-11 06:15), D2L2EXFAT < 1 MiB |
| OnePlus 7 · 16 | D3: L1EXFAT, L4EXFAT · 10-10 21:39–23:11 | all PASSED: L1EXFAT 1.57 / 24.31, L4EXFAT 1.25 / 22.80 | D3 ALL CLEAN (23:30), both exFAT < 1 MiB |

No PARTIAL, NOT VERIFIED or CONTAMINATED line in any of them.

### Not rows: runs that did not complete

- **Samsung M30, Drive 2, 10-10 09:37.** The next partition after D2VCFAT32: D2VCEXFAT's log
  stops at 09:53 in its correctness section after write verify and unaligned had passed. No
  report. Drive 2 read back ALL CLEAN at 10:07, and D2VCEXFAT was run again at 10:10 (above).
- **Samsung M30, Drive 2, D2BLFAT32, 10-10 23:38.** The queue started it, and the laptop
  session driving the queue ended moments later and took the queue, its log capture and the
  adb server with it; by morning the phone, left on battery, was off the network. The 10-11
  read-back found D2BLFAT32 exactly as at 16:43 (4 reports, the earlier big file): it never
  ran. So the M30's Drive 2 is 9 of 10 on the release; BitLocker + FAT32 is covered on this
  phone by D4BLFAT32 (`ae25575`, 10-09).

---

## 2026-10-07 to 10-10 — the 0.4.1 release candidate, after the exFAT leak

**Builds.** Four builds ran in this period. The app code is identical within each pair:
- `2a6fe4f` and `8655eeb`: the PR #31 release candidate (2a6fe4f only adds the 10-07 run
  records);
- `cfc9a64`: + the benchmark harness fix (wait for unlocks still in progress; count the
  previous tree as free space). Debug benchmark code only;
- `a5f10ae`: + the exFAT delete-leak fix (`deleteNode` frees the clusters at unlink);
- `ae25575`: + the benchmark saving `benchmark-in-progress.txt` after every partition.
  Debug benchmark code only — the app is the same as `a5f10ae`.

**Commit hashes after the merge of #37** (rebase-merge, so new hashes):

| On the branch (cited below) | On `main` | Commit |
|---|---|---|
| `cfc9a64` | `eecf254` | bench: wait for unlocks still in progress; count the deleted tree as free |
| `a5f10ae` | `d330a32` | fix: exFAT deletes did not free the file's space |
| `ae25575` | `e5f76bb` | bench: save the report so far after every partition (PR #39) |
| `2814a8d` | `584c1f2` | verify: fail exFAT volumes holding clusters no file owns (PR #39) |

**Sections, every row:** `free,block,dir,path,seq,random,opens,write,unaligned,correct,bigwrite,fixtures`,
cache default, remount true. **Host** is the laptop read-back checked with
`verify_matrix_drive.py`: each filesystem's own checker, the build baselines, every `bigwrite`
file against its recipe, and — from 2026-10-08 on, branch `verify/exfat-unowned-clusters` —
**exFAT space no file owns** (statvfs used − du > 1 MiB fails). `fsck.exfat` 1.3.2 does not
report that, which is how the leak below passed every earlier check.

### The exFAT leak, and its fix on hardware

On the old code a delete only freed a file's clusters once every handle on its node had been
released — by `close()`, or by the GC for the handles a listing hands out; an unmount first
lost them for good. Fixed in `a5f10ae` (PR #37). Laptop measurements, statvfs used − du:

| Partition | Old code (2a6fe4f / cfc9a64) | Fixed (a5f10ae / ae25575) |
|---|---|---|
| D1EXFAT | **101 MiB** (OnePlus 7) | 188,416 B — identical to the freshly built image (bitmap + upcase table); Pixel 7 Pro and M30 |
| D1BLEXFAT | — | < 1 MiB (Pixel, M30) |
| D2VCEXFAT | — | < 1 MiB (OnePlus) |
| D2L2EXFAT | **67 MiB**, left by the 10-07 M30 runs | still 67 MiB after the OnePlus `a5f10ae` run — no new leak; then restored |
| D3L1EXFAT | **98 MiB** (Pixel) | < 1 MiB (Pixel, M30) |
| D3L4EXFAT | **2190 MiB**: the deleted 2.2 GB file; the next bigwrite hit ENOSPC at 459 MB (Pixel) | < 1 MiB, full 2.2 GB written (Pixel, M30) |
| D4BLEXFAT | **60 MiB** from one run on a clean partition (Pixel) | < 1 MiB (OnePlus, M30) |

Every old-code row was `fsck.exfat`-clean.

### Completed runs

Write / read-after-remount are the 2.2 GB `big.bin` figures in MB/s. "ro" = ext2/ext3/APFS,
write sections SKIPPED by design. Every fixture set listed matched (ALL n MATCHED).

| Device · Android | Drive · build · when | On the phone | Host |
|---|---|---|---|
| Huawei P20 Lite · 9 | D4: D4L1EXT2, D4VCEXT3, D4BLFAT32 · `8655eeb` · 10-07 10:58 | ro ×2; D4BLFAT32 all PASSED, 2.85 / 4.64 | D4 CLEAN (with the next row) |
| Huawei P20 Lite · 9 | D4: L1EXT3, L2EXT2, L2EXT3, L4EXT2, L4EXT3, VCEXT2 · `8655eeb` · 10-07 19:08 | ro ×6, fixtures ALL | D4 ALL CLEAN (10-08 00:08) |
| Pixel 7 Pro · 17 | D3: EXT2, EXT3, L1EXFAT, L1NTFS, L2FAT32, L2NTFS, L2EXT4, L4FAT32 · `2a6fe4f` · 10-07 19:01 | ro ×2; D3L1EXFAT tree PASSED but **big file SKIPPED** (free-space estimate, fixed in cfc9a64 — the leak was already eating its space); others all PASSED: L1NTFS 2.72 / 24.61, L2FAT32 5.43 / 17.97, L2NTFS 2.69 / 24.94, L2EXT4 0.85 / 26.63, L4FAT32 2.90 / 24.55 | fsck CLEAN; leak check later: **D3L1EXFAT 98 MiB FAILED** |
| Pixel 7 Pro · 17 | D3: L4EXFAT, BLNTFS · `cfc9a64` · 10-08 00:10 | **D3L4EXFAT bigwrite FAILED**: `exFAT write failed at offset 458938459` (ENOSPC — the leak); D3BLNTFS all PASSED, 2.66 / 27.18 | fsck CLEAN; leak check: **D3L4EXFAT 2190 MiB FAILED** |
| OnePlus 7 · 16 | D1, all 11 · `2a6fe4f` · 10-07 23:30 | EFI block reads only; APFS ×4 ro; FAT32 8.01 / 24.37; EXFAT 0.88 / 40.04; NTFS 3.11 / 47.66; EXT4 1.22 / 44.10; BLNTFS 3.04 / 28.76 — all PASSED; **D1BLEXFAT big file SKIPPED** (the M30's earlier run had left its 2.3 GB; free-space estimate) | 10 of 10 CLEAN; **D1EXFAT 101 MiB unowned** (measured by hand, df − du, before the leak check existed) |
| Pixel 7 Pro · 17 | D4, all 10 · `cfc9a64` · 10-08 07:37 | ro ×8; D4BLFAT32 5.10 / 23.31, D4BLEXFAT 1.18 / 29.03, all PASSED | 9 of 10: **D4BLEXFAT 60 MiB FAILED** (old code; partition was clean before the run) |
| OnePlus 7 · 16 | D2, all 10 · `a5f10ae` · 10-08 07:59 | all PASSED: VCFAT32 6.42 / 21.00, VCEXFAT 1.58 / 24.20, VCNTFS 2.85 / 26.02, VCEXT4 1.09 / 24.03, L1FAT32 5.95 / 19.89, L1EXT4 1.08 / 24.02, L2EXFAT 1.55 / 23.97, L4EXT4 1.08 / 24.13, L4NTFS 3.05 / 26.25, BLFAT32 5.90 / 22.15 | 9 of 10: D2L2EXFAT 67 MiB — the M30's, unchanged; D2VCEXFAT < 1 MiB |
| Pixel 7 Pro · 17 | D1: EXFAT, BLEXFAT · `a5f10ae` · 10-08 09:07 | all PASSED: 1.46 / 39.46, 1.10 / 29.00 | ALL CLEAN; D1EXFAT 188,416 B (= fresh) |
| Pixel 7 Pro · 17 | D3: L1EXFAT, L4EXFAT · `a5f10ae` · 10-08 10:54 | all PASSED: 1.14 / 27.88, 0.90 / 27.25 (L4EXFAT's full 2.2 GB this time) | ALL CLEAN, < 1 MiB each |
| OnePlus 7 · 16 | D4: BLEXFAT · `a5f10ae` · 10-08 18:49 | all PASSED, 1.58 / 25.05 | ALL CLEAN, < 1 MiB |
| Samsung M30 · 10 | D1, the 10 fixture partitions · `a5f10ae` · 10-08 18:38 | ro ×4; FAT32 4.59 / 10.02, EXFAT 1.21 / 12.34 (0.33 on 8655eeb), NTFS 2.22 / 16.40, EXT4 0.83 / 15.92, BLNTFS 1.96 / 12.09, BLEXFAT 0.88 / 9.92 — all PASSED | 9 of 10: **D1FAT32 FAILED — Samsung mounted it** (below); both exFAT < 1 MiB |
| Samsung M30 · 10 | D3: 8 writable · `ae25575` · 10-09 08:19 | all PASSED: L1EXFAT 0.89 / 9.52, L1NTFS 1.97 / 10.89, L2FAT32 3.39 / 8.32, L2NTFS 1.90 / 11.12, L2EXT4 0.59 / 10.00, L4FAT32 2.10 / 8.48, L4EXFAT 0.68 / 10.04, BLNTFS 1.92 / 12.39 | ALL CLEAN, both exFAT < 1 MiB. D3EXT2/EXT3 ran on `a5f10ae` 10-09 00:18–00:28 (fixtures ALL 21821 / 21883) in the interrupted run below |
| Samsung M30 · 10 | D4, all 10 · `ae25575` · 10-09 19:24 | ro ×8; D4BLFAT32 3.45 / 8.45, D4BLEXFAT 0.94 / 10.87, all PASSED | ALL CLEAN, D4BLEXFAT < 1 MiB |

No PARTIAL, NOT VERIFIED or CONTAMINATED line in any of them.

**D1FAT32 on the M30 (`a5f10ae`), host FAILED.** The same signature as the 10-07 M30 run:
FAT32 dirty flag set (boot sector offset 65 = 01, backup 00) and the free count one cluster off.
Only a kernel FAT driver writes offset 65; libaums never touches it. All 20,995 fixtures, the
2.2 GB file and the 240-file tree verify. It happened when the run ended and the drive was
pulled; Drives 3 and 4, unplugged later while the app still held the stick, came back clean.
D1FAT32 was restored. Recorded as Android's mount, not the app's writes.

### Not rows: runs that did not complete

- **Samsung M30, Drive 2, attempts 2–4.** `8655eeb` 10-07 17:48 and 20:24; `ae25575` 10-09 23:04.
  Each died on `MAX_RECOVERY_ATTEMPTS` with the transfer already stepped down to 16 KiB:
  attempt 2 in D2VCEXT4's bigwrite (block 43,107,840), attempt 3 in D2VCEXT4 (43,794,176),
  attempt 4 in D2VCFAT32's fixture hashing (2,643,624) after its writes had passed (3.96 / 7.34).
  The same M30 ran Drives 1, 3 and 4 for hours without a drop, and the OnePlus ran all of
  Drive 2; this stick and this phone do not hold a link. After attempt 3 the laptop found
  D2VCEXT4 failing e2fsck ("end of extent exceeds allowed value" plus block-bitmap
  differences — the shape an interrupted ext4 write leaves) and D2VCEXFAT failing its checks;
  both were restored. After attempt 4, Drive 2 was ALL CLEAN.
- **Pixel 7 Pro, Drive 2, `a5f10ae`, 10-08.** 18:32: the drive vanished before the first mount
  ("no probed candidates"). 20:14: the powered hub dropped — every device on it detached in the
  same millisecond — two minutes into D2VCFAT32's write test. D2VCFAT32 came back with 2080
  orphaned clusters and a wrong FSInfo count (an interrupted FAT32 write; no journal); restored.
- **Pixel 7 Pro, Drive 1 (8 partitions), `a5f10ae`, 10-09 01:12.** USB lost at 01:26 (direct
  adapter): EFI and D1APFSCI done (fixtures ALL 22129), D1APFSCS fixtures failed mid-read, D1FAT32
  unreadable, the rest skipped. Nothing written. Drive 1 CLEAN afterwards.
- **Samsung M30, Drive 3, `a5f10ae`, 10-09 00:18.** Running slowly but alive; it was unplugged
  around 07:10 on a wrong call that it had died (logcat had gone quiet and a debugger thread
  dump missed the benchmark thread). Its report was never written; D3EXT2/EXT3 results come
  from logcat. Drive 3 CLEAN afterwards. The per-partition save (`ae25575`) exists because of it.
- **Pixel 7 Pro, Drive 4, `2a6fe4f`, 10-07 23:46:** no drive attached; empty report.
- **Huawei P20 Lite, D4BLEXFAT, `8655eeb`, 10-07 20:31:** battery ran out mid-partition.

---

## 2026-10-07 — the 0.4.1 release candidate, `8655eeb`

**Commit hashes after the merge of #31.** The runs, `VENDOR_FIXES.md`, the issues and
PR #31 cite the hashes that `feature/apfs` and `fix/*` had when they were built and
run. `main` requires linear history, so #31 was rebase-merged and every commit
was given a new hash. Same order, same subjects:

| On the branch (cited) | On `main` | Commit |
|---|---|---|
| `048d8bc` | `560b2aa` | testdata: verify the Mac APFS images on Linux, 4 of 4 |
| `e077386` | `ac1e0ba` | vendor: libfsapfs f63c83b (20260921) and 16 libyal libraries |
| `5b3aee3` | `941cdd9` | feat: read APFS drives, plain and encrypted, case-sensitive or not |
| `93db7a4` | `5d28a43` | e2e: a plain drive has no Unmount button; check that instead of clicking it |
| `af5cc72` | `5b4b0b1` | e2e: 47/47 with the four APFS cases, on 9e958fd |
| `45cf743` | `eae6f78` | docs: README lists NTFS, BitLocker and APFS as supported |
| `d6ef7f6` | `7ba40e8` | licence: move the project from GPL-2.0-or-later to GPL-3.0-or-later |
| `808ca5f` | `304fc37` | bench: wait for every unlock to finish, not for the mount count to go quiet |
| `377682f` | `601e558` | bench: write sections report SKIPPED, not FAILED, on a read-only volume |
| `548156f` | `1536480` | exfat: report the volume's own label, not "exFAT" for every volume |
| `ef6d88b` | `9e7bfb5` | bench, app: remounts keep the USB connection; writes mount read-write |
| `afb6e1c` | `3a73144` | bench: bigwrite — a 2.2 GB file and a churned tree, checked by the host |
| `9704489` | `0b0ffd2` | bench, exfat: bigwrite fixes from its first emulator runs; remounts wait for unlocks |
| `354a0c0` | `e40a7bf` | docs: record the first device-matrix run (OnePlus 7, d9594a9) |
| `81d16cc` | `b13bead` | docs: record device-matrix run 2 (OnePlus 7, 904e1da) |
| `ff432b7` | `3fff007` | bench: prove a remount by filesystem object, not by mount id |
| `1327be0` | `214ea61` | fix: unmounting an encrypted APFS volume closed the whole USB stick |
| `299214e` | `3f356a9` | bench, app: re-probe a listed drive whose plain partitions were dropped |
| `6afc729` | `1d2d025` | bench: bigwrite runs only through a live mount |
| `9d1651d` | `1384482` | bench, app: remount only after every unmount's bookkeeping has finished |
| `84459aa` | `8af1df1` | libaums: FAT32 allocation wraps at the last data cluster (V14) |
| `c2242b8` | `eafff62` | docs: map the device-matrix runs' commits across the rebase onto main |
| `952a474` | `ac81d7d` | docs, store: bring the listing and the site up to NTFS, BitLocker and APFS |
| `8ac715b` | `3e6d791` | fix: decrypted volumes refuse reads and writes past their own end |
| `5677881` | `9dee17a` | matrix: the verifier survives, and diagnoses, a damaged VeraCrypt header |
| `d25a179` | `b80d1a2` | matrix: write_matrix_drive.sh rewrites existing partitions in place |
| `23480de` | `adabcc9` | matrix: the verifier finds apfs-fuse and apfsck in matrix/tools by itself |
| `d784c40` | `bffad4b` | docs: record matrix runs 3-6 and the host check that followed them |
| `5f9bf9a` | `8a52dad` | fix: FAT32 moves left duplicate short names; empty files held a cluster |
| `0fda879` | `ee1aa45` | matrix: write_matrix_drive.sh --only no longer exits silently |
| `626699e` | `06a5e05` | matrix: verify --only takes a comma list and refuses unknown labels |
| `778dc07` | `080e0fc` | fix: a GC in the middle of a FAT32 listing threw NullPointerException |
| `d004775` | `2adb17d` | changelog: FAT32 folders could fail to open (V17) |
| `fd054df` | `cc2ca6f` | docs: record matrix run 8 — FAT32 partitions fsck-clean after the tree |
| `96c7843` | `266b725` | docs: record matrix run 9 — FAT32 clean on the V17 build |
| `f3bc53a` | `2c271cf` | fix: FAT32 volumes under 32 MiB refused every write as "volume full" |
| `c4f706b` | `f576a4c` | fix: drives that reject 120 KiB transfers now open (issue #29) |
| `bddc43a` | `f8fa90b` | feat: say why no USB device is listed, not just "Found 0 USB devices" |
| `746e108` | `6494db8` | docs: all four matrix drives built; which stick is which |
| `ed59669` | `0016d2e` | fix: ext4 deletes unlink before freeing, a block group at a time (#33) |
| `8b21b1e` | `5090611` | fix: Android 10 reported mounted drives as failed and forgot their passwords |
| `8655eeb` | `aa6d83f` | bench: write only to prepared fixture volumes, and never create BENCH/ |
| `2a6fe4f` | `c397743` | docs: record the 0.4.1 release-candidate runs on 8655eeb |

Both runs below used the same build, `8655eeb`: E2E 47/47 on it. Sections:
`free,block,dir,path,seq,random,opens,write,unaligned,correct,bigwrite,fixtures`,
cache default, remount true, every partition of the drives attached. Android's
volumes were unmounted before each run (`sm unmount`). Each drive was read back on
the laptop afterwards and checked with `verify_matrix_drive.py`, which runs each
filesystem's own checker, compares against the build baselines, and verifies every
`bigwrite` file against its recipe.

### OnePlus 7 (GM1901) · LineageOS 23.2 (Android 16, SDK 36) · commit 8655eeb — device-matrix Drives 3 + 4

The first run on Drives 3 and 4: 2026-10-06 23:51:23 to 2026-10-07 07:50:21. The
phone charged through the hub throughout (34% → 48%).

| Partition | Container / FS | On the phone | big.bin write / read after remount (MB/s) | Host |
|---|---|---|---|---|
| D3EXT2, D3EXT3 | plain ext2 / ext3 | write sections SKIPPED (read-only by design); fixtures ALL 21821 / 21883 | — | CLEAN, 0 MiB changed |
| D3L1EXFAT | LUKS1 exFAT | write verify, unaligned A+B, correctness A–G, bigwrite ALL PASSED; fixtures ALL 20929 | 0.72 / 22.92 | CLEAN |
| D3L1NTFS | LUKS1 NTFS | all PASSED; fixtures ALL 20920 | 3.22 / 26.79 | CLEAN |
| D3L2FAT32 | LUKS2 FAT32 | all PASSED; fixtures ALL 20913 | 6.73 / 17.84 | CLEAN, fsck.fat clean |
| D3L2NTFS | LUKS2 NTFS | all PASSED; fixtures ALL 20925 | 3.09 / 26.15 | CLEAN |
| D3L2EXT4 | LUKS2 ext4 | all PASSED; fixtures ALL 20939 | 1.11 / 24.65 | CLEAN, e2fsck clean |
| D3L4FAT32 | LUKS2 4K FAT32 | all PASSED; fixtures ALL 20972 | 3.81 / 17.95 | CLEAN |
| D3L4EXFAT | LUKS2 4K exFAT | all PASSED; fixtures ALL 20910 | 0.53 / 23.94 | CLEAN |
| D3BLNTFS | BitLocker CBC-256 NTFS | all PASSED; fixtures ALL 21023 | 3.12 / 29.28 | CLEAN |
| D4{L1,L2,L4,VC}EXT{2,3} (8) | ext2/ext3 in LUKS1, LUKS2, LUKS2 4K, VeraCrypt | write sections SKIPPED (read-only by design); fixtures ALL, 21678–21971 each | — | CLEAN, 0 MiB changed |
| D4BLFAT32 | BitLocker XTS-256 FAT32 | all PASSED; fixtures ALL 20918 | 6.23 / 17.08 | CLEAN |
| D4BLEXFAT | BitLocker CBC-128 exFAT | all PASSED; fixtures ALL 21073 | 0.73 / 24.98 | CLEAN |

No FAILED, PARTIAL, NOT VERIFIED or CONTAMINATED line. **Host: 20 of 20 CLEAN.**

### Samsung Galaxy M30 (SM-M305F) · Android 10 (SDK 29) · commit 8655eeb — device-matrix Drive 1

The second device in the matrix, and the first on Android 10: 2026-10-06 23:43:06
to 2026-10-07 07:57:14. The M30 charged through its hub throughout (100%). All 11
partitions attached, both BitLocker ones included. That they attached is the fix
`8b21b1e` at work; see the note below.

| Partition | Container / FS | On the phone | big.bin write / read after remount (MB/s) | Host |
|---|---|---|---|---|
| EFI | plain FAT32 (macOS's) | "BENCH/MANIFEST.txt not found — block reads only, nothing written" (`8655eeb`) | — | not checked (not a fixture volume) |
| D1APFSCI, D1APFSCS, D1APFSECI, D1APFSECS | APFS | write sections SKIPPED (read-only); fixtures ALL 22129 / 22024 / 21777 / 21911 | — | CLEAN, 0 MiB changed |
| D1FAT32 | plain FAT32 | all PASSED; fixtures ALL 20995 | 4.36 / 12.25 | **FAILED: Android's mount, not the app's writes** (below) |
| D1EXFAT | plain exFAT | all PASSED; fixtures ALL 20963 | 0.33 / 15.64 | CLEAN |
| D1NTFS | plain NTFS | all PASSED; fixtures ALL 21052 | 2.19 / 16.70 | CLEAN |
| D1EXT4 | plain ext4 | all PASSED; fixtures ALL 20854 | 0.82 / 14.17 | CLEAN, e2fsck clean |
| D1BLNTFS | BitLocker XTS-128 NTFS | all PASSED; fixtures ALL 20905 | 2.03 / 12.17 | CLEAN |
| D1BLEXFAT | BitLocker XTS-256 exFAT | all PASSED; fixtures ALL 20898 | 0.26 / 9.48 | CLEAN |

No FAILED, PARTIAL, NOT VERIFIED or CONTAMINATED line on the phone, and no "Max
number of dynamic shortcuts" in logcat.

**D1FAT32, host FAILED.** fsck.fat reported:
- the dirty bit set, and the boot sector differing from its backup at offset 65
  (that same flag);
- "Free cluster summary wrong (83599 vs. really 83594)";
- one unexplained file, `Android/data/.nomedia`.

The directory entries date it: `LOST.DIR`, `Android/data/.nomedia` and
`Android/data/com.samsung.android.app.simplesharing` were all created 2026-10-06
23:35:30–34. That was when Drive 1 was plugged in, a minute before the first run
started. Samsung's Android mounted the partition and created those, and the app then
claimed the stick from under it (`force=true`), so the volume was never unmounted.
Every file the app wrote from 00:17 on is intact: big.bin and all 240 tree files
match. No duplicate directory entry, and no empty file holding a cluster: V15 and
V16 hold on this device too. This is the takeover of an OS-mounted drive, deferred
since runs 1–2, not a regression in this release.

**#33 on hardware.** D1EXT4 still held run 7's 2.2 GB big.bin. The bigwrite step
began at 03:13:18 and the new file finished writing at 03:56:28.8 after 2564 s, so
deleting the old file and tree took about 26 s. The same delete was still running
after 77 minutes on the Huawei before the fix. e2fsck is clean afterwards.

Throughput on the M30 is roughly a third of the OnePlus's for the same container and
filesystem. exFAT and software BitLocker are the slowest. That is a figure, not a
fault.

**Before this run, on `ed59669`.** The first M30 attempt found two bugs, and was
stopped once they were understood:
- On Android 10, a share shortcut threw "Max number of dynamic shortcuts exceeded"
  after about the fourth mount. In attemptUnlock's catch that reported a mounted
  drive as failed, deleted its saved password, and ran onComplete twice, so the
  run started without the BitLocker partitions. Fixed in `8b21b1e`.
- The benchmark wrote to the Mac's EFI partition, because run 7's report writer had
  created `BENCH/` there. Fixed in `8655eeb`.

That attempt left no complete report and is not a row.

### OnePlus 7 · Android 16 · commit 8655eeb — V18 on a 30 MiB FAT32 SD card

FAT32 under 32 MiB, the layout V18 fixes: `TotSec16 = 61440`, `TotSec32 = 0`,
60462 clusters. Drive D's SD card was repartitioned for it, which erased the old
drive D volumes, and the image was built by `mkfs.vfat` on the host with
`BENCH/MANIFEST.txt` added. Sections `free,block,dir,write,unaligned,correct,fixtures`.
- **On the phone:** capacity 30 MiB (upstream libaums read 0); write verify 16 MiB
  ALL PASSED across a remount; unaligned A+B PASS; correctness A–F ALL PASSED (G
  skipped, no large file on this volume). Before V18 every write here failed
  "FAT32 volume is full".
- **Host:** `fsck.fat -n` clean, apart from the warning every FAT32 this small gets,
  which the fresh image also got. Dirty flag clear, layout unchanged.

### Not rows: two runs that did not complete

- **Samsung M30, Drive 2, `8655eeb`, 2026-10-07 08:3x–10:54.** D2VCFAT32 passed
  everything (fixtures ALL 20958). Then at 10:54:30 the M30 lost its whole USB hub
  (VMM7100), the stick and the hub's LAN port in one event, partway through
  D2VCEXFAT's 2.2 GB write. libaums failed with `MAX_RECOVERY_ATTEMPTS`. The drive
  stopped responding, so there is no result. D2VCEXFAT must be checked before its
  next use.
- **Huawei P20 Lite, Drive 2, `96c7843`, 2026-10-05/06.** Stopped at 9% battery
  while deleting a 2.2 GB file on D2L1EXT4. That run found #33.

## 2026-10-05

### OnePlus 7 (GM1901) · LineageOS 23.2 (Android 16, SDK 36) · build 0.4.1 (47) commit fd054df — device-matrix FAT32 partitions, run 9

The four FAT32 partitions again, on the build with V17 (the listing GC race), as
they were left by run 8 (host-verified CLEAN). Sections:
`free,block,dir,path,seq,random,opens,write,unaligned,correct,bigwrite,fixtures`,
cache default, remount true, `--es drive D1FAT32,D2VCFAT32,D2L1FAT32,D2BLFAT32`.
Started 19:37:04, ended 20:44:58. Android's volumes unmounted before, none mounted
after; USB power, battery 100%.

| Partition | Container | On the phone | big.bin write / read after remount (MB/s) | Host |
|---|---|---|---|---|
| D1FAT32 | plain | dense opens 50+50; write verify, unaligned A+B, correctness A–G, bigwrite (240 tree files) ALL PASSED; fixtures ALL 20995 | 8.27 / 27.15 | **CLEAN**, fsck.fat clean, 240/240 |
| D2VCFAT32 | VeraCrypt | all PASSED (245); fixtures ALL 20958 | 6.30 / 18.80 | **CLEAN**, 245/245 |
| D2L1FAT32 | LUKS1 | all PASSED (250); fixtures ALL 20953 | 6.41 / 18.49 | **CLEAN**, 250/250 |
| D2BLFAT32 | BitLocker | **dense opens 50+50 (FAILED in run 8)**; all PASSED (246); fixtures ALL 20974 | 6.37 / 20.39 | **CLEAN**, 246/246 |

No FAILED, PARTIAL, NOT VERIFIED or CONTAMINATED line, and no "exceeds" or FATAL
EXCEPTION in logcat. All 20 partitions were host-verified CLEAN afterwards; the 16
others still hold run 7's files.

The race was intermittent, so a clean run cannot prove V17 on its own:
`Fat32ListGcRaceTest` does that on the host. What this run shows is that the build
passes on hardware the step that failed on it in run 8. It is also the second
consecutive fsck-clean `bigwrite` tree on all four FAT32 partitions (V15, V16).

### OnePlus 7 (GM1901) · LineageOS 23.2 (Android 16, SDK 36) · build 0.4.1 (47) commit 626699e — device-matrix FAT32 partitions, run 8

Re-run of the four FAT32 partitions on the build with V15 and V16 (`5f9bf9a`). They
were first restored from their build images (`write_matrix_drive.sh --only`), and
the host verified them CLEAN at 0 MiB changed. The other 16 were left as run 7
left them, and verified unchanged by the restore. Sections:
`free,block,dir,path,seq,random,opens,write,unaligned,correct,bigwrite,fixtures`,
cache default, remount true, `--es drive D1FAT32,D2VCFAT32,D2L1FAT32,D2BLFAT32`.
Started 17:49:21, ended 18:56:36. Android's volumes unmounted before, none mounted
after; USB power, battery 100%.

| Partition | Container | On the phone | big.bin write / read after remount (MB/s) | Host |
|---|---|---|---|---|
| D1FAT32 | plain | write verify, unaligned A+B, correctness A–G, bigwrite (240 tree files) ALL PASSED; fixtures ALL 20995 | 7.12 / 23.97 | **CLEAN**: fsck.fat clean, big.bin + 240/240 tree OK |
| D2VCFAT32 | VeraCrypt | all PASSED (245 tree files); fixtures ALL 20958 | 7.07 / 17.30 | **CLEAN**, 245/245 |
| D2L1FAT32 | LUKS1 | all PASSED (250 tree files); fixtures ALL 20953 | 6.27 / 17.71 | **CLEAN**, 250/250 |
| D2BLFAT32 | BitLocker | **dense opens FAILED `java.lang.NullPointerException`**; everything else PASSED (246 tree files); fixtures ALL 20974 | 6.66 / 19.33 | **CLEAN**, 246/246 |

**V15 and V16 hold on hardware.** The same tree that left duplicate entries and a
cluster-holding empty file on all four in run 7 is fsck-clean on all four. The host
check covered all 20 partitions: the 16 others are CLEAN, still holding run 7's
files.

**The dense-opens failure** is V17 (`778dc07`). libaums' `listFiles` read its weak
handle cache twice, and a GC between the reads made the second null. It came right
after 2.1 GB of sequential reads. The harness logged only the exception's message,
so the cause was found afterwards: the race was reproduced on the host by
`Fat32ListGcRaceTest`. This build does not contain V17, so the failure stands as
recorded.

### OnePlus 7 (GM1901) · LineageOS 23.2 (Android 16, SDK 36) · build 0.4.1 (47) commit 23480de — device-matrix Drives 1 + 2, run 7

The first run on the restored drives, and the first with the FAT32 allocation bound
(V14) and the decrypted-device bounds. Sections:
`free,block,dir,path,seq,random,opens,write,unaligned,correct,bigwrite,fixtures`,
cache default, remount true, all partitions. Started 2026-10-04 16:42:32 and ended
04:05:03, 11 h 23 min. All 21 attached. Android's volumes were unmounted with
`sm unmount` before the start, and none were mounted at the end. Screen interactive
throughout.

**On the phone: every section passed on every partition.** No FAILED, PARTIAL, NOT
VERIFIED or CONTAMINATED line; no "exceeds" or FATAL EXCEPTION in logcat.

| Partition | Container / FS | On the phone | big.bin write / read after remount (MB/s) |
|---|---|---|---|
| EFI | plain FAT32 (macOS's) | block reads only | — |
| D1APFSCI, D1APFSCS, D1APFSECI, D1APFSECS | APFS, plain and encrypted | write sections SKIPPED (read-only); fixtures ALL 22129 / 22024 / 21777 / 21911 MATCHED | — |
| D1EXFAT | plain exFAT | write verify, unaligned A+B, correctness A–G, bigwrite ALL PASSED; fixtures ALL 20963 | 0.78 / 37.13 |
| D1FAT32 | plain FAT32 | all PASSED; fixtures ALL 20995 | 8.45 / 25.66 |
| D1NTFS | plain NTFS | all PASSED; fixtures ALL 21052 | 3.52 / 47.71 |
| D1EXT4 | plain ext4 | all PASSED; fixtures ALL 20854 | 1.21 / 44.34 |
| D1BLNTFS | BitLocker NTFS | all PASSED; fixtures ALL 20905 | 3.21 / 29.31 |
| D1BLEXFAT | BitLocker exFAT | all PASSED; fixtures ALL 20898 | 0.71 / 24.56 |
| D2VCFAT32 | VeraCrypt FAT32 | all PASSED; fixtures ALL 20958 | 7.11 / 17.34 |
| D2VCEXFAT | VeraCrypt exFAT | all PASSED; fixtures ALL 20974 | 0.72 / 24.14 |
| D2VCNTFS | VeraCrypt NTFS | all PASSED; fixtures ALL 20919 | 3.07 / 26.49 |
| D2VCEXT4 | VeraCrypt ext4 | all PASSED; fixtures ALL 21071 | 1.10 / 25.38 |
| D2L1FAT32 | LUKS1 FAT32 | all PASSED; fixtures ALL 20953 | 6.38 / 17.65 |
| D2L1EXT4 | LUKS1 ext4 | all PASSED; fixtures ALL 21024 | 1.09 / 25.39 |
| D2L2EXFAT | LUKS2 exFAT | all PASSED; fixtures ALL 20942 | 0.72 / 24.46 |
| D2L4EXT4 | LUKS2 4K ext4 | all PASSED; fixtures ALL 20888 | 1.08 / 25.51 |
| D2L4NTFS | LUKS2 4K NTFS | all PASSED; fixtures ALL 20927 | 3.14 / 26.70 |
| D2BLFAT32 | BitLocker FAT32 | all PASSED; fixtures ALL 20974 | 6.67 / 19.09 |

**Host verification** (`read_matrix_drive.sh`, then `verify_matrix_drive.py` against
the build baselines): **16 of 20 CLEAN, all four FAT32 partitions FAILED fsck.fat.**

- The 16 others: checker clean (apfsck, fsck.exfat, ntfs_check + ntfsfix, e2fsck -fn),
  every read-set file matching, and every `bigwrite` file — big.bin 2,200,000,000 B
  and the 240–250 tree files — matching its keystream recipe.
- D1FAT32, D2VCFAT32, D2L1FAT32, D2BLFAT32: read set intact, big.bin and every tree
  file matching, **and fsck.fat failing** with "Duplicate directory entry" in
  `BENCH_TREE` on all four. D1FAT32 and D2BLFAT32 also have the tree's empty `f0.bin`
  holding a cluster, "File size is 0 bytes, cluster chain length is > 0 bytes", with
  the free count off by one.

Both are libaums bugs, now V15 and V16 in `VENDOR_FIXES.md`:
- V15: a move kept the short name from the file's old directory, where it was unique.
- V16: a new file was given a cluster before it was ever written.

The V14 overrun and the cross-partition writes did not recur. Contents were right
everywhere, so only the filesystem's own checker could see this: the case `AGENTS.md`
describes. `Fat32MoveFsckTest` reproduces both bugs (and a third, a moved directory's
stale `..`) on the old code.

## 2026-10-04

### Device-matrix Drives 1 + 2 — host verification after runs 3–6, and restore

Read back on the laptop after run 6 (`scripts/read_matrix_drive.sh`, then
`scripts/verify_matrix_drive.py` against the build baselines). The state is
cumulative over runs 3–6, since the drives were not moved between them.

| Partition | Checker | Result |
|---|---|---|
| D1APFSCI, D1APFSCS, D1APFSECI, D1APFSECS | apfsck (plain) / n/a (encrypted) | CLEAN, 0 MiB changed |
| D1EXFAT, D1NTFS, D1EXT4, D1BLNTFS, D1BLEXFAT | fsck.exfat / ntfs_check + ntfsfix -n / e2fsck -fn | CLEAN; every `bigwrite` file (2,200,000,000 B big.bin, 244–250 tree files) matches its keystream |
| D2VCNTFS, D2VCEXT4, D2L1FAT32, D2L1EXT4, D2L2EXFAT, D2L4EXT4, D2L4NTFS, D2BLFAT32 | as above | CLEAN; changes are the runs' own BENCH_* files and reports |
| **D1FAT32** | fsck.fat | **FAILED** — `Cluster 1430795 out of range (1430798 > 1430797)`; `/BENCH_BIG/big.bin` 0 bytes with a cluster chain; free-cluster summary wrong. Read set intact (20995/20995). |
| **D2VCFAT32** | fsck.fat | **FAILED** — the same signature (`Cluster 1430732 out of range`). Read set intact (20958/20958). |
| **D2VCEXFAT** | — | **DESTROYED** — VeraCrypt primary header damaged; the backup header decrypts, but nothing recognisable follows. 4,891,905 sectors (2.4 GB) differ from the build, sectors 0..983 and many ranges from 8,197 on. |

Root causes, both fixed before run 7:

- **libaums FAT32 allocated past the data area** (`84459aa`, VENDOR_FIXES V14). The
  FAT has entries past the last data cluster, all zero, and the allocator scanned up
  from the FSInfo hint with no bound and no wrap. On D1FAT32, `SlicedBlockDevice`
  refused the write ("Write exceeds slice bounds"), which left the 0-byte file with a
  chain. `Fat32AllocBoundsTest` fails on the old code: the image grows by 29,184 bytes.
- **The decrypted devices had no bounds**, so D2VCFAT32's runaway clusters went
  straight through `NativeDecryptedBlockDevice` into the next partition, D2VCEXFAT,
  across runs 3, 4 and 6 (`8ac715b`, `requireInRange` on every decrypting device and
  on `CachedBlockDevice.writeBlocks`). `LuksSectorSizeTest.checkBounds` fails on the
  old code for luks1/512 and luks2/4096.

All 20 partitions were then rewritten from their build images
(`write_matrix_drive.sh`, REWRITE mode), read back, and verified: **all 20 CLEAN, 0 MiB
changed** against the build baselines.

### OnePlus 7 (GM1901) · LineageOS 23.2 (Android 16, SDK 36) · build 0.4.1 (47) commit 9e6397e — device-matrix Drives 1 + 2, run 5

Started 07:06:08. Sections:
`free,block,dir,path,seq,random,opens,write,unaligned,correct,bigwrite,fixtures`,
cache default, remount true. All 21 partitions attached; screen interactive throughout.

| Partition | Container / FS | Verdict |
|---|---|---|
| EFI | plain FAT32 (macOS's) | no BENCH/; block reads only |
| D1APFSCI, D1APFSCS | plain APFS | write sections SKIPPED (read-only); fixtures ALL 22129 / ALL 22024 MATCHED |
| D1APFSECI, D1APFSECS | encrypted APFS | write sections SKIPPED (read-only); fixtures ALL 21777 / ALL 21911 MATCHED |
| D1FAT32 | plain FAT32 | write verify PARTIAL (remount not performed); unaligned NOT VERIFIED; correctness: no live mount; bigwrite wrote 2,200,000,000 B at 8.61 MB/s, then NOT VERIFIED (drive did not come back); fixtures ALL 20995 MATCHED |
| D1EXFAT, D1NTFS, D1EXT4 | plain | not mounted at the start of their turn — skipped |
| D1BLNTFS | BitLocker NTFS | write verify, unaligned A+B, correctness A–G ALL PASSED; bigwrite ALL PASSED after remount (big.bin 3.22 MB/s write, 29.26 MB/s read; 246 tree files); fixtures ALL 20905 MATCHED |
| D1BLEXFAT | BitLocker exFAT | write verify, unaligned A+B, correctness A–G ALL PASSED; bigwrite ALL PASSED after remount (big.bin 0.71 MB/s write, 23.58 MB/s read; 248 tree files); fixtures ALL 20898 MATCHED |
| D2VCFAT32 | VeraCrypt FAT32 | write verify PARTIAL; unaligned FAILED (could not create BENCH_UNALIGNED); correctness: no live mount; bigwrite could not delete the previous BENCH_BIG/BENCH_TREE (block device closed) |
| D2VCEXFAT … D2BLFAT32 (9) | | not mounted at the start of their turn — skipped |

Three faults in the app, fixed in `15b8448` before run 6:

- **Plain partitions were not remounted** after a remount on a drive that also held
  encrypted ones; `reprobeHeldDevices` now re-probes them too.
- **Drive 2 was lost** because unmount bookkeeping finished up to 70 s after the
  remount had already started (`unmountsInFlight`).
- **bigwrite wrote through a dropped mount**; it now checks that the mount is live.

Host verification: above, after runs 3–6.

### Runs 3, 4 and 6 — stopped, no report

Each was stopped once logcat showed a fault that made the rest of the run pointless.
None wrote a report (the `benchmark.txt` on the phone still held the previous run's),
so there is no row to give. They are listed because their writes are in the host
check above.

- **Run 3**, commit `f364ae9`: every remount "did not change the mount identity",
  so the remount proof was always false. Fixed in `d355f0f` by comparing filesystem
  objects instead of mount IDs.
- **Run 4**, commit `d355f0f`: Drive 1 dropped at the first remount. Unmounting
  encrypted APFS closed the slice, and with it the whole USB connection. Fixed in
  `9e6397e`.
- **Run 6**, commit `15b8448`, `--es drive D1FAT32,D1EXFAT,D1NTFS,D1EXT4,D2`:
  "Write exceeds slice bounds" on D1FAT32 and "read … exceeds device" on D2VCFAT32.
  These are the two root causes above.

## 2026-10-03

**Commit hashes on these dates.** The runs below were built from `feature/apfs`, which
was rebased onto `main` on 2026-10-04 after #27 and #28 were merged. The rows keep the
hashes the reports were stamped with; the same commits after the rebase are:

| In the reports | After the rebase | Commit |
|---|---|---|
| `d9594a9` | `d6ef7f6` | licence: move the project to GPL-3.0-or-later (run 1) |
| `904e1da` | `ef6d88b` | remounts keep the USB connection; writes mount read-write (run 2) |
| `f364ae9` | `81d16cc` | docs: record run 2 (run 3) |
| `d355f0f` | `ff432b7` | prove a remount by filesystem object (run 4) |
| `9e6397e` | `1327be0` | fix: unmounting encrypted APFS closed the whole stick (run 5) |
| `15b8448` | `9d1651d` | remount only after every unmount's bookkeeping (run 6) |


### OnePlus 7 (GM1901) · LineageOS 23.2 (Android 16, SDK 36) · build 0.4.1 (47) commit 904e1da — device-matrix Drives 1 + 2, run 2

Same drives, hub and sections as run 1; started 14:40:46, all 21 partitions attached
(the read-only, lost-remount and wait-for-unlocks fixes in). Screen interactive
throughout.

| Partition | Container / FS | Verdict |
|---|---|---|
| D1APFSCI | plain APFS | write sections SKIPPED (read-only); fixtures ALL 22129 MATCHED |
| D1APFSCS | plain APFS | write sections SKIPPED (read-only); fixtures ALL 22024 MATCHED |
| D1FAT32 | plain FAT32 | write verify PARTIAL (remount pass not performed — drive did not come back); unaligned FAILED (no working directory); correctness: no live mount; fixtures FAILED (USB block device is closed) |
| D1EXFAT, D1NTFS, D1EXT4, D1APFSECI, D1APFSECS, D1BLNTFS, D1BLEXFAT | | not mounted at the start of their turn — skipped |
| D2VCFAT32 | VeraCrypt FAT32 | write verify ALL PASSED; unaligned NOT VERIFIED; correctness: no live mount; fixtures FAILED (closed) |
| D2VCEXFAT, D2VCNTFS, D2VCEXT4 | VeraCrypt | not mounted at the start of their turn — skipped |
| D2L1FAT32 | LUKS1 FAT32 | write verify ALL PASSED (16 MiB at 0.46 MB/s); unaligned NOT VERIFIED; correctness: no live mount; fixtures FAILED (closed) |
| D2L1EXT4 | LUKS1 ext4 | write verify ALL PASSED; unaligned A, B PASS; correctness NOT VERIFIED; fixtures FAILED (closed) |
| D2L2EXFAT | LUKS2 exFAT | write verify ALL PASSED; unaligned NOT VERIFIED; correctness: no live mount; fixtures FAILED (unmounted) |
| D2L4EXT4 | LUKS2 4K ext4 | write verify ALL PASSED; unaligned A, B PASS; correctness NOT VERIFIED; fixtures FAILED (closed) |
| D2L4NTFS | LUKS2 4K NTFS | write verify ALL PASSED; unaligned A, B PASS; correctness ALL PASSED (A–G, incl. the 2100 MiB file); fixtures ALL 20927 MATCHED |
| D2BLFAT32 | BitLocker FAT32 | write verify PARTIAL; unaligned and correctness NOT VERIFIED ("mount identity did not change"); fixtures ALL 20974 MATCHED |

Two causes, both outside the drives:

- **Drive 1 dropped off the USB bus at 15:06:41** and re-enumerated (kernel
  `usb-storage 2-1.2: USB Mass Storage device detected`). Android bound it first and
  mounted D1FAT32, D1EXFAT, D1NTFS and D1EXT4 read-write from 15:06:42 (after
  `fsck_msdos` and `fsck.exfat`), and they stayed mounted until `sm unmount` at about
  15:50. Why the stick dropped is not known: logcat had rotated past it. **Anything the
  host check finds on those four not explained by the runs is Android's.**
- **The remount wait raced the unlocks.** A remount returned as soon as its own drive
  was back, with other unlocks still queued; the next section's unmount then waited on
  deviceMutex for its bookkeeping, candidates were missing from the next mount request,
  and drives "did not come back". Fixed in `2f4dd2c` (`awaitUnlocks`). "Mount identity
  did not change" on D2BLFAT32 is the same race seen from the other side.

Host verification: after run 3 — the drives were not moved.

### OnePlus 7 (GM1901) · LineageOS 23.2 (Android 16, SDK 36) · build 0.4.1 (47) commit d9594a9 — device-matrix Drives 1 + 2, run 1

The first run on the device-matrix drives (`docs/TEST_DATA.md` §16): Drives 1 and 2,
two 62 GB PNY "USB 3.2.1 FD" sticks on one powered hub, 21 partitions between them.
Sections: `free,block,dir,path,seq,random,opens,write,unaligned,correct,fixtures`,
cache default, remount true. Started 13:49:53, screen interactive throughout.

**Only 11 of the 21 partitions were measured.** The benchmark ended its mount wait
when the mount count had been still for 3 s, while ten unlocks were still queued behind
the LUKS1 keyslots (2.8M PBKDF2 iterations each). Fixed in `10f721e`.

| Partition | Container / FS | Verdict |
|---|---|---|
| EFI | plain FAT32 (macOS's) | no BENCH/; block reads only |
| D1APFSCI | plain APFS, case-insensitive | fixtures: ALL 22129 MATCHED; write sections FAILED as read-only (should be SKIPPED, fixed in `1e69e8b`) |
| D1APFSCS | plain APFS, case-sensitive | fixtures: ALL 22024 MATCHED; write sections as above |
| D1FAT32 | plain FAT32 | write verify PARTIAL (2 of 3 passes — "the drive did not come back after unmounting"); unaligned FAILED; correctness: no live mount; fixtures FAILED (USB block device is closed) |
| D1EXFAT, D1NTFS, D1EXT4 | plain | not mounted at the start of their turn — skipped |
| D2VCFAT32 | VeraCrypt FAT32 | fixtures: ALL 20958 MATCHED; write sections FAILED: mounted read-only |
| D2VCEXFAT | VeraCrypt exFAT | fixtures: ALL 20974 MATCHED; write sections FAILED: mounted read-only |
| D2VCNTFS | VeraCrypt NTFS | fixtures: ALL 20919 MATCHED; write sections FAILED: mounted read-only |
| D2VCEXT4 | VeraCrypt ext4 | fixtures: ALL 21071 MATCHED; write sections FAILED: mounted read-only |

Three harness faults, all fixed in `904e1da` before run 2:

- **Read-only mounts.** The phone's "mount encrypted partitions read-only by default"
  is on, and the benchmark's mount followed it.
- **A remount lost Drive 1.** `remountAndProve` unmounted every drive; the mount
  request re-probed USB only when no candidates were listed, and Drive 2's locked
  candidates kept the list non-empty, so Drive 1 was never reopened.
- **Android took the released drive.** At 14:14:59–14:15:19 vold ran `fsck_msdos` and
  `fsck.exfat` on Drive 1 and mounted D1FAT32, D1EXFAT, D1NTFS and D1EXT4 read-write
  (StorageManagerService in logcat). They were unmounted with `sm unmount` at about
  14:30. **Any change the host check finds on those four not explained by the runs is
  Android's**, not the app's — and is what this fault would do to a user's drive.

libexfat also warned "volume was not unmounted cleanly" on D1EXFAT at the very first
mount, while the read-back taken before the phone shows the flag clear: most likely
Android had mounted it on plug-in before the app claimed the stick.

Host verification: after run 2, below — the drives were not moved between runs.

## 2026-10-01

### OnePlus 7 (GM1901) · LineageOS 23.2 (Android 16, SDK 36) · build 0.4.1 (47) — drive D p3, plain NTFS `NTFSPLAIN`

First NTFS runs, on the libntfs-3g driver. Drive D in its Realtek card reader,
plugged in directly, on battery at 37–38% (below the procedure's ~40%; no
drop-out occurred). Screen on, unthrottled at both ends. The partition was
empty when the work started.

**Host checks were done over adb, not by moving the card.** `VolumeDumpReceiver`
copies every cluster `$Bitmap` marks in use (plus both boot sectors) under the
filesystem lock and past the block cache; `scripts/undump_volume.py` rebuilds a
sparse image, which `ntfs_check.py`, `ntfsfix -n` and the reference ntfs-3g FUSE
driver then read. `verify_volume.sh` / `volume_baseline.sh` were **not** run —
there is no pre-run baseline for this partition.

**Android mounts this partition itself.** The phone runs LineageOS 23.2
(`23.2-20260920-NIGHTLY-guacamoleb`), not OxygenOS. LineageOS's vold adds NTFS (its
own ntfs-3g 2022.10.3, `/system/bin/mount.ntfs`) and ext4 for public volumes, which
stock AOSP does not, so this behaviour is specific to that ROM. vold
mounted p3 read-write (hidden, `mountFlags=0`) every time the reader was
released; each time the app claimed the reader, that mount was cut off with
`Failed to sync device: I/O error`. Every host check below was taken after at
least one such cut-off and found the volume clean — but it is the same race that
leaves ext4 needing recovery, and a cut-off during an Android-side write would not
be.

**Commit hashes in these two rows were rewritten twice after the runs**, each time
with no change to any tree: first when the branch's author email was changed to the
GitHub noreply address before its first push (`git filter-branch --env-filter`), then
when PR #21 was merged with "Rebase and merge". The reports on the drive carry the
labels the APKs were built with; on `main` they are:

| Built as | After the email rewrite | On `main` | Tree |
|---|---|---|---|
| `8ef3062` | `42111e3` | `55cc5eb` | `630e7e0` |
| `863bfbf` | `bda3777` | `c976668` | `0253c55` |
| `b9d6b9e` | `32884cc` | `54adc2e` | `89aa887` |

Each row's commits have the identical tree (`git rev-parse <sha>^{tree}`).

Three broadcasts before run 1 produced no result and are not rows: two because
`--es cache …` forces an unmount (any `cache` extra sets `remount`, whatever
`--es remount` says) and a plain partition cannot be remounted without
credentials — `NO DRIVES MOUNTED`; one because the drive was still unmounted from
that.

**Run 1 — commit `8ef3062` (on main: `55cc5eb`, see below), clean tree.** Sections `free,block,dir,path,seq,random,opens,write,unaligned,correct,saf`.
Report `otgbench-GM1901-20261001-123609.txt`, on the drive.

| Field | Value |
|---|---|
| block read | 1.45 / 28.45 / 40.80 / 31.78 MB/s |
| dir, seq, random | not measured — no fixture tree on the partition yet |
| write | 16 MiB → 2.72 MB/s |
| write verify | **PARTIAL 2/3** (cached, cache-dropped; no remount — plain partition, no credentials) |
| unaligned | **NOT VERIFIED** on device — judged on the host instead, below |
| correctness | **NOT VERIFIED** on device — judged on the host instead, below |
| saf | provider 12.90 MB/s, direct 17.56 MB/s (1.36×), 2 streams 14.43 MB/s |
| host, after | dump 60 MiB: `ntfs_check` **clean** (42 records, 11,925 clusters), `ntfsfix -n` **OK**. Through the reference ntfs-3g driver, every file the unaligned and correctness cases left matches its expected bytes — `tail.bin`, `trunc.bin`, `neighbour.bin`, `victim.bin`, `offsets.bin`, `appends.bin`, `fresh.bin`, `tiny.bin` — and `gone.bin` / `slackfill.bin` are deleted: **8 of 8 + 2 deletions** |

**Fixture tree written by a different implementation.** 509 files + `MANIFEST.txt`
(511 entries: 508 file hashes, 3 directory listings — empty, 600-byte resident,
4097-byte, 24 MiB, Unicode and 190-character names, a 10-deep path, a 500-entry
directory) were pushed through **Android's own ntfs-3g** (vold), with
`sm set-force-adoptable on` to expose the volume at `/storage` and `default`
restored afterwards. Hashes computed on the laptop. Android's MediaProvider also
created its standard folders (DCIM, Music, …) on the volume.

**Run 2 — APK labelled `863bfbf-dirty`; it contained exactly `b9d6b9e`** (on main: `c976668` / `54adc2e`) (built
seconds before that commit, no edit in between; the delta is the dump's
allocated-cluster filter, outside every code path this run measures). Sections
`free,dir,path,fixtures`.

| Field | Value |
|---|---|
| fixtures | **ALL 511 MATCHED** the host-computed hashes, including the 500-entry listing; 24 MiB file read at 22.22 MB/s |
| host, after | dump 88 MiB: `ntfs_check` **clean** (585 records, 18,128 clusters), `ntfsfix -n` **OK**; all 508 fixture files match through the reference driver |

---

## 2026-09-29

### Samsung Galaxy M30 (SM-M305F) · Android 10 (SDK 29) · build 0.4.0 (46) commit 50c62ac — drive D, p2 plain ext4 + p1 VeraCrypt + ext4

The double-mount fix `8b70e79` in place (`50c62ac` is docs on top). Clean tree,
installed immediately before, awake and unthrottled at both ends, on battery at
56%, drive plugged in directly. Drive D had been host-checked clean just before.
p2 mounted **once** (`Mount request: remounting plain Partition 2` after the
startup unmount), p1 read-write by its per-partition choice.

| Field | p2 plain ext4, `PLAINEXT4` | p1 VeraCrypt + ext4, `VCEXT4` |
|---|---|---|
| block read | 1.10 / 19.12 / 19.92 / 23.67 MB/s | 4.02 / 12.62 / 12.09 / 10.47 MB/s |
| seq read | 20.23 / 20.08 / 14.77 MB/s | 10.52 / 10.61 / 10.62 MB/s |
| random read | 5.3 ms each, 188.0 IOPS | 10.0 ms each, 99.7 IOPS |
| write | 16 MiB → 2.87 MB/s | 16 MiB → 2.70 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) | **ALL PASSED** |
| unaligned | **A + B PASS** | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED** | **ALL 5 MATCHED** |
| e2fsck / compare | **CLEAN**; vs the post-repair baseline only the Huawei 19:54 and this run's reports (+`INDEX.txt`), free inodes −2 / blocks −4 — the stopped run's `BENCH_WRITE/verify.bin` is gone, replaced and cleaned up by this run's `write verify` | **CLEAN**; the only change since the last check is this run's report |

Report `otgbench-SM-M305F-20260929-202520.txt`, on both partitions. The Samsung's
first VeraCrypt + ext4 and plain ext4 results — its last two empty cells.

### OnePlus 7 (GM1901) · Android 16 (SDK 36) · build 0.4.0 (46) commit 232887a — LUKS1 + ext4

Release-candidate code (single-partition drive, so not affected by the plain
double-mount fixed in `8b70e79`). Clean tree, installed immediately before,
awake and unthrottled at both ends, on battery at 60%. The partition was set
read-write (Read-only mode is on for this phone). The drive was host-checked
clean after its Huawei run and not used since.

| Field | Value |
|---|---|
| Report | `otgbench-GM1901-20260929-201229.txt`, on the drive |
| block read | 2.22 / 11.53 / 19.54 / 18.77 MB/s |
| seq read | 13.28 / 13.33 / 13.42 MB/s |
| random read | 3.0 ms each, 330.3 IOPS |
| write | 16 MiB → 0.60 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED the host-computed hashes** |
| e2fsck | **CLEAN** — `LUKS1EXT4: 20041/3792896 files, 927645/15142400 blocks` |
| baseline compare | since the check after the Huawei run, one addition: this run's report (`INDEX.txt` modified). Free blocks and inodes each down by one more; checksums changed with them. Nothing else. |

### Samsung M30, drive D — stopped: p2 mounted twice (no result, not a run)

Build `232887a`, started 20:08. The run's mount list showed **two** `ext4 Drive`
mounts of p2 alongside p1: the app's auto-mount of p2 from launch was still in
flight when the benchmark's mount request (`7b5e3bb`) asked for plain partitions,
saw none mounted, and mounted p2 again. The write section had already run on one
of the two — `verify (cached)` and `verify (cache dropped)` matched — before the
run was force-stopped at the remount step. The other mount was idle; ext4 writes
nothing at unmount. No result, so no row. **Host check afterwards: both partitions
CLEAN.** p1: only reports since its baseline. p2: the Huawei 19:54 report and
`BENCH_WRITE/verify.bin` — the stopped run's 16 MiB test file, never cleaned up —
with free blocks −4,099 (4,096 for the file plus metadata) and free inodes −3
(report, directory, file). The double mount did no damage. Fixed in the commit after this one (`mountPlainDevice` refuses
a partition already mounted or being mounted).


### Pixel 10 Pro XL · Android 17 (SDK 37) · build 0.4.0 (46) commit eb4ff66 — VeraCrypt + exFAT and VeraCrypt + FAT32

Release-candidate code. Clean tree, installed immediately before, awake and
unthrottled at both ends, AC powered at 79%. Both partitions set read-write
(Read-only mode is on for this phone). Both drives were host-checked clean just
before (exFAT after the OnePlus run, FAT32 after the Samsung run).

| Field | VC + exFAT, `exFAT` | VC + FAT32, `VCFAT` |
|---|---|---|
| seq read (512 KiB) | 32.25 MB/s | 21.16 MB/s |
| random read | 2.9 ms each, 346.5 IOPS | 5.9 ms each, 169.9 IOPS |
| write | 16 MiB → 0.62 MB/s | 16 MiB → 2.57 MB/s |
| write verify | **ALL PASSED** | **ALL PASSED** |
| unaligned | **A + B PASS** | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) | **ALL PASSED** (A–G) |
| fixtures | **ALL 16 MATCHED** | **ALL 16 MATCHED** |
| fsck / compare | **CLEAN** — `fsck.exfat` 19 dirs, 20101 files; only this run's report added since the last check. FAT differs by ~3,072 entries (≈1 before): a fragmented 16 MiB write leaves its stale chain after deletion, as on drive A's exFAT partitions; bitmap not captured, so consistent rather than proven | **CLEAN** — `fsck.fat` 20090 files, no "FATs differ"; only this run's report added since the last check; FAT[0] and FAT[1] each 31 bytes from baseline, identical |

Report `otgbench-Pixel_10_Pro_XL-20260929-200239.txt`, on both drives. No USB
errors or retries.

### Huawei P20 Lite (ANE-LX1) · Android 9 (SDK 28) · build 0.4.0 (46) commit 4a88c83 — drive D, p2 plain ext4 + p1 VeraCrypt + ext4

Release-candidate code plus the runner fix `7b5e3bb`, whose first run this is:
after the startup unmount the log shows `Mount request: remounting plain
Partition 2`, and both partitions were measured. Clean tree, installed
immediately before, awake and unthrottled at both ends, **on battery at 35% →
30%**. p2 had been repaired and re-baselined on the host just before.

| Field | p2 plain ext4, `PLAINEXT4` | p1 VeraCrypt + ext4, `VCEXT4` |
|---|---|---|
| block read | 1.45 / 20.70 / 26.71 / 29.03 MB/s | 1.46 / 6.65 / 7.71 / 8.48 MB/s |
| seq read | 17.14 / 18.94 / 20.12 MB/s | 6.42 / 6.54 / 6.37 MB/s |
| random read | 4.9 ms each, 203.7 IOPS | 11.9 ms each, 83.8 IOPS |
| write | 16 MiB → 2.34 MB/s | 16 MiB → 1.91 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) | **ALL PASSED** |
| unaligned | **A + B PASS** | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED** | **ALL 5 MATCHED** |
| e2fsck / compare | **CLEAN**, see the Samsung note above | **CLEAN**, see the Samsung note above |

Report `otgbench-ANE-LX1-20260929-195401.txt`, on both partitions. The Huawei's
first plain-ext4 result, and its remount pass completed — EMUI does not mount
ext4 itself, so p2 came up writable.

### Pixel 10 Pro XL · Android 17 (SDK 37) · build 0.4.0 (46) commit 3e3d051 — drive A, all four partitions

Release-candidate code. Clean tree, installed immediately before the run, awake
and unthrottled at both ends, on battery at 80%. Read-only mode is on for this
phone; the four partitions were set read-write for the run. Not host-checked
before the run; last checked clean after the OnePlus `4ea6a49` run.

| Partition | seq read (512 KiB) | write | write verify | unaligned | correctness | fixtures |
|---|---|---|---|---|---|---|
| P1 LUKS1 + FAT32 | 34.08 MB/s | 1.93 MB/s | **ALL PASSED** | **A + B PASS** | **ALL PASSED** | **ALL 4 MATCHED** |
| P2 LUKS1 + exFAT | 32.37 MB/s | 0.56 MB/s | **ALL PASSED** | **A + B PASS** | **ALL PASSED** | **ALL 4 MATCHED** |
| P3 LUKS2 + FAT32 | 34.96 MB/s | 2.26 MB/s | **ALL PASSED** | **A + B PASS** | **ALL PASSED** | **ALL 4 MATCHED** |
| P4 LUKS2 + exFAT | 32.45 MB/s | 0.65 MB/s | **ALL PASSED** | **A + B PASS** | **ALL PASSED** | **ALL 4 MATCHED** |

Report `otgbench-Pixel_10_Pro_XL-20260929-195058.txt`, written to all four
partitions.

**Host check:** all four **CLEAN** (`fsck.fat` P1 20026 files, P3 20023; `fsck.exfat`
P2 and P4 17 dirs, 20007 files). Each compare shows only the OnePlus 06:25 report
and this run's, plus `INDEX.txt`. FAT32: FAT[0] and FAT[1] change identically on P1
(26 bytes) and P3 (30 bytes). exFAT FAT churn ~4,099 entries on P2 (one 16 MiB
write since its baseline = 4,096 clusters) and ~8,161 on P4 (two runs) — the stale
entries a freed fragmented file leaves, not damage. (The partitions are listed by what
the runner measured, `[0] exFAT @33554432 … [3] LUKS1FAT @2048`, mapped to P1–P4
by start block.)

### Huawei P20 Lite (ANE-LX1) · Android 9 (SDK 28) · build 0.4.0 (46) commit f51131f — drive D p1, VeraCrypt + ext4

Release-candidate code. Clean tree, installed immediately before the run, awake
and unthrottled at both ends, on battery at 40%. Meant to cover p1 and p2; **p2
was not measured** — the runner's startup unmount took down the auto-mounted p2
and the mount request brought back p1 only. Fixed in `7b5e3bb`.

| Field | Value |
|---|---|
| Report | `otgbench-ANE-LX1-20260929-194018.txt`, on the drive |
| block read | 1.25 / 6.72 / 7.80 / 8.36 MB/s |
| seq read | 6.42 / 6.62 / 6.67 MB/s |
| random read | 11.5 ms each, 86.9 IOPS |
| write | 16 MiB → 1.43 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED the host-computed hashes** |
| e2fsck / compare | **CLEAN** — covered by the host check after the stopped Samsung run: p1 shows only reports |

### OnePlus 7 (GM1901) · Android 16 (SDK 36) · build 0.4.0 (46) commit 3f535b7 — VeraCrypt + exFAT

Release-candidate code. Clean tree, installed immediately before the run, awake
and unthrottled at both ends, on battery at 54%. Read-only mode is on for this
phone; this partition was set read-write for the run. **The drive was not
host-checked before the run** — its last runs (Samsung `7beefe8`, and the three
read-only checks) are still unchecked, so the next host compare covers all of
them together.

| Field | Value |
|---|---|
| Drive | PNY 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + exFAT, `exFAT` |
| Report | `otgbench-GM1901-20260929-193341.txt`, on the drive |
| block read | 5.24 / 19.29 / 17.52 / 19.40 MB/s |
| seq read | 12.88 / 12.76 / 12.82 MB/s |
| random read | 3.8 ms each, 265.7 IOPS |
| write | 16 MiB → 0.46 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 16 MATCHED the host-computed hashes** |
| fsck / compare | **CLEAN** (host check after the OnePlus `3f535b7` run, covering the Samsung `7beefe8` run and the read-only checks too): `fsck.exfat` clean, 19 dirs, 20100 files. Compare vs the post-repair baseline: only the Samsung 09:32 read-write report and the OnePlus 19:33 report added, `INDEX.txt` modified; FAT ~1 entry; boot region identical. **Nothing from the two read-only runs reached the drive.** |

### Samsung Galaxy M30 (SM-M305F) · Android 10 (SDK 29) · build 0.4.0 (46) commit 3f535b7 — VeraCrypt + FAT32

Release-candidate code. Clean tree, installed immediately before the run, awake
and unthrottled at both ends, on battery at 63%, **drive plugged in directly — no
multiport adapter**. The phone's Read-only mode setting is on; this partition was
set read-write for the run (its per-partition choice, as the form switch sets it).

| Field | Value |
|---|---|
| Drive | PNY 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + FAT32, `VCFAT` |
| Report | `otgbench-SM-M305F-20260929-193313.txt`, on the drive |
| block read | 1.90 / 4.57 / 12.20 / 10.76 MB/s |
| seq read | 2.63 / 7.22 / 7.00 MB/s |
| random read | 6.7 ms each, 148.2 IOPS |
| write | 16 MiB → 0.99 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 16 MATCHED the host-computed hashes** |
| fsck | **CLEAN** — `fsck.fat`: 20089 files, 14241975/15113321 clusters, no "FATs differ" |
| baseline compare | only this run's report added since the last check (plus the two earlier reports already seen), `INDEX.txt` modified; **FAT[0] and FAT[1] each 21 bytes at byte 57,000,901, identical** (14 before this run); FSInfo 3 bytes |

No USB errors or retries in the whole run — the first Samsung run of the day
without the adapter, and the first to complete `fixtures`.

### Huawei P20 Lite (ANE-LX1) · Android 9 (SDK 28) · build 0.4.0 (46) commit 9b91328 — LUKS2 + ext4

Release-candidate code (`9b91328` is docs-only on top of `59805ed`). Clean tree,
installed immediately before the run, awake and unthrottled at both ends, **on
battery at 46%**. The drive was checked clean on the host just before.

| Field | Value |
|---|---|
| Drive | PNY USB 3.2.1 FD — LUKS2 (Argon2id) + ext4, `LUKS2EXT4` |
| Report | `otgbench-ANE-LX1-20260929-192628.txt`, on the drive |
| block read | 2.34 / 5.99 / 8.10 / 8.27 MB/s |
| seq read | 6.52 / 6.75 / 6.66 MB/s |
| random read | 8.9 ms each, 112.5 IOPS |
| write | 16 MiB → 0.55 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED the host-computed hashes** |
| e2fsck | **CLEAN** — `LUKS2EXT4: 20039/3784704 files, 927124/15138816 blocks` |
| baseline compare | against the check taken just before this run, one addition: this run's report (`INDEX.txt` modified). Free blocks and inodes each down by one more; superblock, group 0 and bitmap checksums changed with them. Nothing else. |

In line with this device's LUKS1+ext4 run this morning (seq 6.2–6.7, write 0.57).

### Drive D p2 (plain ext4) — host repair after Android's interrupted mounts

p2 had been mounted by the OnePlus's own Android at every plug-in and cut off
each time OTG Master claimed the reader, leaving `needs_recovery` set; one
laptop mount had already replayed a stale journal (08:30:49).

| Step | Result |
|---|---|
| `e2fsck -fn` before | `needs_recovery` set (last kernel mount 09:01:49, mount count 6); group 0 free blocks off by one (22985 vs 22986) — the same numbers as before the 08:30 replay |
| `e2fsck -fy` | journal recovered; the free-block count fixed; `FILE SYSTEM WAS MODIFIED` |
| `e2fsck -fn` after | **CLEAN**; `needs_recovery` gone, state clean |
| compare vs the 2026-09-28 baseline | 4 OnePlus reports added (07:44, 07:47, 07:55, 08:02), `INDEX.txt` modified; 8 scratch files removed from `BENCH_CORRECT/` and `BENCH_UNALIGNED/` (left by the Pixel run before the baseline, cleaned up by today's runs) with their two directories; free inodes +6 = 8 + 2 − 4. No other file changed. |

So the interrupted Android mounts and the journal replay damaged nothing beyond
the one summary count. p1, written by the same app code and invisible to
Android, was clean throughout — the count came from the OS side. Re-baselined
after the repair (20016 files, 20033 tree entries); the old baseline is kept as
`PLAINEXT4.pre-repair-20260929`.

### LUKS2 + ext4 (Drive C) — host check before the Huawei release-candidate run

`e2fsck` **CLEAN**. The compare shows only the 2026-09-28 Pixel (21:14) and OnePlus
(21:28) reports and `INDEX.txt`; free blocks and inodes are down by exactly 2.
This closes the host check for both of those runs.


### OnePlus 7 (GM1901) · Android 16 (SDK 36) · build 0.4.0 (46) commit 5bc20eb — drive D p1, VeraCrypt + ext4

Clean tree, installed immediately before the run, awake and unthrottled at both
ends, **on battery at 57%**. The release candidate's code: connection fix, V11–V13,
read-only mode (off for this partition), the ext4 journal guard. Run with
`--es drive VCEXT4`: p2 is mounted read-only on this phone because Android had
mounted it and been cut off (`needs_recovery`), so its write sections could only
fail; it needs a host `e2fsck` first.

| Field | Value |
|---|---|
| Report | `otgbench-GM1901-20260929-190728.txt`, on the drive |
| block read | 1.33 / 14.80 / 17.89 / 16.84 MB/s |
| seq read | 11.48 / 11.79 / 11.72 MB/s |
| random read | 5.8 ms each, 171.9 IOPS |
| write | 16 MiB → 1.09 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED the host-computed hashes** |
| e2fsck | **CLEAN** — `VCEXT4: 20038/764032 files, 685287/3053504 blocks` |
| baseline compare | 3 reports added since the baseline — 06:33 Huawei, 08:02 OnePlus (`dae0ebf`), and this run's — and `INDEX.txt` modified. Free inodes 743997 → 743994 (one per report), free blocks 2368221 → 2368217 (the reports and `INDEX.txt` growing); superblock, group 0 and bitmap checksums changed with them. Nothing else. This covers the `dae0ebf` run's p1 too. |

**Throughput is about half the `dae0ebf` run on the same card and phone** (seq
21.1 → 11.7 MB/s, write 3.17 → 1.09 MB/s). That run was also awake and
unthrottled; this one was on battery at 57%. The builds differ only in error
paths and an unused read-only wrapper, so a code cause is unlikely, but not
shown. Not comparable figures until re-run under matching conditions.

### Samsung Galaxy M30 (SM-M305F) · Android 10 (SDK 29) — VeraCrypt + exFAT, read-only mode checks

Three `--es tests write` runs to check read-only mode on exFAT, the one
filesystem its host tests cannot cover (libexfat is native Android code). Clean
tree each time, installed immediately before. Setting toggled through the real
Settings drawer; the unlock form's switch followed it.

| Time | Commit | Read-only | Result |
|---|---|---|---|
| 09:29 | `0aee16b` | on | mounted `exfat mounted successfully (read-only)`, card tagged **READ-ONLY**. `write verify` **FAILED** as intended — but the refusal came from `ReadOnlyBlockDeviceDriver` (`volume is mounted read-only`): libexfat's mkdir still issued a device write despite `ro`. Fixed in `640d05c`. |
| 09:31 | `640d05c` | on | `write verify` **FAILED** as intended, now with `exFAT volume is mounted read-only` from the exFAT layer; no write reached the device layer. Report not written to the drive, as intended. |
| 09:31 | `640d05c` | off | mounted read-write; 16 MiB → 0.36 MB/s; `write verify` **ALL PASSED** (remounted); report written to the drive. |

Host compare afterwards (after the OnePlus `3f535b7` run): only the 09:32
read-write run's report and the OnePlus report were added — **nothing from the
read-only runs**, confirmed through the kernel's exFAT driver rather than ours.

### Samsung Galaxy M30 (SM-M305F) · Android 10 (SDK 29) · build 0.4.0 (46) commit 7beefe8 — VeraCrypt + exFAT

Clean tree (later commits are docs only), installed immediately before the run,
awake and unthrottled at both ends, AC powered at 100% — through the USB-C
multiport adapter the drive also hangs off. The V12 validation run.

| Field | Value |
|---|---|
| Drive | PNY 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + exFAT, `exFAT` |
| Report | `Documents/otgbench-SM-M305F-20260929-085653.txt` on the phone only |
| block read | 3.84 / 11.65 / 12.97 / 11.68 MB/s |
| seq read | 9.76 / 9.99 / 10.04 MB/s |
| random read | 6.5 ms each, 154.0 IOPS |
| write | 16 MiB → **0.36 MB/s** (0.68 on the previous run) |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **FAILED** — `exFAT read failed at offset 615776256 (262144 bytes): -5` |
| fsck / compare | **CLEAN** (host check after the OnePlus `3f535b7` run, covering the Samsung `7beefe8` run and the read-only checks too): `fsck.exfat` clean, 19 dirs, 20100 files. Compare vs the post-repair baseline: only the Samsung 09:32 read-write report and the OnePlus 19:33 report added, `INDEX.txt` modified; FAT ~1 entry; boot region identical. **Nothing from the two read-only runs reached the drive.** |

**The adapter disconnected, not the app.** At 08:56:51.5 `UsbHostManager` logged
the removal of every device on the multiport adapter at once — its gigabit LAN
(`0bda:8153`), its hub (`2109:8817`) and the drive (`154b:1006`). Every transfer
then returned `-1`; V12's Reset Recovery ran before each retry and failed
immediately (`bulk only mass storage reset failed!`) because there was no device
to reset, was logged, and the retries proceeded to `MAX_RECOVERY_ATTEMPTS` as
before. So this run shows V11 + V12 do not disturb normal transfers — every write
section passed — but not V12's recovery succeeding on hardware; that rests on
`ScsiResetRecoveryTest`. This morning's dropped Samsung exFAT run went through the
same adapter.

### Samsung Galaxy M30 (SM-M305F) · Android 10 (SDK 29) · build 0.4.0 (46) commit a192b12 — VeraCrypt + exFAT

Clean tree, installed immediately before the run, awake and unthrottled at both
ends, on the charger directly at 100%. The hardware validation run for V11, on
the drive repaired and re-baselined this morning.

| Field | Value |
|---|---|
| Drive | PNY 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + exFAT, `exFAT` |
| Report | `Documents/otgbench-SM-M305F-20260929-081623.txt` on the phone only — writing it to the drive failed |
| block read | 3.08 / 12.04 / 12.88 / 11.82 MB/s |
| seq read | 9.82 / 9.93 / 10.05 MB/s |
| random read | 6.3 ms each, 159.3 IOPS |
| write | 16 MiB → 0.68 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **FAILED** — `exFAT read failed at offset 732692480 (262144 bytes): -5` |
| fsck | **CLEAN** — `fsck.exfat`: directories 19, files 20098 |
| baseline compare | **NO CHANGE** in files, FAT or boot region against the post-repair baseline. One directory fewer (20 → 19; tree entries 20117 → 20116): `BENCH_WRITE`, left by the repair, which this run's `write verify` recreated and removed as designed. The script's verdict ignores directory-only changes — a gap in `volume_baseline.sh`, not in the drive. |

A read returned `-1`; every retry then failed with `wrong csw tag!` until
`MAX_RECOVERY_ATTEMPTS`, and so did the next command, and the report write after
that. **V11 held** — no `IllegalArgumentException`, nothing misplaced — but it
exposed V12: libaums never sent Reset Recovery after a failed transfer, so the
device's leftover CSW kept every later command one status behind. The failure
was a read, after every write section had finished, so no write was in flight.

### OnePlus 7 (GM1901) · Android 16 (SDK 36) · build 0.4.0 (46) commit dae0ebf — drive D, p2 plain ext4 + p1 VeraCrypt + ext4

**The hardware confirmation of `9404e46`**, and the first run on any device in
which a plain partition passed the remount pass. Clean tree, installed
immediately before the run, awake and unthrottled at both ends, on battery at
81%. An earlier start on the same code was stopped during the read-only sections
because its APK had been built before `dae0ebf` was committed and was labelled
`9404e46-dirty`; nothing had been written.

With `dae0ebf` the runner requests the unlock even though the re-probe has
already auto-mounted p2, so both partitions were mounted — and every remount in
the run unmounted and remounted **two drives on one USB connection**, the case
that failed on `b850696`.

| Field | p2 plain ext4, `PLAINEXT4` | p1 VeraCrypt + ext4, `VCEXT4` |
|---|---|---|
| block read | 1.97 / 43.88 / 62.13 / 59.33 MB/s | 4.60 / 19.84 / 23.45 / 23.84 MB/s |
| seq read | 31.19 / 34.17 / 36.50 MB/s | 21.12 / 20.22 / 21.23 MB/s |
| random read | 3.9 ms each, 253.8 IOPS | **94.7 ms each, 10.6 IOPS** — 5.5 ms on the same card and phone this morning; unexplained |
| write | 16 MiB → 3.40 MB/s | 16 MiB → 3.17 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) | **ALL PASSED** |
| unaligned | **A + B PASS** | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED** | **ALL 5 MATCHED** |
| e2fsck / compare | pending | pending |

Report `otgbench-GM1901-20260929-080242.txt`, written to both partitions.

---

### OnePlus 7 (GM1901) · Android 16 (SDK 36) · build 0.4.0 (46) commit 9404e46 — drive D p2, plain ext4

The first run with the connection fix, before the runner change. After the
runner's startup unmount the re-probe auto-mounted p2, the runner then saw a
mounted drive and skipped the unlock, so this run measured **p2 only** — the
defect `dae0ebf` fixes.

| Field | Value |
|---|---|
| seq read | 34.88 / 33.28 / 35.69 MB/s |
| write | 16 MiB → 3.38 MB/s |
| write verify | **PARTIAL — 2 of 3**; the remount pass was not performed. p2 was the only drive mounted, p1's candidate held the connection, so nothing re-probed and p2 did not come back. |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED** |

The trace confirms the fix. At 07:54:00 a two-drive unmount went: p2 done with
`stillUnmounting=true` and **no probe**; p1 done 3 ms later, old connection
closed; then one probe, one new connection (`11bd0c8`), and p1 unlocked through
it. On `b850696` a probe opened a second connection while p1 was still
unmounting.

---

### OnePlus 7 (GM1901) · Android 16 (SDK 36) · build 0.4.0 (46) commit a03da36 — drive D, two `write,unaligned` repros

Instrumented build (connection identities logged), run twice with
`--es tests write,unaligned` to reproduce the `b850696` failure. **Neither
reproduced it** — the window depends on p1's unmount finishing after the re-probe,
and in both runs it finished within 4 ms of p2's. Both runs happened to measure
p2, the first drive mounted.

| Run | write verify | unaligned |
|---|---|---|
| 07:41 | **PARTIAL — 2 of 3** (p2 did not come back; p1 did) | **A + B PASS** |
| 07:44 | **PARTIAL — 2 of 3** | **A + B PASS** |

What they did show: every unmount logged `opened=null`, so the old connection
was never closed, and at 07:44:46 a probe opened a new connection 19 ms after
the first of two unmounts finished, while the second was still in progress.
Both are fixed in `9404e46`.

---

### Samsung Galaxy M30 (SM-M305F) · Android 10 (SDK 29) · build 0.4.0 (46) commit a03da36 — VeraCrypt + FAT32

Clean tree, installed immediately before the run, awake and unthrottled at both
ends, on the charger directly (no hub) at 100%. `a03da36` is logging only; a
single-partition drive does not reach the path `9404e46` changes.

| Field | Value |
|---|---|
| Drive | PNY 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + FAT32, `VCFAT` |
| Report | `Documents/otgbench-SM-M305F-20260929-075345.txt` on the phone only — writing it to the drive failed |
| block read | 1.97 / 5.41 / 13.24 / 10.86 MB/s |
| seq read | 2.85 / 7.26 / 7.22 MB/s |
| random read | 7.1 ms each, 141.8 IOPS |
| write | 16 MiB → 1.04 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **FAILED** — `IllegalArgumentException` from `ByteBuffer.limit()` in libaums `transferOneCommand` |
| fsck | **CLEAN** — `fsck.fat`: 20088 files, 14241973/15113321 clusters, no "FATs differ" |
| baseline compare | **identical to the compare taken before this run**: the same two earlier reports and `INDEX.txt`, and FAT[0]/FAT[1] each the same 14 bytes at byte 57,000,901. This run's scratch files were all removed and its report never reached the drive, so it left no trace — the fixtures failure was a read. |

A read returned `-1`, the retry got `wrong csw tag!`, and the next retry threw.
`transferOneCommand` takes `inBuffer.position()` as each attempt's start, but the
failed attempt had already advanced it with a partial read, so the retry set a
limit past the buffer's end. `IllegalArgumentException` is not an `IOException`,
so it escaped the retry loop at once: a transport hiccup the loop exists to
absorb became a hard failure, and the device stayed out of step for the report
write too. A libaums defect, not the drive.

---

### VeraCrypt + exFAT (PNY, `VCEXFAT`) — host check and repair after the dropped Samsung run

The Samsung run of 06:54 lost this drive's transport during `write verify` and
was force-stopped (not logged; no result). On the host:

| Check | Result |
|---|---|
| `fsck.exfat` | **ERROR** — `/BENCH_WRITE: cluster 0xd70633 is marked as free` |
| compare | only two earlier reports and `INDEX.txt` changed; FAT ~1 entry; boot region identical. `BENCH_WRITE` unreadable on the host (`Input/output error`). |
| repair | `fsck.exfat -y` truncated `BENCH_WRITE` → `clean. directories 20, files 20098` |
| re-verify | **CLEAN** |

`BENCH_WRITE` is the directory `write verify` was creating when the transport
died (`Failed to create exFAT directory: -5`). Its directory entry reached the
disk and the bitmap update did not — the torn write exFAT's lack of a journal
allows, in the worse of the two orders: bitmap-first would have leaked a cluster
harmlessly, entry-first leaves a cluster a later allocation can hand out twice.
Whether that order is libexfat's or the block cache's flush order is not yet
known. Reachable only when a drive drops mid-write. The baseline predates the
repair and is being retaken.

### Huawei P20 Lite (ANE-LX1) · Android 9 (SDK 28) · build 0.4.0 (46) commit b850696 — LUKS1 + ext4

Clean tree, installed immediately before the run, awake and unthrottled at both
ends, on battery at 82%. The first LUKS1+ext4 run on this device.

| Field | Value |
|---|---|
| Drive | PNY USB 3.2.1 FD — LUKS1 + ext4, `LUKS1EXT4` |
| Report | `otgbench-ANE-LX1-20260929-070630.txt` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 1.96 / 5.30 / 7.73 / 8.29 MB/s (4 / 64 / 512 / 4096 KiB span) |
| seq read | 6.17 / 6.53 / 6.73 MB/s (32 / 128 / 512 KiB buf) |
| random read | 9.0 ms each, 110.6 IOPS |
| write | 16 MiB → 0.57 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED the host-computed hashes** |
| e2fsck | **CLEAN** — `LUKS1EXT4: 20040/3792896 files, 927644/15142400 blocks` |
| baseline compare | 2 reports added — this run's and `otgbench-Pixel_10_Pro_XL-20260928-212429.txt`, which postdates the baseline — and `INDEX.txt` modified. Free blocks 14214758 → 14214756, free inodes 3772858 → 3772856: one block and one inode per report. Superblock, group 0 and bitmap checksums changed with them. Nothing else. |

---

### OnePlus 7 (GM1901) · Android 16 (SDK 36) · build 0.4.0 (46) commit b850696 — drive D p1, VeraCrypt + ext4

Clean tree, installed immediately before the run, awake and unthrottled at both
ends, on battery at 91%. **Completed with failures — an app defect, not the card.**

| Field | Value |
|---|---|
| Drive | Realtek card reader, 11927 MiB — VeraCrypt (AES/SHA-512, PIM 1) + ext4, `VCEXT4` |
| Report | `Documents/otgbench-GM1901-20260929-070404.txt` on the phone only — nothing was mounted at the end, so no copy reached the card |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 1.81 / 15.43 / 26.10 / 23.07 MB/s |
| seq read | 20.82 / 21.39 / 20.99 MB/s |
| random read | 5.5 ms each, 180.6 IOPS |
| write | 16 MiB → 3.15 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **NOT VERIFIED** — the drive did not come back after unmounting |
| correctness | **could not run** — no live mount |
| fixtures | **FAILED** — `block device is closed (volume was unmounted)` |
| e2fsck / compare | pending |

What happened, from logcat. The runner's startup `unmountAll` took down the
plain p2 the app had auto-mounted, and the mount request that followed covers
encrypted candidates only, so the run started with p1 alone. `write verify`'s
remount re-probed the card, and the app auto-mounted p2 again. The next remount
(`unaligned`) therefore unmounted **two** drives on one USB device. The app
re-opened the card, and the mount request that followed was issued for **2
candidates** — the card has one encrypted partition. Reads on it failed with
`result == -1`, the signature of a USB connection that has been closed, and
nothing mounted. Every later section then had no drive.

The duplicate candidate points at a stale restored entry holding a closed
connection. Not yet confirmed; to be reproduced with instrumentation before
any fix. It bears directly on plain-partition coverage: a runner that also
remounts p2 would make every remount this two-drive case.

A Samsung M30 run on the same build, with VC+exFAT and VC+FAT32 attached
through a hub, was force-stopped and is not logged: the exFAT drive's transport
died during `write verify` (`MAX_RECOVERY_ATTEMPTS Exceeded`), and the run then
sat in `unaligned` against the dead handle for nine minutes. No result. That
drive is to be checked on the host before anything else touches it.

### Huawei P20 Lite (ANE-LX1) · Android 9 (SDK 28) · build 0.4.0 (46) commit 6c58cd4 — drive D p1, VeraCrypt + ext4

Clean tree, awake and unthrottled at both ends. The first run on this card after
`4ea6a49` made the report writer and `benchFixtures` resolve by tag rather than
by position — the A/B for the host result logged below it, where six reports had
landed on the wrong partition.

| Field | Value |
|---|---|
| Drive | Realtek card reader, 11927 MiB — VeraCrypt (AES/SHA-512, PIM 1) + ext4, `VCEXT4` |
| Report | `otgbench-ANE-LX1-20260929-063359.txt` |
| seq read | 6.61 / 6.72 / 6.71 MB/s (32 / 128 / 512 KiB buf) |
| write | 16 MiB → 1.62 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED the host-computed hashes** |

**Host check (laptop, after the run):**

| Partition | `e2fsck` / compare |
|---|---|
| p1 VeraCrypt + ext4 | **CLEAN**. Only this run's report added and `INDEX.txt` modified; free blocks 2368221 → 2368220, free inodes 743997 → 743996 — one file's worth. The script's verdict reads `CHANGES FOUND` because superblock and `dumpe2fs` differ, which the counters above account for. |
| p2 plain ext4 | **CLEAN**, compare **NO CHANGE**. Before `4ea6a49` this partition received every report; now it receives none. |
| p3 NTFS | `Android/data/` added (8 entries, incl. `.nomedia`, `com.huawei.appmarket/`, `com.huawei.systemmanager/`), all timestamped 06:25:00–01 — the moment the card was inserted, nine minutes before this report. **Written by EMUI, not OTG Master:** Huawei's Android 9 mounts NTFS natively and scaffolds `Android/data` on any volume it mounts. |

The p3 result limits what the NTFS baseline can show: on a phone whose OS
mounts NTFS itself, "p3 unchanged" cannot be used to prove the app never
writes NTFS. The app-side claim rests on the partition being refused — it is
filtered from the picker and never opened. The p3 baseline is not being
retaken: NTFS is unsupported, so future compares of p3 are skipped rather than
re-armed against the OS's own writes.

The report's placement is the result this run was for: it is on p1, the drive
measured, and not on p2. `4ea6a49` is confirmed on hardware.

---

## 2026-09-28

### Huawei P20 Lite (ANE-LX1) · Android 9 (SDK 28) · build 0.3.13 (46) commit dc29660 — VeraCrypt + FAT32

Awake and unthrottled at both ends. Full run completed successfully on the device.

| Field | Value |
|---|---|
| Drive | PNY USB 3.2.1 FD, 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + FAT32, `VCFAT` |
| Report | `otgbench-ANE-LX1-20260928-223833.txt` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 1.65 / 5.46 / 7.16 / 7.92 MB/s (4 / 64 / 512 / 4096 KiB span) |
| seq read | 1.49 / 3.74 / 3.80 MB/s (32 / 128 / 512 KiB buf) |
| random read | 11.2 ms each, 89.1 IOPS |
| dir listing | dense_short cold 1316.4 / warm 455.3 ms; dense_lfn cold 1643.5 / warm 441.3 ms |
| opens | short 452.5 ms each, lfn 464.8 ms each |
| write | 16 MiB → 0.98 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 16 MATCHED the host-computed hashes** |
| fsck | **FAILED — "FATs differ" (exited 1)**; structurally intact, failure is solely due to the known mirror bug |
| baseline compare | **CLEAN** — exactly 2 files added (the reports), FAT0 changed by only 11 bytes, FAT1 identical. **Massive data corruption is completely gone.** |

---


### OnePlus 7 (GM1901) · Android 16 (SDK 36) · build 0.4.0 (46) commit 4ea6a49 — LUKS1/2 + FAT32/exFAT, manifests regenerated

Clean tree, awake and unthrottled. The first run of this drive after its
manifests were regenerated with the fixed `prepare_drive_a.sh` logic, and the
first with `benchFixtures` and the report writer resolving by tag.

| Partition | write verify | unaligned | correctness | fixtures |
|---|---|---|---|---|
| P1 LUKS1 + FAT32 | **ALL PASSED** | **A + B PASS** | **ALL PASSED** | **ALL 4 MATCHED** |
| P2 LUKS1 + exFAT | **ALL PASSED** | **A + B PASS** | **ALL PASSED** | **ALL 4 MATCHED** |
| P3 LUKS2 + FAT32 | **ALL PASSED** | **A + B PASS** | **ALL PASSED** | **ALL 4 MATCHED** |
| P4 LUKS2 + exFAT | **ALL PASSED** | **A + B PASS** | **ALL PASSED** | **ALL 4 MATCHED** |

Every section on every partition — against a drive that the day before gave a
result for its first partition only, and this morning failed fixtures on all
four.

What this run cannot show on its own: the four partitions carry identical
fixtures, so a pass does not say which partition each fixtures section read. The
host compare can, because the report writer now puts a copy on every drive the
run measured — each of the four should carry this run's report.

**Host check (laptop, after the run):**

| Partition | fsck | Compare against the pre-run baseline |
|---|---|---|
| P1 LUKS1 + FAT32 | **CLEAN** — 20025 files, 86191/4185352 clusters | report added, `INDEX.txt` modified; FAT[0] and FAT[1] **each 13 bytes at byte 558,685, identical** (V9); FSInfo 3 bytes. First attempt was lost to a script edited mid-run; re-run afterwards. |
| P2 LUKS1 + exFAT | **CLEAN** — 17 dirs, 20006 files | report added, `INDEX.txt` modified; boot region and FAT identical. The script printed `NO CHANGE` despite listing the two — the verdict bug fixed in `f8b8042`. |
| P3 LUKS2 + FAT32 | **CLEAN** — 20022 files, 86184/4182026 clusters | report + `INDEX.txt` added; FAT[0] and FAT[1] **each 17 bytes at byte 394,473, identical** (V9); FSInfo 3 bytes |
| P4 LUKS2 + exFAT | **CLEAN** — 17 dirs, 20006 files | report added, `INDEX.txt` modified; boot region identical; FAT ~4,081 entries changed |

The report landed on every partition the run measured (all four confirmed), so each partition's `fixtures` pass is now
attributable to it.

P4's FAT churn is consistent with the run, not with damage: the 16 MiB write
test is 4,096 × 4 KiB clusters, and exFAT only writes FAT entries for a
fragmented file. It leaves them stale when the file is freed, which `fsck.exfat`
accepts. The allocation bitmap was not captured, so this is plausible rather
than proven.

---

### OnePlus 7 (GM1901) · Android 16 (SDK 36) · build 0.4.0 (46) commit eb26e3e — VeraCrypt + FAT32

Clean tree, installed immediately before the run, awake and unthrottled at both
ends. FAT32 on a third device, after both FAT fixes.

| Field | Value |
|---|---|
| Drive | PNY 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + FAT32, `VCFAT` |
| block read | 2.81 / 16.55 / 14.82 / 15.90 MB/s |
| seq read | 3.83 / 9.21 / 9.27 MB/s |
| random read | 10.8 ms each, 92.7 IOPS |
| write | 16 MiB → 1.28 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 16 MATCHED the host-computed hashes** |
| fsck | **CLEAN** — `fsck.fat`, no "FATs differ" |
| baseline compare | 2 reports added (this run's and the Huawei run at 05:52, both since the baseline), `INDEX.txt` modified; **FAT[0] and FAT[1] each 14 bytes at byte 57,000,901, identical**; FSInfo 3 bytes |

V9 on a second device: both FAT copies written, byte for byte the same. The
compare spans two runs, so the 14 bytes are the two runs combined.

---

### SD card (drive D) — host verification after its Huawei runs

Checked on the laptop against baselines taken before the six Huawei runs of
2026-09-28 (21:02–21:44). Every run measured the VeraCrypt partition only.

| Partition | `e2fsck` | Compare |
|---|---|---|
| p1 VeraCrypt + ext4 | **CLEAN** | **no files changed**; free blocks and free inodes unchanged |
| p2 plain ext4 | **CLEAN** | 6 reports added, `INDEX.txt` modified; 6 blocks, 6 inodes |

Both partitions are healthy, and every change on each is accounted for — but the
reports are on the wrong one. The runner wrote each run's report to whichever
volume was first in the mount list at the end, and the app had re-mounted the
plain partition on its own. Fixed in the same commit as this row: reports now go
to the drive the run measured, resolved by tag.

On p1 the one metadata change is group 0's unused-inode count, 8107 → 8103, with
free inodes unchanged. `bg_itable_unused` is a high-water mark: allocating
inodes lowers it and freeing them does not raise it. The runs created and deleted
their scratch files, leaving exactly that trace, and `e2fsck` agrees it is
consistent.

Also: this card's earlier `fixtures: ALL 5 MATCHED` on the Huawei may have been
read from p2 rather than p1 — `benchFixtures` resolved by position until this
commit, and both partitions carry identical fixtures, so the pass does not say
which. p1's health is not in question; the compare above shows it untouched.

---

### Huawei P20 Lite (ANE-LX1) · Android 9 (SDK 28) · build 0.4.0 (46) commit 3b03bae — VeraCrypt + FAT32, mirror fix

**The hardware confirmation of V9 (`149b2d2`) — the first FAT32 drive written by
this app to pass `fsck.fat` outright.** Before the run the drive's two FATs had
been resynced with `fsck.fat -a` and a fresh baseline taken, so any divergence
afterwards could only come from this build.

Report label reads `3b03bae-dirty`; the dirt was an untracked report file in the
repo root, since ignored in `5f00fd0`. The code is exactly `3b03bae`, which
carries V8 and V9.

| Field | Value |
|---|---|
| Drive | PNY 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + FAT32, `VCFAT` |
| block read | 2.05 / 6.95 / 7.95 / 8.20 MB/s |
| seq read | 1.51 / 3.77 / 3.73 MB/s |
| random read | 16.7 ms each, 59.9 IOPS |
| write | 16 MiB → 1.15 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 16 MATCHED the host-computed hashes** |
| fsck | **CLEAN** — `fsck.fat`: 20087 files, 14241971/15113321 clusters, no "FATs differ" |

Against the baseline taken before the run:

| Region | Change |
|---|---|
| files | 1 added (the report), 1 modified (`INDEX.txt`) — both runner output |
| FAT[0] | 7 bytes at byte 57,000,901, ~1 entry |
| FAT[1] | **7 bytes at byte 57,000,901, ~1 entry — identical to FAT[0]** |
| reserved | 3 bytes at offset 1000 — the FSInfo free-cluster count |

The previous run on this drive, before V9, showed FAT[0] changed and FAT[1]
byte-identical to its baseline — never written. Here both change, by the same
bytes at the same offset.

Taken together with the run before it, both libaums FAT32 defects fixed in this
release are now confirmed on the hardware that exposed them: V8 (a corrupt chain
no longer wipes unrelated clusters) and V9 (every FAT copy is written).

---

### OnePlus 7 (GM1901) · Android 16 (SDK 36) · build 0.4.0 (46) commit 5f00fd0 — drive A, all four partitions

Clean tree, installed immediately before the run, awake and unthrottled at both
ends, battery 100%. All four partitions in one pass.

| Partition | seq read (512 KiB) | write verify | unaligned | correctness | fixtures |
|---|---|---|---|---|---|
| P1 LUKS1 + FAT32 | 11.58 MB/s | **ALL PASSED** | **A + B PASS** | **ALL PASSED** | 3 of 3 FAILED |
| P2 LUKS1 + exFAT | 11.06 MB/s | **ALL PASSED** | **A + B PASS** | **ALL PASSED** | 3 of 3 FAILED |
| P3 LUKS2 + FAT32 | 11.09 MB/s | **ALL PASSED** | **A + B PASS** | **ALL PASSED** | 3 of 3 FAILED |
| P4 LUKS2 + exFAT | 11.28 MB/s | **ALL PASSED** | **A + B PASS** | **ALL PASSED** | 3 of 3 FAILED |

**The multi-partition path works.** On the Samsung the day before, the same
drive gave a result for its first partition only; every section on partitions
2–4 failed with `block device is closed (volume was unmounted)`. That run is what
exposed the three runner defects fixed in `6df73db` (stale references across
drives), `d216ed8` (within one drive) and `dc29660` (the remount check racing the
app's own auto-mount). This is the A/B for all three on the drive that found them.

**The fixtures failures are a manifest bug, not the drive.** All four partitions
report byte-identical results — `dense_short/` and `dense_lfn/` "LISTING
DIFFERS" with the same expected and actual hashes, and
`nested/leaf_at_depth_10.dat missing`.

*Correction, same day:* the identical results are **not** evidence on their own.
`benchFixtures` still resolved its volume by position — the fix meant for it in
`6df73db` had landed in `benchUnaligned` instead — so all four sections read the
same partition and this is one comparison reported four times. The conclusion
survives because the cause was found independently in the script itself: the
cause is `prepare_drive_a.sh`, which wrote the
manifest two ways its siblings had already been corrected away from: it hashed
the directory listings including a trailing newline, where the benchmark joins
entries with `\n` as a separator, and it recorded the leaf as
`nested/leaf_at_depth_10.dat` when the file is ten directories deeper. Fixed in
the same commit as this row. The drive's manifests need regenerating before its
fixtures verdicts mean anything; its file contents have not been shown to be
wrong.

Host fsck on all four partitions is still outstanding — in particular the two
exFAT ones, which threw `EIO` on the Samsung and have never been checked since.

---

### Huawei P20 Lite (ANE-LX1) · Android 9 (SDK 28) · build 0.3.13 (46) commit dc29660 — VeraCrypt + FAT32, re-prepared drive

**The hardware confirmation of the FAT chain fix (V8, `f514eac`).** Same device
and same container/filesystem as the run that found the corruption, on a drive
re-prepared with `prepare_vc_fat32.sh --fill-to-free 4` and baselined before
the run.

| Field | Value |
|---|---|
| Drive | PNY 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + FAT32, `VCFAT`, filled to ~4 GiB free |
| Report | `otgbench-ANE-LX1-20260928-223833.txt` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 1.65 / 5.46 / 7.16 / 7.92 MB/s |
| seq read | 1.49 / 3.74 / 3.80 MB/s |
| random read | 11.2 ms each, 89.1 IOPS |
| write | 16 MiB → 0.98 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 16 MATCHED the host-computed hashes** |
| fsck | exit 1 — `FATs differ but appear to be intact. Using first FAT.` Nothing else. |
| baseline compare | see below |

Against the baseline taken before the run:

| Region | Change | Accounted for by |
|---|---|---|
| files | 2 added, 0 modified, 0 removed | the report and `INDEX.txt` (fresh drive, so the index is new) |
| FAT[0] | 11 bytes, ~2 entries | the clusters for those two files |
| FAT[1] | identical | libaums never writes it |
| reserved sectors | 3 bytes at offset 1000 | FSInfo free-cluster count (sector 1, field at 488) |

Set against the run that found the damage — same device, same filesystem, the
full suite — FAT[0] went from roughly 131,636 changed entries to about 2, entry 0
from zeroed to untouched, and unexplained file changes from a destroyed 1 GiB
fixture to none. `fsck.fat` went from free clusters inside chains, a truncated
file and 720 MB reclaimed, to a single complaint.

That remaining complaint is the mirror defect, left open on purpose: fixing it
while the free path could still zero entries would have written the damage into
the only surviving good copy. With V8 now confirmed here, it is safe to fix, and
after it a FAT32 volume the app has written should be `fsck.fat`-clean outright.

D4-C1 is reinstated.

---

### OnePlus 7 (GM1901) · Android 16 (SDK 36) · build 0.3.13 (46) commit dc29660 — VeraCrypt + exFAT

APK sha256 `cd657759…`, clean tree, installed immediately before the run,
awake and unthrottled at both ends.

| Field | Value |
|---|---|
| Drive | PNY 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + exFAT |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| seq read | 10.77 / 10.97 / 10.85 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 16 MATCHED the host-computed hashes** |
| fsck / compare | pending |

Second device to exercise the remount race fix. The log shows the same shape as
on the Huawei — the unmount completes in 12 ms and the app re-mounts the drive
412 ms later — and the latched check caught the empty window, so correctness ran
and passed.

---

### Huawei P20 Lite (ANE-LX1) · Android 9 (SDK 28) · build 0.3.13 (46) commit dc29660 — drive D, VeraCrypt + ext4

The fourth attempt at this cell, and the first to pass. Sections `write`,
`unaligned`, `correct` only — the read sections were measured on an earlier
attempt and are unchanged.

| Field | Value |
|---|---|
| Drive | Realtek card reader, 11927 MiB — VeraCrypt (AES/SHA-512, PIM 1) + ext4, `VCEXT4` |
| write verify | **ALL PASSED** — cached, cache-dropped, **and remounted** |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |

The A/B for `dc29660`. The three preceding attempts, on `6da214b`, `d216ed8` and
`99c4ab3`, all reported `verify (remounted): NOT PERFORMED` and lost the
remount-dependent sections. Same drive, same device, same command.

The cause was never a slow unmount. Instrumenting it showed the unmount
completing in 7 ms and the app re-mounting the still-attached drive 24 ms later
on its own; the benchmark's 300 ms poll never saw the gap and concluded the
volume had not unmounted. Two earlier fixes aimed at the consequences of that.

---

### Samsung Galaxy M30 — VeraCrypt + exFAT, verified against its baseline

The run itself is recorded below. This is its post-run verification, and it is
the clearest demonstration so far of what the baseline tool adds:

| | |
|---|---|
| `fsck.exfat` | **CLEAN** — 19 directories, 20,097 files |
| files changed | **none** beyond the runner's own report and `INDEX.txt` |
| boot region | **identical** |
| FAT | **7 bytes of 60,817,408 differ — about one entry** |

One allocation-table entry moved, for the one file the run wrote.

Set against the FAT32 drive measured by the same tool earlier the same day —
526,547 bytes and roughly 131,636 entries changed, entry 0 zeroed, and an
unrelated `FILL/` file's chain destroyed — the two are four orders of magnitude
apart. Both drives passed every on-device check. Only this comparison
distinguishes them.

---

### OnePlus 7 (GM1901) · Android 16 (SDK 36) · build 0.3.13 (46) commit d216ed8 — LUKS2 + ext4

APK sha256 `02312fe0…`, clean tree, awake and unthrottled, battery 92%.

| Field | Value |
|---|---|
| Drive | PNY 59136 MiB — LUKS2 (Argon2id) + ext4, `LUKS2EXT4` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 7.41 / 26.02 / 28.19 / 26.51 MB/s |
| seq read | 26.04 / 27.71 / 28.40 MB/s |
| random read | 3.5 ms each, 284.7 IOPS |
| write | 16 MiB → 0.78 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |

Replaces this device's earlier LUKS2 result, which was measured on a build
predating the ext4 metadata fixes and could not have gone into a tag report. The
fastest reads in the fleet — 28.4 MB/s sequential against the Pixel's 16.5 on the
same drive, which is a device difference and not a code one.

---

### Pixel 10 Pro XL · Android 17 (SDK 37) · build 0.3.13 (46) commit d216ed8 — LUKS1 + ext4

| Field | Value |
|---|---|
| Drive | PNY 59150 MiB — LUKS1 (PBKDF2) + ext4, `LUKS1EXT4` |
| block read | 1.26 / 13.39 / 19.32 / 22.26 MB/s |
| seq read | 16.54 / 16.41 / 15.85 MB/s |
| random read | 5.0 ms each, 199.9 IOPS |
| write | 16 MiB → 0.62 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED the host-computed hashes** |
| fsck | **CLEAN** — `e2fsck -fn`: 20039/3792896 files, 927643/15142400 blocks |
| baseline compare | **CLEAN** — see below |

**First pair of runs verified against a stored baseline.** Both this and the
Pixel's LUKS2 run were baselined before the run and compared after, with
`scripts/volume_baseline.sh`:

| | LUKS2 + ext4 | LUKS1 + ext4 |
|---|---|---|
| files unchanged | 20,007 of 20,009 | 20,009 of 20,011 |
| added | its own report | its own report |
| modified | `BENCH/reports/INDEX.txt` | `BENCH/reports/INDEX.txt` |
| free blocks | −1 | −1 |
| free inodes | −1 | −1 |

Every change is the benchmark's own output, and the metadata delta is exactly one
file's worth. This is a materially stronger statement than `fixtures` can make on
its own: that section covers 5 manifest entries, while this covers all ~20,000
files. The FAT32 corruption lived precisely in that gap — in a `FILL/` file no
manifest entry named.

---

### Samsung Galaxy M30 (SM-M305F) · Android 10 (SDK 29) · build 0.3.13 (46) commit d216ed8 — VeraCrypt + exFAT

APK sha256 `02312fe0…`, clean tree, awake and unthrottled at both ends, charging.

| Field | Value |
|---|---|
| Drive | PNY 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + exFAT |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 3.37 / 12.04 / 12.97 / 11.29 MB/s |
| seq read | 9.73 / 9.91 / 10.01 MB/s |
| random read | 6.2 ms each, 160.8 IOPS |
| write | 16 MiB → 0.35 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 16 MATCHED the host-computed hashes** |
| fsck | pending |

---

### Huawei P20 Lite (ANE-LX1) · Android 9 (SDK 28) · build 0.3.13 (46) commit d216ed8 — drive D, VeraCrypt + ext4

APK sha256 `02312fe0…`, clean tree, awake and unthrottled. **Partial — the
remount-dependent sections were lost.**

| Field | Value |
|---|---|
| Drive | Realtek card reader, 11927 MiB — VeraCrypt (AES/SHA-512, PIM 1) + ext4, `VCEXT4` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| seq read | 6.61 / 6.82 / 7.10 MB/s |
| write verify | **PARTIAL — 2 of 3**; the remount pass was not performed |
| unaligned | **FAILED** — `block device is closed (volume was unmounted)` |
| correctness | **NOT RUN** — "no live mount" |
| fixtures | **ALL 5 MATCHED the host-computed hashes** |
| fsck | pending |

The drive was healthy throughout: `fixtures` hashed five entries against host
values in the same run, after the two failures. What was lost was the *ability to
judge* the write path, not the write path itself.

Cause, and why this run still shows it: `remountAndProve` waited a flat 30 s for
the unmount, gave up, and returned — and the unmount then landed anyway, moments
later. The volume vanished after the function had concluded it had not, and
nothing re-mounted it, because the mount request is only issued past that return.
Fixed in `d7c8fcd`, which raises the budget to the 90 s already allowed for a
mount and re-issues the mount request before bailing. This run predates that
build.

Two earlier attempts at this cell failed the same way, on `6da214b` and
`d216ed8`. Both are recorded as this row rather than separately: same drive, same
device, same failure, differing only in which fix had landed.

---

### Pixel 10 Pro XL · Android 17 (SDK 37) · build 0.3.13 (46) commit d216ed8 — LUKS2 + ext4

APK sha256 `02312fe0…`, clean tree, awake and unthrottled at both ends.

| Field | Value |
|---|---|
| Drive | PNY 59136 MiB — LUKS2 (Argon2id) + ext4, `LUKS2EXT4` |
| Report | `otgbench-Pixel_10_Pro_XL-20260928-211430.txt` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 2.36 / 11.38 / 19.28 / 23.32 MB/s |
| seq read | 16.47 / 16.64 / 16.48 MB/s |
| random read | 4.2 ms each, 240.1 IOPS |
| write | 16 MiB → 0.64 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED the host-computed hashes** |
| fsck | **CLEAN** (host check 2026-09-29, after the drive's later runs): `e2fsck` clean; compare against the baseline shows only this run's report, the 2026-09-28 21:14 Pixel / 21:28 OnePlus pair, and `INDEX.txt`; free blocks and inodes down by exactly 2. |

Completes the Pixel's row: all six cases now measured on that device. It is also
the first run on `d216ed8`, and it passed the sections that fail on the Huawei —
which is consistent with the diagnosis there being a timeout tuned on fast
hardware rather than anything wrong with the code path itself.

---

### Huawei P20 Lite (ANE-LX1) · Android 9 (SDK 28) · build 0.3.13 (46) commit 98fae8f — LUKS2 + ext4

APK sha256 `ee9188b0…`, clean tree, awake and unthrottled at both ends.

| Field | Value |
|---|---|
| Drive | PNY 59136 MiB — LUKS2 (Argon2id) + ext4, `LUKS2EXT4` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 3.44 / 6.25 / 7.23 / 8.18 MB/s |
| seq read | 6.81 / 6.70 / 6.79 MB/s |
| random read | 8.4 ms each, 119.2 IOPS |
| dir listing | dense_short cold 652.5 / warm 212.4 ms; dense_lfn cold 708.7 / warm 242.5 |
| opens | short 216.8 ms each, lfn 231.3 ms each |
| write | 16 MiB → 0.53 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED the host-computed hashes** |
| fsck | pending |

Argon2id on the slowest device in the fleet, which is the case this cell exists
for: LUKS2's key derivation is memory-hard, and `prepare_drive_c.sh` pins
`--pbkdf-memory 65536` precisely because cryptsetup's desktop default of 1–4 GB
gets the process killed by Android's low-memory killer. It unlocked and ran
through without incident here.

---

### Huawei P20 Lite (ANE-LX1) · Android 9 (SDK 28) · build 0.3.13 (46) commit 98fae8f — exFAT

APK sha256 `ee9188b0…`, clean tree, awake and unthrottled at both ends, over WiFi.

| Field | Value |
|---|---|
| Drive | PNY 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + exFAT |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 2.32 / 7.72 / 9.04 / 8.58 MB/s |
| seq read | 6.54 / 6.77 / 6.69 MB/s |
| random read | 10.3 ms each, 97.0 IOPS |
| dir listing | dense_short cold 5460.3 / warm 433.9 ms; dense_lfn cold 8689.6 / warm 81.1 |
| opens | short 64.3 ms each, lfn 82.9 ms each |
| write | 16 MiB → 0.41 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 16 MATCHED the host-computed hashes** |
| fsck | **CLEAN** — `fsck.exfat`: 19 directories, 20096 files |

**The cell this fleet most needed.** This is the device whose 0.43 MB/s writes
exceeded the ten-second `FinalizerWatchdogDaemon` budget and killed the process,
which is why `ExFatFileSystem.pendingReleases` exists. It ran the full exFAT
suite — including hashing `seq_2g.bin` end to end over 329 s and two
10,000-entry listings — with no kill and no failure. The mechanism is exercised
on the hardware that broke it, not merely on faster phones where it never fired.

Its 0.41 MB/s write is the slowest figure in the log and is a device
characteristic, not a regression.

---

### Samsung Galaxy M30 (SM-M305F) · Android 10 (SDK 29) · build 0.3.13 (46) commit 98fae8f — LUKS1

APK sha256 `ee9188b0…`, clean tree, awake and unthrottled at both ends.

| Field | Value |
|---|---|
| Drive | PNY 59150 MiB — LUKS1 (PBKDF2) + ext4, `LUKS1EXT4` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 1.64 / 5.36 / 10.87 / 10.47 MB/s |
| seq read | 10.64 / 10.30 / 10.59 MB/s |
| random read | 6.2 ms each, 161.6 IOPS |
| write | 16 MiB → 0.45 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED the host-computed hashes** |
| fsck | **CLEAN** — `e2fsck -fn`: 20038/3792896 files, 927642/15142400 blocks |

Unlike this device's LUKS2 run earlier, this one was awake from the start, so
its throughput is usable. Against that LUKS2 run — same device, same session,
block-layer control 10.47 against 10.88 MB/s, 4% apart and therefore comparable —
LUKS1 reads slightly faster (10.6 against 10.0 MB/s sequential) and writes
slightly slower (0.45 against 0.56 MB/s). Both differences are small enough to be
run-to-run noise on a phone this slow; neither should be quoted as a LUKS1/LUKS2
finding without repeats.

---

### Samsung Galaxy M30 (SM-M305F) · Android 10 (SDK 29) · build 0.3.13 (46) commit 98fae8f

APK sha256 `ee9188b0…`, clean tree, on battery at 33%.

| Field | Value |
|---|---|
| Drive | PNY 59136 MiB — LUKS2 (Argon2id) + ext4, `LUKS2EXT4` |
| Report | `otgbench-SM-M305F-20260928-192923.txt` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 1.89 / 5.33 / 11.93 / 10.88 MB/s |
| seq read | 9.99 / 9.82 / 10.01 MB/s |
| random read | 6.9 ms each, 144.0 IOPS |
| dir listing | dense_short cold 470.0 / warm 152.3 ms; dense_lfn cold 494.0 / warm 161.3 |
| opens | short 143.1 ms each, lfn 152.8 ms each |
| write | 16 MiB → 0.56 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED the host-computed hashes** |
| fsck | **CLEAN** — `e2fsck -fn`: 20035/3784704 files, 927120/15138816 blocks |

**Throughput from this run is not usable.** It began with the screen off:

```
power : interactive=false deviceIdle=false powerSave=false
*** DEVICE IS IDLE OR THROTTLED — throughput here is not comparable
```

The screen was woken about a minute in and the end-of-run block reads
`interactive=true`, so it recovered — but it did not start clean, and a run that
spent its first minute throttled cannot have its figures compared with anything.
The verdicts are unaffected: every one of them is a hash or structural
comparison rather than a measurement.

---

### Huawei P20 Lite (ANE-LX1) · Android 9 (SDK 28) · build 0.3.13 (46) commit 98fae8f

APK sha256 `ee9188b0…`, clean tree, awake and unthrottled at both ends, on
battery. Driven entirely over WiFi — see the note below.

| Field | Value |
|---|---|
| Drive | PNY USB 3.2.1 FD, 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + FAT32, `VCFAT` |
| Report | `otgbench-ANE-LX1-20260928-192814.txt` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 1.63 / 6.13 / 7.87 / 8.06 MB/s (4 / 64 / 512 / 4096 KiB span) |
| seq read | 1.50 / 4.00 / 3.90 MB/s (32 / 128 / 512 KiB buf) |
| random read | 17.5 ms each, 57.2 IOPS |
| dir listing | dense_short cold 4834.9 / warm 1733.2 ms; dense_lfn cold 2550.9 / warm 588.5 |
| opens | short 1265.9 ms each, lfn 466.0 ms each |
| write | 16 MiB → 1.83 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 16 MATCHED the host-computed hashes** |
| fsck | not yet run — drive still on the phone |

First completed case on this device. It is the slowest of the four by a wide
margin — 8.06 MB/s block read against the Pixel's 35.33, and hashing `seq_2g.bin`
took 432 s at 4.74 MB/s against the Pixel's 65 s. Those figures are a device
characteristic, not a regression: `IO_PERFORMANCE.md` already records this phone
at roughly a quarter to a fifth of the others.

**`adb tcpip` over WiFi survived unplugging USB on this Android 9 device.**
`RUNNING_BENCHMARKS.md` states that legacy `adb tcpip` "does not survive losing
the USB transport", and steers Android ≤10 devices to the on-device OTG Bench
flow, which cannot verify on-disk correctness because backgrounding MainActivity
nulls the mount handlers. This entire run — install, mount, benchmark, remount
for the correctness section — was driven over `192.168.1.17:5555` with the cable
out, so that guidance is at least not universally true. Worth re-testing before
the doc is rewritten, since one success does not disprove a flaky behaviour.

---

### Pixel 10 Pro XL · Android 17 (SDK 37) · build 0.3.13 (46) commit e78cf0a — FAT32

APK sha256 `2db42f29…`, clean tree, awake and unthrottled, on a powered hub.
**The reference VeraCrypt+FAT32 run** — first complete one with every section
passing.

| Field | Value |
|---|---|
| Drive | PNY USB 3.2.1 FD, 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + FAT32, `VCFAT` |
| Report | `otgbench-Pixel_10_Pro_XL-20260928-190012.txt` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 2.02 / 16.92 / 29.68 / 32.59 MB/s (4 / 64 / 512 / 4096 KiB span) |
| seq read | 9.70 / 22.59 / 22.56 MB/s (32 / 128 / 512 KiB buf) |
| random read | 7.1 ms each, 141.4 IOPS |
| dir listing | dense_short cold 743.0 / warm 249.1 ms; dense_lfn cold 915.0 / warm 112.0 |
| opens | short 306.2 ms each, lfn 121.2 ms each |
| write | 16 MiB → 1.91 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 16 MATCHED the host-computed hashes** |
| fsck | not yet run — drive still on the phone |

First FAT32 run with working fixture hashing: three large files read end to end
(`seq_2g.bin` 78.0 s at 26.25 MB/s), two 10,000-entry listings, eleven nested
files. Both prerequisites landed today — the manifest had no hashes until
`regen_manifest.sh` was generalised, and the section that checks them was broken
until `e78cf0a`.

**Not comparable to the `d455547` FAT32 run.** Its write figure was 0.59 MB/s
against 1.91 here, which looks like a large improvement and is not a measurement
of one: the block-layer controls differ by 7% (32.59 against 35.09 MB/s at
4096 KiB), which is past the threshold this project treats as comparable, and
the earlier run was made on a phone at 21% battery powering the drive from its
own cell. Nothing in the code between those builds touches the FAT32 write path.

### Pixel 10 Pro XL · Android 17 (SDK 37) · build 0.3.13 (46) commit e78cf0a

APK sha256 `2db42f29…`, clean tree, awake and unthrottled throughout, on a
powered hub. **The reference VeraCrypt+exFAT run** — the first complete one with
every section passing.

| Field | Value |
|---|---|
| Drive | PNY USB 3.2.1 FD, 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + exFAT |
| Report | `otgbench-Pixel_10_Pro_XL-20260928-185058.txt` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| freeSpace | first 101.8 ms, then 68.6 ms avg |
| block read | 3.09 / 26.90 / 35.37 / 35.33 MB/s (4 / 64 / 512 / 4096 KiB span) |
| seq read | 30.07 / 31.24 / 31.27 MB/s (32 / 128 / 512 KiB buf) |
| random read | 2.6 ms each, 385.8 IOPS |
| dir listing | dense_short cold 1203.6 / warm 13.7 ms; dense_lfn cold 2057.5 / warm 20.0 |
| opens | short 12.0 ms each, lfn 16.1 ms each |
| write | 16 MiB → 0.63 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 16 MATCHED the host-computed hashes** |
| fsck | `fsck.exfat` CLEAN earlier the same day (19 dirs, 20091 files) |

The fixture hashes are the part worth noting: three large files read end to end
and hashed (`seq_1g.bin` 33.1 s, `seq_2g.bin` 64.9 s, `seq_256m.bin` 8.0 s at
~31 MB/s), two 10,000-entry directory listings, and eleven files down the nested
tree — all matching hashes computed on the host. This drive had **no** fixture
hash coverage at all until `regen_manifest.sh` was generalised, and the section
that checks them was broken until `e78cf0a`.

Block-layer control at 4096 KiB is 35.33 MB/s here against 36.25 on `110e1cd`,
a 2.5% difference, so the two runs are comparable and nothing regressed.

---

### Pixel 10 Pro XL · Android 17 (SDK 37) · build 0.3.13 (46) commit e78cf0a — fixtures only

APK sha256 `2db42f29…`, clean tree. The first verification run for the `fixtures`
fix, superseded by the full run above but kept because it is the A/B pair.

| Field | Value |
|---|---|
| Drive | PNY USB 3.2.1 FD, 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + exFAT |
| Report | `otgbench-Pixel_10_Pro_XL-20260928-184209.txt` |
| Sections | fixtures |
| fixtures | **ALL 16 MATCHED the host-computed hashes** |
| fsck | `fsck.exfat` CLEAN earlier the same day (19 dirs, 20091 files) |

This is the same drive and the same section that reported
`FAILED java.io.IOException: File is closed` on `110e1cd`. The fix is closing the
handle after the last read of it rather than before. Confirmed on hardware: the
section fails on the old build and passes on the new one.

**Throughput from this run is not usable.** The runner flagged it:

```
power : interactive=true deviceIdle=false powerSave=true
*** DEVICE IS IDLE OR THROTTLED — throughput here is not comparable
*** to an awake run; wake the screen and disable Doze before measuring
```

The phone had dropped to 20% battery and Android turned on battery saver. That
does not affect this run's verdict, which is a hash comparison rather than a
measurement, but none of its MB/s figures are quoted anywhere and none should be.

Before this run the drive had dropped off the USB bus entirely — `dumpsys usb`
listed no device, and a benchmark attempt sat through its full 90 s mount timeout
reporting `NO DRIVES MOUNTED`. Replugging restored it. The phone was powering a
USB 3.2 stick from a 21% battery at the time, which is the most likely
explanation. That attempt produced no result and is not logged as a run.

### Pixel 10 Pro XL · Android 17 (SDK 37) · build 0.3.13 (46) commit 110e1cd

APK sha256 `ab7f758f…`. Clean tree — the first run whose label names a tree it was
actually built from.

| Field | Value |
|---|---|
| Drive | PNY USB 3.2.1 FD, 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + exFAT |
| Report | `otgbench-Pixel_10_Pro_XL-20260928-181659.txt` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 2.25 / 24.88 / 34.74 / 36.25 MB/s (4 / 64 / 512 / 4096 KiB span) |
| seq read | 29.96 / 30.79 / 31.20 MB/s (32 / 128 / 512 KiB buf) |
| random read | 2.5 ms each, 399.7 IOPS |
| dir listing | dense_short cold 1256.4 / warm 15.9 ms; dense_lfn cold 1986.6 / warm 17.5 |
| opens | short 12.6 ms each, lfn 16.5 ms each |
| write | 16 MiB → 0.64 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **FAILED — `java.io.IOException: File is closed`** |
| fsck | `fsck.exfat` CLEAN before this run (19 dirs, 20091 files) |

The manifest had been regenerated with `regen_manifest.sh`, so this is the first
time the fixture hashing ran on this drive at all. It aborts roughly 29 s into the
first large file, and reproduces on its own with `--es tests fixtures` — so it is
not an interaction with the remount that the correctness section performs.

**This is not a regression from the commits under test.** The same section passes
on the ext4 drives (`ALL 5 MATCHED`), which go through libaums; the failure is in
`ExFatFile`, which none of today's commits touch, and it could not have been seen
here before because the manifest carried no hashes to check against.

Suspected cause, not yet proven: `ExFatFile.finalize()` sets `isClosed = true` and
queues its native node for release. `search()` builds a fresh `ExFatFile` for every
directory entry it walks past, so a single lookup litters the heap with wrappers
over live nodes — and ART may finalize an object while a method on it is still
running, which is what `Reference.reachabilityFence` exists for. A long read loop
under GC pressure is exactly the shape that provokes it. If that is right the same
failure is reachable from the DocumentsProvider, where copying a large file off an
exFAT drive runs the same loop, so it is worth settling rather than working around.

This run also confirms the `onDestroy` handler-ownership fix on hardware: the
sequence that produced "no mount handler installed" twice — back out of
MainActivity, relaunch, broadcast — mounted cleanly here.

### Pixel 10 Pro XL · Android 17 (SDK 37) · build 0.3.13 (46) commit d455547

APK sha256 `d1a9adc7…`. Label `d455547-dirty`; the dirt is six untracked scratch
scripts, so the tracked tree matches `d455547` exactly. (`gitDirty()` runs
`git status --porcelain`, which counts untracked files — worth knowing before
reading any `-dirty` label as uncommitted *code*.)

| Field | Value |
|---|---|
| Drive | PNY USB 3.2.1 FD, 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + FAT32, `VCFAT` |
| Report | `otgbench-Pixel_10_Pro_XL-20260928-180144.txt` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | — / 18.39 / 30.58 / 35.09 MB/s (4 / 64 / 512 / 4096 KiB span) |
| seq read | 9.78 / 22.11 / 22.86 MB/s (32 / 128 / 512 KiB buf) |
| random read | 6.2 ms each, 160.0 IOPS |
| dir listing | dense_short cold 786.9 / warm 310.4 ms; dense_lfn cold 821.8 / warm 110.3 |
| opens | short 299.5 ms each, lfn 115.9 ms each |
| write | 16 MiB → 0.59 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | not checked — manifest has no hashes (old prepare script) |
| fsck | not yet run — drive still on the phone |

Two earlier attempts at this run produced no result and are not logged: both died
at `*** no mount handler installed — is MainActivity running? ***` with
MainActivity visible and focused. That is the `onDestroy` ownership bug — a
finishing instance nulling its successor's handlers — fixed in the same commit as
this row.

### Pixel 10 Pro XL · Android 17 (SDK 37) · build 0.3.13 (46)

APK sha256 `f9d3269c…`. Report label `6d33f88-dirty` — **built from a dirty tree**:
the contents are `6d33f88` plus the UI fixes committed afterwards as `654ceda`.
This is the run that prompted the commit-before-build rule.

| Field | Value |
|---|---|
| Drive | PNY USB 3.2.1 FD, 59151 MiB — VeraCrypt (AES/SHA-512, PIM 1) + exFAT |
| Report | `otgbench-Pixel_10_Pro_XL-20260928-174901.txt` |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 3.22 / 29.32 / 34.14 / 34.22 MB/s (4 / 64 / 512 / 4096 KiB span) |
| seq read | 31.56 / 31.81 / 32.25 MB/s (32 / 128 / 512 KiB buf) |
| random read | 2.5 ms each, 406.2 IOPS |
| dir listing | dense_short cold 1227.9 ms / warm 13.7 ms; dense_lfn cold 1978.5 / warm 21.1 |
| opens | short 12.6 ms each, lfn 18.6 ms each |
| write | 16 MiB → 0.67 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | not checked — this drive's manifest predates the hash check |
| fsck | **CLEAN** — `fsck.exfat` (exfatprogs 1.3.2): 19 directories, 20091 files |

Regression check for `6d33f88` / `654ceda`. The volume still classifies as
VERACRYPT, which is the case the classification change had to leave alone: a
VeraCrypt header is random, so `FilesystemDetector` returns Unknown and the
residual guess stands.

### Pixel 10 Pro XL · Android 17 (SDK 37) · build 0.3.13 (46) commit cdd87b5

Drive D (see `TEST_DATA.md` §11a), first hardware run of VeraCrypt+ext4 and of
the plain-ext4 control.

**p2 — plain ext4, `PLAINEXT4`, 8947 MiB** — report `…-20260928-173746.txt`

| Field | Value |
|---|---|
| Commit | APK sha256 `d20bec6b…`, label `cdd87b5-dirty` — contents are `cdd87b5` plus the classification work later committed as `6d33f88`, without its `restoreDeferredCandidates` fix |
| Sections | free, block, dir, path, seq, random, opens, write, unaligned, correct, fixtures |
| block read | 1.57 / 44.08 / 48.09 / 50.16 MB/s |
| seq read | 32.84 / 33.74 / 35.92 MB/s |
| random read | 105.8 ms each, 9.45 IOPS |
| dir listing | dense_short cold 175.7 / warm 65.5 ms; dense_lfn cold 285.0 / warm 72.9 |
| opens | short 70.4 ms each, lfn 71.8 ms each |
| write | 16 MiB → 0.99 MB/s |
| write verify | **PARTIAL — 2 of 3 passes**; the remount pass was not performed |
| unaligned | **NOT VERIFIED** — no remount |
| correctness | **NOT VERIFIED** — no remount |
| fixtures | **ALL 5 MATCHED** the host-computed hashes |
| e2fsck | **CLEAN** — 20044/573440 files, 672300/2290432 blocks |

The three `PARTIAL`/`NOT VERIFIED` verdicts are a runner limitation, not a result:
those sections judge themselves after a remount, and the only remount path the
runner has takes a password, so an unencrypted partition cannot be fully judged on
the device. The host `e2fsck` covers it instead. See `RUNNING_BENCHMARKS.md`.

**p1 — VeraCrypt (AES/SHA-512, PIM 1) + ext4, `VCEXT4`, 11927 MiB**

| Field | Value |
|---|---|
| Report | `…-20260928-172852.txt` (write sections), `…-20260928-172532.txt` (reads) |
| Commit | `cdd87b5-dirty`; the dirt was untracked scripts only, so the code matches `cdd87b5` |
| Sections | reads in one run, then write, unaligned, correct, fixtures in a second |
| block read | 1.24 / 17.59 / 26.98 / 33.01 MB/s |
| seq read | 25.28 / 26.72 / 25.51 MB/s |
| random read | 4.8 ms each, 209.3 IOPS |
| dir listing | dense_short cold 150.2 / warm 49.2 ms; dense_lfn cold 341.0 / warm 52.1 |
| opens | short 68.3 ms each, lfn 74.1 ms each |
| write | 16 MiB → 3.05 MB/s |
| write verify | **ALL PASSED** (cached, cache-dropped, remounted) |
| unaligned | **A + B PASS** |
| correctness | **ALL PASSED** (A–G) |
| fixtures | **ALL 5 MATCHED** the host-computed hashes |
| e2fsck | **CLEAN** — 20035/764032 files, 685283/3053504 blocks |

**Do not read p1 against p2 as an A/B.** Their block-layer controls differ (33.0 vs
50.2 MB/s at 4096 KiB), which by this project's own rule means the arms are not
comparable — p1 ran on a fresh mount, p2 on a long-lived one. The crypto layer
costs something here; these numbers do not measure how much.

The first p1 run (`…-172532.txt`) omitted `--es tests` and therefore ran the
read-only sections only. It is listed because it happened, not because it proves
anything about the write path.

### OnePlus 7 · Android 16 · LUKS2 + ext4

| Field | Value |
|---|---|
| write | ALL PASSED, 0.73 MB/s |
| correctness | ALL PASSED |
| fixtures | ALL 5 MATCHED |
| e2fsck | CLEAN |

### Pixel 10 Pro XL · Android 17 · LUKS1 + ext4

| Field | Value |
|---|---|
| write | ALL PASSED, 0.82 MB/s |
| correctness | ALL PASSED |
| fixtures | ALL 5 MATCHED |
| e2fsck | CLEAN |

### OnePlus 7 · Android 16 · LUKS1 + ext4

| Field | Value |
|---|---|
| write | ALL PASSED, 0.76 MB/s |
| correctness | ALL PASSED |
| fixtures | ALL 5 MATCHED |
| e2fsck | CLEAN |

The three LUKS rows above are carried over from the runs that validated the ext4
write fixes. They are recorded at the level of detail that was captured at the
time — the per-section read figures were not, which is the gap this file exists to
stop recurring.
