# container-v0.1.0 (Container Master 0.1.0, versionCode 1): regression report

Container Master's first release. `AGENTS.md` commit rule 3 asks for at least four devices: three
phones and an Android 14 emulator ran the full Container Master E2E suite
(`scripts/run_container_e2e.sh`), with the owner's Mac samples (`CM_SAMPLES`) on all four, and, on
the OnePlus 7, with a USB stick that OTG Master had unlocked (`CM_OTG_ROOT`).

## Build under test

The debug build of `container-app` 0.1.0 (1), package `app.fayaz.containermaster`. The phones ran
`ec704ff`, the head of #261; the emulator ran `5675c07`, the head of #262. Their app code is the same:
#262 added only store screenshots and `docs/BENCHMARK_RUNS.md` (`git diff --stat ec704ff e1c4a75`
lists those six files and nothing else), and this report's commit adds only docs. The release AAB
and APK are built by CI from the tag; these runs used the debug build, which has the same code and
resources.

## Devices

| Device | Android | Build | Screen |
|---|---|---|---|
| OnePlus 7 (GM1901), LineageOS 23.2 | 16 | `ec704ff` | 1080×2340 |
| Pixel 7 Pro | 17 | `ec704ff` | 1080×2340 (its resolution setting, checked after the runs) |
| Redmi 4 (LineageOS) | 16 | `ec704ff` | 720×1280 |
| Emulator, `sdk_gphone64_x86_64` (OTG_Test_Device AVD) | 14 | `5675c07` | 1080×2400 |

## What the suite covers

Each case picks its file through the system picker, as a user does, and reads files out of the
opened container by SHA-256 through another app's grant (`tools/saf-probe`), so every read goes
through the DocumentsProvider.

- **VeraCrypt**: ext4, NTFS, FAT16 and FAT32 inside. Every cipher and cascade, every hash
  including Argon2, PIM, keyfiles, hidden volumes, hidden-volume protection and the backup header,
  one case per form option. Fixtures made by desktop VeraCrypt.
- **LUKS1 and LUKS2**: ext4 inside, made by cryptsetup.
- **Archives and images**: ZIP, ISO 9660 with Joliet names, TAR, TAR.GZ, 7z (plain and
  encrypted), AES Crypt v2 and v3, and an MBR disk image with two partitions.
- **Mac**: hdiutil DMGs with HFS+ (zlib and LZFSE) and APFS (LZFSE), and HFS+ and APFS sparse
  bundles. All 9 files in each read and match the checksums the Mac took.
- **Backups**: a restic repository, chosen by its `config` file.
- **Writes**, with Read-only mode off: VeraCrypt ext4 and LUKS2. Each container was then pulled to
  the host, decrypted in Python and checked with `e2fsck -fn`: clean, and the written file
  matched.
- **Lifecycle**: Lock, Lock all, the idle lock, lock on screen off, a client holding a descriptor
  across a lock, the app process killed while a container is open, and the foreground service.
- **Open with**: the MIME types Android resolves to Container Master, and a ZIP and a VeraCrypt
  file handed over by another app.
- **UI**: Settings, the log, Report issue, and Remember passwords (emulator only, because it sets
  a screen-lock PIN).
- **From a USB drive OTG Master unlocked** (`otg_drive`, OnePlus 7 only): VeraCrypt (ext4 and
  NTFS), LUKS1, LUKS2, ZIP, ISO, TAR, TAR.GZ, 7z (plain and encrypted), AES Crypt v2 and v3, a DMG,
  both partitions of a disk image, a restic repository and a sparse bundle, each opened from the
  stick (SanDisk Cruzer Blade, VeraCrypt with ext4 inside).

## Results

| Case | OnePlus 7 | Pixel 7 Pro | Redmi 4 | Emulator |
|---|---|---|---|---|
| `unlock_read` | ✅ | ✅ | ✅ | ✅ |
| `ntfs` | ✅ | ✅ | ✅ | ✅ |
| `wrong_password` | ✅ | ✅ | ✅ | ✅ |
| `relock_grant` | ✅ | ✅ | ✅ | ✅ |
| `already_open` | ✅ | ✅ | ✅ | ✅ |
| `luks2_ext4` | ✅ | ✅ | ✅ | ✅ |
| `luks1_ext4` | ✅ | ✅ | ✅ | ✅ |
| `logs_report` | ✅ | ✅ | ✅ | ✅ |
| `idle_lock` | ✅ | ✅ | ❌ → ✅ rerun | ✅ |
| `held_fd_lock` | ✅ | ✅ | ✅ | ✅ |
| `zip_read` | ✅ | ✅ | ✅ | ✅ |
| `iso_read` | ✅ | ✅ | ✅ | ✅ |
| `aescrypt` | ✅ | ✅ | ✅ | ✅ |
| `aescrypt_v3` | ✅ | ✅ | ✅ | ✅ |
| `ui_killed` | ✅ | ✅ | ✅ | ✅ |
| `zip_and_veracrypt` | ✅ | ✅ | ✅ | ✅ |
| `screen_settings` | ✅ | ✅ | ✅ | ✅ |
| `open_with_types` | ✅ | ✅ | ✅ | ✅ |
| `open_with_zip` | ✅ | ✅ | ✅ | ✅ |
| `open_with_veracrypt` | ✅ | ✅ | ✅ | ✅ |
| `remember_password` | ⏭️ | ⏭️ | ⏭️ | ✅ |
| `read_only_default` | ✅ | ✅ | ✅ | ✅ |
| `write_veracrypt` | ✅ | ✅ | ✅ | ✅ |
| `write_luks2` | ✅ | ✅ | ✅ | ✅ |
| `tar_read` | ✅ | ✅ | ✅ | ✅ |
| `targz_read` | ✅ | ✅ | ✅ | ✅ |
| `sevenzip_read` | ✅ | ✅ | ✅ | ✅ |
| `sevenzip_encrypted` | ✅ | ✅ | ✅ | ✅ |
| `open_with_targz` | ✅ | ✅ | ✅ | ✅ |
| `restic_read` | ✅ | ✅ | ✅ | ❌ → ✅ rerun |
| `dmg_read` | ✅ | ✅ | ✅ | ✅ |
| `sparsebundle_read` | ✅ | ✅ | ✅ | ❌ → ✅ rerun |
| `image_two_partitions` | ✅ | ✅ | ✅ | ✅ |
| `image_gpt` | ✅ | ✅ | ✅ | ✅ |
| `image_whole` | ✅ | ✅ | ✅ | ✅ |
| `image_apfs` | ✅ | ✅ | ✅ | ✅ |
| `image_invalid` | ✅ | ✅ | ✅ | ✅ |
| `mac_samples` | ✅ | ✅ | ✅ | ✅ |
| `vc_cipher_serpent` | ✅ | ✅ | ✅ | ✅ |
| `vc_cipher_twofish` | ✅ | ✅ | ✅ | ✅ |
| `vc_cipher_serpent_aes` | ✅ | ✅ | ✅ | ✅ |
| `vc_cipher_unlock_opt_aes_twofish` | ✅ | ✅ | ✅ | ✅ |
| `vc_cipher_unlock_opt_serpent_twofish_aes` | ✅ | ✅ | ✅ | ✅ |
| `vc_cipher_unlock_opt_twofish_serpent` | ✅ | ✅ | ✅ | ✅ |
| `vc_cascade_argon2` | ✅ | ✅ | ✅ | ✅ |
| `vc_keyfile` | ✅ | ✅ | ✅ | ✅ |
| `vc_keyfile_pim` | ✅ | ✅ | ✅ | ✅ |
| `vc_keyfiles_2` | ✅ | ✅ | ✅ | ✅ |
| `vc_keyfiles_only` | ✅ | ✅ | ✅ | ✅ |
| `vc_no_pim` | ✅ | ✅ | ✅ | ✅ |
| `vc_backup_header` | ✅ | ✅ | ✅ | ✅ |
| `vc_hidden_unlock` | ✅ | ✅ | ✅ | ✅ |
| `vc_hidden_outer` | ✅ | ✅ | ✅ | ✅ |
| `vc_hidden_wrong_password` | ✅ | ✅ | ✅ | ✅ |
| `vc_hidden_cipher` | ✅ | ✅ | ✅ | ✅ |
| `vc_hidden_hash` | ✅ | ✅ | ✅ | ✅ |
| `vc_hidden_keyfile` | ✅ | ✅ | ✅ | ✅ |
| `vc_hidden_pim` | ✅ | ✅ | ✅ | ✅ |
| `vc_protect_safe` | ✅ | ✅ | ✅ | ✅ |
| `vc_protect_trigger` | ✅ | ✅ | ✅ | ✅ |
| `vc_protect_wrong_password` | ✅ | ✅ | ✅ | ✅ |
| `otg_drive` | ✅ | ⏭️ | ⏭️ | ⏭️ |
| `lock_all_service` | ✅ | ✅ | ✅ | ✅ |

| | OnePlus 7 | Pixel 7 Pro | Redmi 4 | Emulator |
|---|---|---|---|---|
| Passed | 62 | 61 | 60 | 60 |
| Failed | 0 | 0 | 1 | 2 |
| Skipped | 1 | 2 | 2 | 1 |

The counts are each device's single full run. They count the three ❌ cells as failures; the
reruns are listed only under Failures.

- **Skipped:** `remember_password` on the phones, because it sets a screen-lock PIN and runs only
  on an emulator. `otg_drive` everywhere but the OnePlus 7, the phone the USB stick was on.

### Failures

- **Redmi 4, `idle_lock`:** "the log does not say it locked for idleness". The lock happened: the
  read after 75 s idle failed and nothing was listed as open. The case then looks for the log line
  on screen, and on the Redmi's 720×1280 screen it was not in view. Rerun alone on the same
  `ec704ff`, it passed, and logcat shows the line the app wrote: `Locked ⁨cm-ext4.hc⁩
  (681766bfb6), idle for more than 1 min`.
- **Emulator, `restic_read` and `sparsebundle_read`:** "could not pick the folder". A trace showed
  the picker's Downloads view listing the repository's folders but not its `config` file. The
  Downloads view lists what Android's media store has indexed, and files the script copies over
  `adb push` are not indexed until scanned; a file a user downloads is indexed when it lands. The
  test script already scans the Mac sample bundles after pushing them (`de5bad7`) but not these two
  fixtures. After a `MEDIA_SCANNER_SCAN_FILE` broadcast for each, both cases passed on the same
  build. The script will scan them too in its next change.

No failure was in the app.

## OTG Master on the same code

The parallel OTG Master E2E ran on `ec704ff` on three emulators: 174 of 174 passed, with one flaky
case (`report_issue`, GitHub search indexing latency; it passed on retry). The full report header
and summary are in #261's description.

## Changes on main after this report

Two PRs merged after the report, before any tag. Neither changes app source, resources or
manifests:

- **#265** (`bf47177`): the container E2E scans every folder it pushes into the media store, the
  fix for the emulator's two picker failures above. On its head, the emulator, booted with an empty
  Download, passed 62 cases with none failed, including `restic_read` and `sparsebundle_read`. The
  Pixel 7 Pro passed 61 with none failed. The OnePlus 7 passed 61 and failed `otg_drive`, because
  OTG Master was no longer serving the SanDisk stick; the case does not depend on the change.
  OTG Master's E2E passed 174 of 174.
- **#267** (`46a3880`): OTG Master's module moves from `app/` to `otg-app/`, with `app` as a
  symlink. The Gradle module, package and every source file are unchanged; only the folder,
  `settings.gradle.kts`, path references in CI and scripts, and comments differ
  (`git diff -M ec704ff 46a3880` outside docs, scripts and store images: 148 files, nearly all pure renames, 24 lines added and 17 removed).
  On its head, OTG Master's E2E passed 174 of 174 (`m_luks2_4k_ntfs` flaky: a UiAutomator
  `StaleObjectException`, passed on retry). The OnePlus 7 passed 61 container cases with none
  failed. The Pixel 7 Pro passed 60 and failed `mac_samples` at a picker step; rerun alone, it
  passed.
