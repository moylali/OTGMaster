# OTG Master

[![CI](https://github.com/moylali/OTGMaster/actions/workflows/ci.yml/badge.svg)](https://github.com/moylali/OTGMaster/actions/workflows/ci.yml)
[![License: GPL v3 or later](https://img.shields.io/badge/license-GPL--3.0--or--later-blue.svg)](LICENSE)

Android app to open encrypted USB mass-storage devices for read/write without root.

- Read and write encrypted drives
  - Encryption types: VeraCrypt, LUKS1, LUKS2, BitLocker
  - File systems: FAT32, exFAT, NTFS, ext4
  - VeraCrypt hidden volumes, with hidden volume protection (0.5.1 onwards)
- Read Mac APFS drives, plain or encrypted, and HFS+ (Mac OS Extended) drives
- Format a partition as FAT32, exFAT, ext4 (0.5.0 onwards) or NTFS (0.5.0 onwards)
- Encrypt a partition as VeraCrypt or LUKS2 (0.5.0 onwards), with FAT32, exFAT, ext4 (0.5.0 onwards) or NTFS (0.5.0 onwards) inside
- Make incremental backups using restic (0.5.0 onwards)
- Recover deleted files from FAT32 and exFAT drives (0.5.0 onwards)
- Browse another phone's files over OTG (0.5.0 onwards)

<p align="center">
  <a href="https://f-droid.org/packages/app.fayaz.otgmaster/">
    <img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80">
  </a>
  &emsp;&emsp;
  <a href="https://play.google.com/store/apps/details?id=app.fayaz.otgmaster">
    <img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get it on Google Play" height="80">
  </a>
  <br>
  <a href="https://f-droid.org/packages/app.fayaz.otgmaster/">
    <img src="https://api.qrserver.com/v1/create-qr-code/?size=130x130&data=https://f-droid.org/packages/app.fayaz.otgmaster/" alt="F-Droid QR Code">
  </a>
  &emsp;&emsp;&emsp;&emsp;&emsp;&emsp;&emsp;&emsp;&emsp;
  <a href="https://play.google.com/store/apps/details?id=app.fayaz.otgmaster">
    <img src="https://api.qrserver.com/v1/create-qr-code/?size=130x130&data=https://play.google.com/store/apps/details?id=app.fayaz.otgmaster" alt="Google Play QR Code">
  </a>
</p>

### How it works

The app cannot perform a kernel mount on non-rooted Android. Instead it:

1. Requests USB Host permission for a mass-storage device.
2. Reads raw sectors through a userspace USB Mass Storage adapter ([libaums](libaums/)).
3. Probes MBR/GPT partitions and detects the encryption type (VeraCrypt, LUKS1, LUKS2, BitLocker or encrypted APFS) on each.
4. Unlocks the volume header and exposes a decrypted block-device wrapper:
   - **VeraCrypt**: AES, Serpent or Twofish, or the cascades AES-Twofish, AES-Twofish-Serpent, Serpent-AES, Serpent-Twofish-AES and Twofish-Serpent, with the SHA-512 or Argon2id header KDF (SHA-256, Whirlpool and Streebog are not supported); a damaged main header can be read from its backup copy
   - **LUKS1**: PBKDF2 with SHA-1, SHA-256 or SHA-512; aes-xts-plain64 with 512-bit keys
   - **LUKS2**: PBKDF2, Argon2i or Argon2id keyslots; aes-xts-plain64 with 512-bit keys and 512- to 4096-byte sectors. A volume with another cipher or key size, dm-integrity, or an unfinished reencryption is refused with a message that says why
   - **BitLocker**: password, recovery key, or a .BEK key file (*from 0.5.4*); XTS-AES and AES-CBC, with or without the Elephant diffuser
   - **APFS (Encrypted)**: the password goes to the filesystem reader, which unwraps the volume key itself
5. Feeds the decrypted block device into a userspace filesystem reader (FAT32 via libaums, exFAT via a vendored native `libexfat`, ext4 via a pure-Kotlin driver, NTFS via a vendored `libntfs-3g`, APFS, read-only, via a vendored `libfsapfs`, and HFS+, read-only, via a vendored `libfshfs`).
6. Shows files in the app and through a `DocumentsProvider`, so other apps (Files, Gallery, etc.) can browse the unlocked volume.
7. Formats and encrypts from a mounted drive's actions (on the card when they fit, else under **More actions**), after the user types ERASE:
   - **Format** writes an empty filesystem of the same size, with the label you give: FAT32, exFAT, ext4 or NTFS (ext4 and NTFS *from 0.5.0*), the current one by default. A volume inside an encrypted container stays in it, with the same password. Inside BitLocker (*from 0.5.4*) it is FAT32, exFAT or NTFS, laid out around BitLocker's own data, which it marks as bad clusters
   - **Encrypt** erases the partition and creates a new VeraCrypt volume (any of the ciphers and cascades above, SHA-512 or Argon2id, optional PIM and keyfiles) or, *from 0.5.0*, a LUKS2 volume (AES-XTS, Argon2id) that Linux opens with its own tools. Either holds a new FAT32, exFAT, ext4 or NTFS filesystem
   - Both overwrite every sector by default; **Quick** writes only the filesystem structures, and the old data stays on the drive until overwritten
8. *From 0.5.0*:
   - **Back up** copies a folder from a source to a target, each either the phone's storage or a mounted partition, once now and then daily, weekly or monthly. A backup is **Plain** (dated full copies) or **Incremental** (snapshots in the [restic](https://restic.net) repository format). A computer opens those snapshots with `restic`, and a repository restic made is backed up into the same way. The app reminds you when a backup is overdue and names the drive to plug in. **Manage backups** on the main screen lists every backup's reminders and run history, and mounts an incremental backup read-only, one folder per snapshot, for the Files app
   - **Recover deleted files…** lists the files a FAT32 or exFAT filesystem has deleted (only those) and copies the chosen ones to another drive or the phone; nothing is written to the drive being recovered
   - Another phone or a camera connected over USB (MTP/PTP) shows up as read-only drives, one per storage

### Roadmap

- **APFS**: write support. APFS is read-only today, plain or encrypted.

### Known limitations

- **Unplugging an exFAT drive while files are being written to it can damage
  it.** libexfat marks newly used space in its allocation bitmap only when a file
  is closed or the drive is unmounted, but writes the directory entries and
  cluster links that point at that space straight away. A drive pulled in
  between can have a file or folder pointing at space still marked free, which a
  later write can then reuse. Unmount before unplugging. If a drive does drop
  mid-write, check it on a computer (`fsck.exfat`) before writing to it again.
  FAT32 and ext4 are not affected in this way. A fix is planned.

### Feedback

You can report issues, request features or share your thoughts on our [GitHub Issues page](https://github.com/moylali/OTGMaster/issues).

To send feedback privately or without a GitHub account, use our [anonymous feedback form](https://otgmaster-feedback.moylali.workers.dev/).

### Build

```bash
./gradlew :app:assembleDebug
```

A signed release build also requires a `keystore.properties` file at the repo root
(never commit it; see `.gitignore`) with `storeFile`, `storePassword`, `keyAlias`, and
`keyPassword` entries; without it, `assembleRelease` produces an unsigned APK.

```bash
./gradlew :app:assembleRelease
```

### Testing

#### Unit tests

JVM unit tests (e.g. `FilesystemDetector`) run without a device:

```bash
./gradlew :mount-core:test :file-formats:test :disk-engine:testDebugUnitTest :saf-provider:testDebugUnitTest :app-common:testDebugUnitTest :app:testDebugUnitTest
```

#### UI testing

The full device end-to-end suite (VeraCrypt/LUKS/BitLocker unlock + mount against generated test
volumes, run on a QEMU Android emulator) is documented in `scripts/run_e2e_tests.sh` and is not part
of CI, since it needs real USB-device emulation that isn't available on hosted runners. It covers
every filesystem in every container the app supports (`scripts/make_e2e_matrix.py`) plus the
older single-feature cases, making backups through the app, and one case per option of the
VeraCrypt forms: 100 in all. `scripts/run_e2e_parallel.sh` runs them across three emulators and
merges one report; fixtures are built without root
(see `docs/TEST_DATA.md` §6a).

**Generating test data** (including how to add a fixture for a new cipher, hash,
filesystem or container format, the per-case file contract, and the traps in the three
generators) is documented in **[docs/TEST_DATA.md](docs/TEST_DATA.md)**.

#### Read/Write tests

For measuring a drive's read/write performance and correctness, see [docs/RUNNING_BENCHMARKS.md](docs/RUNNING_BENCHMARKS.md)
and the reference figures in [docs/BENCHMARK_RESULTS.md](docs/BENCHMARK_RESULTS.md).

### CI/CD

- `.github/workflows/ci.yml` runs unit tests and a debug build on every push/PR to `main`.
- `.github/workflows/release.yml` builds and signs a release APK and publishes a GitHub
  Release whenever a tag matching `v*.*.*` is pushed. See that file for the repository
  secrets it requires.

### License

GPL-3.0-or-later: see [LICENSE](LICENSE). The app and its source, and the binary that
statically links every component below, are distributed under it. Each component's own
licence permits this: `libexfat` and `libntfs-3g` are GPL-2.0-or-later, `libfsapfs`, `libfshfs` and their
libyal libraries LGPL-3.0-or-later, the Apache-2.0 components (libaums,
mbedTLS, Commons Compress) are compatible with GPL-3.0, XZ for Java is 0BSD, zstd's decoder is taken under BSD-3-Clause, and LibTomCrypt's Twofish and the
Argon2 reference implementation are public domain or dual-licensed with a permissive option.

### Third-party components

| Component | License | Notes |
|---|---|---|
| [libaums](libaums/) | Apache-2.0 | USB mass-storage + FAT32 filesystem driver |
| [mbedTLS](disk-engine/src/main/cpp/mbedtls/) | Apache-2.0 OR GPL-2.0-or-later | AES, PBKDF2, SHA-512 primitives |
| `libexfat` (`disk-engine/src/main/cpp/exfat/`) | GPL-2.0-or-later | exFAT filesystem driver |
| [libntfs-3g](https://github.com/tuxera/ntfs-3g) (`disk-engine/src/main/cpp/ntfs-3g/`) | GPL-2.0-or-later | NTFS filesystem driver; pinned in [VENDOR_FIXES.md](docs/VENDOR_FIXES.md) |
| [libfshfs](https://github.com/libyal/libfshfs) (`disk-engine/src/main/cpp/libfshfs/`) | LGPL-3.0-or-later | HFS+ and HFSX reader, read-only; built against libfsapfs's libyal libraries, which are byte-identical to its own; pinned in [VENDOR_FIXES.md](docs/VENDOR_FIXES.md) |
| [libfsapfs](https://github.com/libyal/libfsapfs) and 16 libyal libraries (`disk-engine/src/main/cpp/libfsapfs/`) | LGPL-3.0-or-later | APFS reader, plain and natively encrypted; pinned in [VENDOR_FIXES.md](docs/VENDOR_FIXES.md). LGPL-3.0 code cannot be combined into a GPL-2.0-only binary, which is why the project moved to GPL-3.0-or-later |
| Serpent from the Linux kernel (`disk-engine/src/main/cpp/serpent/serpent_generic.c`) | GPL-2.0-or-later | `crypto/serpent_generic.c` at v6.12, pinned in [VENDOR_FIXES.md](docs/VENDOR_FIXES.md); see [PROVENANCE.md](disk-engine/src/main/cpp/serpent/PROVENANCE.md) |
| [zstd](https://github.com/facebook/zstd) decoder (`disk-engine/src/main/cpp/zstd/`) | BSD-3-Clause OR GPL-2.0-only | Reads restic's compressed repositories; v1.5.7, pinned in [VENDOR_FIXES.md](docs/VENDOR_FIXES.md) |
| [LibTomCrypt](https://github.com/libtom/libtomcrypt) Twofish (`disk-engine/src/main/cpp/libtomcrypt/`) | Public domain OR WTFPL | Twofish for VeraCrypt volumes and cascades; pinned in [VENDOR_FIXES.md](docs/VENDOR_FIXES.md) |
| [Apache Commons Compress](https://commons.apache.org/proper/commons-compress/) 1.27.1, with commons-io, commons-lang3 and commons-codec | Apache-2.0 | Container Master's 7z reader (`file-formats`), a Maven dependency |
| [XZ for Java](https://tukaani.org/xz/java.html) 1.10 | 0BSD | LZMA and LZMA2 decoding for 7z (`file-formats`), a Maven dependency |
| [Argon2 reference implementation](https://github.com/P-H-C/phc-winner-argon2) (`disk-engine/src/main/cpp/argon2/`) | CC0-1.0 OR Apache-2.0 | Argon2 KDF for VeraCrypt headers and LUKS2 key slots; pinned in [VENDOR_FIXES.md](docs/VENDOR_FIXES.md) |

### Support

- Help with refinement and translations of the text shown in the app.
- Report issues via the [feedback form](https://otgmaster-feedback.moylali.workers.dev/) or [GitHub issues](https://github.com/moylali/OTGMaster/issues) to help make the app stable.
- Donate to support the app via Ko-fi: <a href="https://ko-fi.com/moylali"><img src="https://ko-fi.com/img/githubbutton_sm.svg" height="32" align="absmiddle" alt="Support Me on Ko-fi"></a>
