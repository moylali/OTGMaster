# Vendored dependency registry

Every vendored dependency is recorded here: what it is pinned to, why it is vendored
at all, and every local patch applied to it. A patch that is not in this file will be
lost the next time upstream is pulled.

See `AGENTS.md` for what a new entry must contain and how to record an upstream pull.

## Index

| Library | Upstream | Pinned commit | Vendored in |
|---|---|---|---|
| `libaums/` | [magnusja/libaums](https://github.com/magnusja/libaums) | `57fa482` | `b03705d` (last pull) |
| `disk-engine/src/main/cpp/exfat/` | [relan/exfat](https://github.com/relan/exfat) | see note below | pre-dates this registry |
| `disk-engine/src/main/cpp/ntfs-3g/` | [tuxera/ntfs-3g](https://github.com/tuxera/ntfs-3g) | `7f0f841` (2026.9.28) | see the section below |
| `disk-engine/src/main/cpp/libfshfs/` | [libyal/libfshfs](https://github.com/libyal/libfshfs) (its libyal libraries are libfsapfs's) | `ccf175d` (20260922) | see the section below |
| `disk-engine/src/main/cpp/libfsapfs/` | [libyal/libfsapfs](https://github.com/libyal/libfsapfs) + 16 libyal libraries | `f63c83b` (20260921) | see the section below |
| `disk-engine/src/test/resources/bitlk/bitlk-images.tar.xz` (test data) | [cryptsetup](https://gitlab.com/cryptsetup/cryptsetup) | `ca4cc7a` | see the section below |
| `disk-engine/src/main/cpp/` (VeraCrypt primitives, mbedtls) | VeraCrypt / Mbed-TLS | see note below | pre-dates this registry |
| `disk-engine/src/main/cpp/serpent/serpent_generic.c` | [torvalds/linux](https://github.com/torvalds/linux) `crypto/serpent_generic.c` | `adc2186` (v6.12) | see the section below |
| `disk-engine/src/main/cpp/libtomcrypt/` (Twofish only) | [libtom/libtomcrypt](https://github.com/libtom/libtomcrypt) | `7e7eb69` (v1.18.2) | see the section below |
| `disk-engine/src/main/cpp/argon2/` | [P-H-C/phc-winner-argon2](https://github.com/P-H-C/phc-winner-argon2) | `f57e61e` | see the section below |
| `disk-engine/src/main/cpp/zstd/` (decoder only) | [facebook/zstd](https://github.com/facebook/zstd) | `f8745da` (v1.5.7) | see the section below |

**Licences** are listed in the table in `README.md`, which is authoritative: this
registry deliberately does not restate them, to avoid the two drifting apart.

**Note on the C trees.** Their upstream pins were not recorded when they were brought
in, so the exact commits are unknown. They should be established and written down the
next time either is touched; until then an upstream pull cannot be done safely,
because there is no baseline to diff against. This is precisely the gap the registry
exists to prevent, and it is the reason the rule in `AGENTS.md` requires a full SHA
before a vendoring commit lands.

---

# `disk-engine/src/main/cpp/serpent/serpent_generic.c`

The Linux kernel's Serpent (Dag Arne Osvik's bitsliced implementation), for VeraCrypt's
Serpent volumes and the cascades that include it (AES-Twofish-Serpent, Serpent-AES,
Serpent-Twofish-AES, Twofish-Serpent). Driven through `serpent/serpent_adapter.c` and
`serpent/xts_generic.c` by `disk-engine/src/main/cpp/vc_cascade.cpp`.

- **Pinned upstream:** `adc218676eef25575469234709c2d87185ca223a`, the `v6.12` release
  tag, pinned 2026-10-18.
- **What was taken:** `crypto/serpent_generic.c` alone, byte for byte apart from the
  patches below. Not `include/crypto/serpent.h`, which is GPL-2.0-only; the few names
  the .c needs from it and from other kernel headers are supplied by new code,
  `serpent/serpent_kernel_shim.h`.
- **Why vendored rather than a dependency:** no Android package of a C Serpent exists to
  depend on. **Why this one:** it replaces the 1998 NIST reference implementation, which
  moved single bits through the permutations and S-boxes and ran at 0.94 MB/s on an
  x86-64 host and about 0.08 MB/s on a phone (a 2.2 GB write ~7.5 h); this runs at
  132 MB/s on the same host. cryptsetup opens VeraCrypt Serpent volumes with this same
  code, so the byte order is known to be VeraCrypt's; `VeraCryptCascadeTest` checks it
  against volumes VeraCrypt made, every cascade. VeraCrypt's own `SerpentFast.c` was not
  used: its licence terms are VeraCrypt's, and this file's are plainly
  GPL-2.0-or-later.
- **Licence:** GPL-2.0-or-later (SPDX header), compatible with this project's
  GPL-3.0-or-later; see the table in `README.md`.

## Patches

| Area | Patch | Commit |
|---|---|---|
| S1 | The kernel `#include`s are kept under `#ifdef __KERNEL__`; otherwise `serpent_kernel_shim.h` (u8/u32, `__le32`/`le32_to_cpu`, `rol32`/`ror32`, unaligned little-endian helpers, `noinline`, an empty `EXPORT_SYMBOL_GPL`, `struct serpent_ctx`, the three prototypes). | this branch |
| S2 | The kernel crypto-API glue (`serpent_setkey`, the `crypto_tfm` wrappers, `srp_alg`, module init/exit and metadata) is wrapped in `#ifdef __KERNEL__`, so a future upstream diff stays readable. | this branch |

---

# `disk-engine/src/main/cpp/libtomcrypt/`

LibTomCrypt's Twofish, for VeraCrypt's Twofish volumes and the cascades that include
it (AES-Twofish, AES-Twofish-Serpent, Serpent-Twofish-AES, Twofish-Serpent). Driven by
`disk-engine/src/main/cpp/vc_cascade.cpp`.

- **Pinned upstream:** `7e7eb695d581782f04b24dc444cbfde86af59853`, the `v1.18.2`
  release tag, pinned 2026-10-10.
- **What was taken:** `src/ciphers/twofish/twofish.c` and `twofish_tab.c`, the four
  helpers it calls (`src/misc/burn_stack.c`, `zeromem.c`, `compare_testvector.c`,
  `src/misc/crypt/crypt_argchk.c`), every header in `src/headers/`, and `LICENSE`,
  byte for byte. Nothing else of the library. It is built with `LTC_NOTHING
  LTC_TWOFISH LTC_TWOFISH_TABLES LTC_NO_TEST` (`disk-engine/src/main/cpp/CMakeLists.txt`), so
  the headers declare Twofish alone; those definitions are PUBLIC because they set the
  size of `symmetric_key`, which `vc_cascade.cpp` allocates.
- **Why vendored rather than a dependency:** no Android package of a C Twofish exists to
  depend on. **Why not VeraCrypt's own `Twofish.c`:** it is Brian Gladman's code
  "adapted for TrueCrypt", and the TrueCrypt licence covering those adaptations is not
  GPL-compatible. LibTomCrypt's is an independent implementation under a public-domain
  dedication. That it matches VeraCrypt's is checked against volumes VeraCrypt made
  (`VeraCryptCascadeTest`), not assumed.
- **Licence:** public domain or WTFPL, at the user's option (`LICENSE`); see the table
  in `README.md`.

## Patches

| Area | Patch | Commit |
|---|---|---|
| — | none | — |

---

# `disk-engine/src/main/cpp/zstd/`

zstd's own decoder, for restic repositories: format 2 compresses index files, snapshots and
blobs. Called from `zstd/ZstdNative.cpp` (not from upstream) through `ZstdNative.kt`.

- **Pinned upstream:** `f8745da6ff1ad1e7bab384bd1f9d742439278e99`, the `v1.5.7` release
  tag, pinned 2026-11-01.
- **What was taken:** `lib/zstd.h`, `lib/zstd_errors.h`, `LICENSE`; from `lib/common/`
  everything but `pool.*` and `threading.*`; from `lib/decompress/` everything but
  `huf_decompress_amd64.S`. Byte for byte. Left out: the compressor, the dictionary builder
  and the legacy decoders. The app writes repositories uncompressed, which format 2 allows.
  Built with `ZSTD_DISABLE_ASM=1` and `ZSTD_LEGACY_SUPPORT=0`.
- **Why vendored rather than a dependency:** `io.airlift:aircompressor:0.27`, pure Java, came
  first and passed on the host, but reads `sun.misc.Unsafe.ARRAY_BYTE_BASE_OFFSET`, which
  Android does not have. The first compressed file crashed the app with `NoSuchFieldError`,
  and the `backup_mount` E2E case is what found it. `com.github.luben:zstd-jni` would ship
  prebuilt binaries, which F-Droid's from-source build cannot take. Compiled into
  `veracrypt-native`, the same decoder runs in the host tests.
- **Licence:** BSD-3-Clause or GPL-2.0-only, at the user's option; this project takes
  BSD-3-Clause. See the table in `README.md`.

## Patches

| Area | Patch | Commit |
|---|---|---|
| — | none | — |

---

# `disk-engine/src/main/cpp/argon2/`

The Password Hashing Competition's reference Argon2, for VeraCrypt's Argon2id header
key derivation (VeraCrypt 1.26.24 and later). Called from
`disk-engine/src/main/cpp/VeraCryptNative.cpp`.

- **Pinned upstream:** `f57e61e19229e23c4445b85494dbf7c07de721cb`, the head of
  `master` (2021-06-25, after the `20190702` release), pinned 2026-10-10.
- **What was taken:** `include/argon2.h`; from `src/`, `argon2.c`, `core.c`/`.h`,
  `encoding.c`/`.h`, `ref.c`, `thread.c`/`.h`, and `blake2/` `blake2.h`,
  `blake2-impl.h`, `blake2b.c`, `blamka-round-ref.h`; and `LICENSE`. Byte for byte.
  Left out: `opt.c` and `blamka-round-opt.h` (x86 SSE, does not build for ARM), the
  command-line tool, benchmarks, test vectors and build files. Built with threads:
  VeraCrypt derives with one lane, but cryptsetup gives a LUKS2 key slot four.
  `ARGON2_NO_THREADS` was set until 0.5.0 moved LUKS2 here, and made those unlocks over
  twice as slow; `Argon2LanesTest` guards it.
- **Why vendored rather than a dependency:** the Android binding the app used for
  LUKS2 (argon2kt) cannot load on the host JVM, so nothing that used it could be
  tested against real volumes there. Compiled into `veracrypt-native`, the same code
  runs in the host tests, which open volumes VeraCrypt itself made with Argon2. It also
  keeps the derived key in native memory, as the PBKDF2 path does. LUKS2 moved to it in
  0.5.0 (`4282eb2`), and the unused argon2kt dependency was removed in 0.5.4.
- **Licence:** CC0-1.0 or Apache-2.0, at the user's option (`LICENSE`); see the table in
  `README.md`.

## Patches

| Area | Patch | Commit |
|---|---|---|
| arm64 fill code | `src/opt_neon.c` and `src/blake2/blamka-round-neon.h` are a local NEON port of upstream's `opt.c` and its SSSE3 `blamka-round-opt.h` (pinned commit), built instead of `ref.c` for `arm64-v8a` only. Every other ABI, and the host tests, keep `ref.c`. Checked on a Redmi 4: the RFC 9106 Argon2id vector, and byte-identical 192-byte keys from `ref.c` and the port at VeraCrypt PIM 1 and default and a 4-lane LUKS2-like case; about 1.3x faster at each. Upstream files are unchanged. | (this branch) |

---

# `disk-engine/src/main/cpp/ntfs-3g/`

The library half of [tuxera/ntfs-3g](https://github.com/tuxera/ntfs-3g): NTFS read
and write, used by `disk-engine/src/main/cpp/ntfs/NtfsNative.cpp`.

- **Pinned upstream:** `7f0f841fc52cf719106c5c93bafe465004e36816`, tagged
  `2026.9.28` (upstream's version number), pinned 2026-10-01.
- **What was taken:** `libntfs-3g/*.c` and `include/ntfs-3g/*.h`, byte for byte, plus
  `COPYING`, `COPYING.LIB`, `AUTHORS`, `CREDITS` and `README`. From `ntfsprogs/`, added
  2026-10-31 at the same pin for Format and Encrypt: `mkntfs.c` and what it links
  against, `sd.c`/`sd.h`, `attrdef.c`/`attrdef.h`, `boot.c`/`boot.h`, `utils.c`/`utils.h`
  (patched as below; built with `OTG_MKNTFS_LIBRARY`, so `mkntfs` is a function and has no
  `main`). Left out: the FUSE driver (`src/`), `libfuse-lite/`, the other ntfsprogs, the
  build system, and two library
  files, `unix_io.c` (device I/O on a path, which Android apps cannot open; the app
  supplies `ntfs_device_operations` instead) and `win32_io.c`.
- **Why vendored rather than a dependency:** there is no Android build of libntfs-3g
  to depend on: upstream ships autotools sources only, and its `configure` cannot run
  against the NDK. It is compiled by `disk-engine/src/main/cpp/CMakeLists.txt` against the
  hand-written `disk-engine/src/main/cpp/ntfs/config.h`. Why ntfs-3g at all rather than a
  driver written here: NTFS writes (index B+trees, `$Bitmap`, `$MFT` allocation,
  update-sequence fixups, attribute lists) are where a filesystem driver destroys
  volumes, and ntfs-3g's write path has had fifteen years of use on Linux. The ext4
  driver written in this project is the counter-example: it passed every content hash
  while invalidating every checksum on a drive.
- **Licence:** GPL-2.0-or-later, per-file headers (see the table in `README.md`).
  `realpath.c`/`realpath.h` carry no header and fall under the package `COPYING`
  (GPL-2.0). `COPYING.LIB` ships upstream but no vendored file is under it.
- **Portability without patches:** bionic does not declare `ffs()` outside
  `<strings.h>` and lacks the `S_IEXEC`/`S_IWRITE` aliases. Both are supplied in
  `ntfs/config.h`, which is not a vendored file, so the tree stays identical to
  upstream and a pull is a plain copy.

## Patches

| Area | Patch | Commit |
|---|---|---|
| N1 `ntfsprogs/mkntfs.c` | Built as a library (`OTG_MKNTFS_LIBRARY`): the `NO_NTFS_DEVICE_DEFAULT_IO_OPS` `#error` is skipped, `main()` is compiled out, and `otg_mkntfs()` takes the device operations (NtfsNative.cpp's, which read and write through Kotlin) and the options `mkntfs -F -Q -s -p -H 255 -S 63 [-L] [-c]` would set. `mkntfs_open_partition` allocates the device with those ops instead of `ntfs_device_default_io_ops` on a path. | this commit |
| N2 `ntfsprogs/mkntfs.c` | `mkntfs_cleanup` frees the cluster-allocation list but left `g_allocation` pointing at it (and leaked `g_upcaseinfo`); as a program that never mattered, but a second format in the same app process walked the freed list. Both are now reset. | this commit |
| N3 `ntfsprogs/mkntfs.c`, `ntfs/NtfsNative.cpp` | Bad clusters given by the caller, for Format inside BitLocker, whose metadata lies inside the volume and refuses writes. `otg_mkntfs()` takes byte ranges; `otg_reserve_bad()` allocates them as cluster runs before anything else is placed, so the scattered allocations go around them; `otg_skip_bad()` moves `$MFT`, its bitmap, `$MFTMirr` and `$LogFile` past them (NTFS records where each one is, so none has to sit at mkntfs's usual cluster); `$BadClus:$Bad` maps them onto themselves between sparse runs, as chkdsk lists bad clusters, and is not written. Upstream collects bad clusters only from a full format's write errors and never marks them (`TODO: Mark bad blocks as such`). Also: `bitmap_allocate()` for `$MFT` was unchecked, and `mkntfs_cleanup` left `g_mft_lcn` set, which the next format in the same process took as the user's choice of `$MFT` cluster (at the first format's cluster size); it and `g_num_bad_blocks` are now reset. Tested by `BitLockerFormatTest`. | this commit |

---

# `disk-engine/src/main/cpp/libfshfs/`

[libyal/libfshfs](https://github.com/libyal/libfshfs): read-only HFS+ (Mac OS Extended) and
HFSX, used by `disk-engine/src/main/cpp/hfs/HfsNative.cpp`. The owner approved it on 2026-11-26.

- **Pinned upstream:** `ccf175d11a61b32fd3972b090ce7074cbff7f044` (2026-09-22), the commit
  behind release `20260922`; pinned 2026-11-26.
- **What was taken:** the `.c` and `.h` files of `libfshfs/`, `common/` and `include/`, plus
  `COPYING`, `COPYING.LESSER` and `AUTHORS`, from the release tarball
  `libfshfs-experimental-20260922.tar.gz` (SHA-256
  `44e2b92fb9f6e54074615eabeb6908473eb20f00cfd05ca638802ad794c6a067`). Every source file is
  byte-identical to the tarball and to the pinned commit (checked with `cmp`, file by file).
  **Not taken:** its 16 libyal libraries. Those in the tarball (libbfio, libcdata, libcerror,
  libcfile, libclocale, libcnotify, libcpath, libcsplit, libfcache, libfdata, libfdatetime,
  libfguid, libfmos, libhmac, libuna) are byte-identical to the copies vendored with libfsapfs
  (checked with `diff -rq`), so libfshfs is compiled against those and they are compiled once.
  libcthreads, which libfshfs also lists, is used only with multi-threading support, off here as
  for libfsapfs (`HfsFileSystem` serialises every call). Left out as well: the tools, Python
  bindings, tests, documentation and build system.
- **Generated headers.** `./configure` from the release tarball, run with the NDK r26 clang for
  aarch64, armv7a, x86_64 and i686 with the same options as libfsapfs (`--disable-shared
  --enable-static --without-libfuse --without-zlib --without-openssl --disable-nls
  --disable-python --enable-multi-threading-support=no`), produced seven headers; the four
  `config.h` outputs differed only in `SIZEOF_LONG`, `SIZEOF_SIZE_T` and `_FILE_OFFSET_BITS`,
  so the checked-in `common/config.h` is the aarch64 output with those three made conditional
  on `__LP64__`, as libfsapfs's is. The other generated headers were identical across the four.
- **Why vendored rather than a dependency:** there is no Android build of libfshfs to depend on,
  as for libfsapfs. Why libfshfs: it is the maintained open-source HFS+ reader in plain C that
  handles HFS+'s compressed files (decmpfs, through libfmos), and it shares libfsapfs's
  libraries, so adding it costs its own sources only.
- **Licence:** LGPL-3.0-or-later (every vendored file's header, and `COPYING.LESSER`); see
  `README.md`.
- **Checked:** `HfsRealImageTest` mounts the HFS+ partition of a disk image the owner's Mac made
  with hdiutil (`CMHFS`) and reads all 9 files with the SHA-256 the Mac took of them.

## Patches

| Area | Patch | Commit |
|---|---|---|

---

# `disk-engine/src/main/cpp/libfsapfs/`

[libyal/libfsapfs](https://github.com/libyal/libfsapfs): read-only APFS, plain and
natively encrypted, used by `disk-engine/src/main/cpp/apfs/ApfsNative.cpp`.

- **Pinned upstream:** `f63c83b462275214fc5e4b0919540d892f50b467` (2026-09-23), the
  commit behind release `20260921` (upstream's version number); pinned 2026-10-02.
  libfsapfs pulls its libyal dependencies in with `synclibs.sh`, each at the latest tag
  of its own repository (`https://github.com/libyal/<name>`). Those were:

  | Library | Tag | Commit |
  |---|---|---|
  | `libbfio` | 20260623 | `9603beb63808f194447cf7529f2e8f558f99b7ae` |
  | `libcaes` | 20260905 | `2d670a685f2565ee4a71f3385ca6dd155d06d674` |
  | `libcdata` | 20260703 | `d8bd16d44110182060c8988e7338b5ee29554d8f` |
  | `libcerror` | 20260703 | `3c27e720a6cfe2a07b2c40a36971249c3479f6de` |
  | `libcfile` | 20260704 | `e2274ecced9f233d4a388d1a8d1666036b1d8cbd` |
  | `libclocale` | 20260703 | `dbcc7ab34e6be8f5ad09d7e12e66999c7e9e0513` |
  | `libcnotify` | 20260703 | `4068933706632dbf5fd77c02300c8c851acee646` |
  | `libcpath` | 20260703 | `6003e68102f4c1b238646b4a1501f287e0891dce` |
  | `libcsplit` | 20260703 | `1d91226e21ef3300f89b61fd1c6f6d6fb96e6071` |
  | `libfcache` | 20260520 | `90c637e9ce24b51cdec84f71ec5d2df18486dc28` |
  | `libfdata` | 20260521 | `ac8fc28ad0c9ca7054906e8dfbf0576787bdb130` |
  | `libfdatetime` | 20260521 | `13ef0ac2c66e27349efdec8301d168edefbdfc28` |
  | `libfguid` | 20260521 | `c8f80bf1880ee04052324c58686a00ce1bd591d2` |
  | `libfmos` | 20260520 | `ebbd2e73854ed75ec75f5c86f391bffa8908b825` |
  | `libhmac` | 20260522 | `056f50f329b8e86657b393f90b14030da40216cc` |
  | `libuna` | 20260602 | `ce9d128085a2637a2a2a568b5b8a8f9ad95a9687` |

- **What was taken:** the `.c` and `.h` files of `libfsapfs/`, `common/`, `include/`
  and the 16 libraries above, plus `COPYING`, `COPYING.LESSER` and `AUTHORS`. They are
  byte-identical to the release tarball `libfsapfs-experimental-20260921.tar.gz`
  (SHA-256 `e3466ff83f0cf79ce830070de506eb5661bd6ba254e146383da3cf1279d95b5a`) and to
  the pinned commits, which was checked with `diff -r` before vendoring. Left out: the
  tools (`fsapfstools/`), the Python bindings, tests, documentation, the build system,
  and `libcthreads`, which is only used with libyal's multi-threading support (off
  here; `ApfsFileSystem` serialises every call).
- **Generated headers.** Seven files are produced by `./configure` from `.h.in`
  templates: `common/config.h`, `common/types.h`, `include/libfsapfs.h`,
  `include/libfsapfs/{definitions,features,types}.h` and
  `libfsapfs/libfsapfs_definitions.h`. They were generated by the release tarball's
  `configure` run against the NDK r26 clang for all four Android ABIs, with
  `--disable-shared --enable-static --without-libfuse --without-zlib --without-openssl
  --disable-nls --disable-python --enable-multi-threading-support=no`. The four
  `config.h` outputs differed only in `SIZEOF_LONG`, `SIZEOF_SIZE_T` and
  `_FILE_OFFSET_BITS`, so the checked-in one is the aarch64 output with those three
  made conditional on `__LP64__`. No zlib: libfsapfs has its own deflate; no OpenSSL:
  libcaes and libhmac have their own AES and SHA.
- **Why vendored rather than a dependency:** there is no Android build of libfsapfs to
  depend on. Upstream ships autotools sources, and the previous attempt (PR #20)
  linked prebuilt `.a` files that were not in the repository, so CI could not build
  it. Why libfsapfs rather than a reader written here: it is the only maintained
  open-source APFS reader that decrypts natively encrypted volumes and is plain C,
  and APFS has no public on-disk specification beyond Apple's reference, which leaves
  out what macOS writes (see the keybag layout in `docs/TEST_DATA.md` §6b).
- **Licence:** LGPL-3.0-or-later (every vendored file's header, and `COPYING.LESSER`).
  It is why the project moved from GPL-2.0-or-later to GPL-3.0-or-later: LGPL-3.0 code
  cannot be combined into a binary distributed under GPL-2.0. See `README.md`.

## Patches

| Area | Patch | Commit |
|---|---|---|
| `libfsapfs_volume.c`, `libfsapfs_volume_superblock.[ch]` | V-APFS1: `libfsapfs_volume_get_size` is an unimplemented stub that always fails; it now returns the volume's allocated blocks × block size, parsed from the superblock | the commit after `d7d3fe4` (APFS read support) |

---

# `disk-engine/src/test/resources/bitlk/bitlk-images.tar.xz`

BitLocker volumes made on Windows, from cryptsetup's `tests/` directory: the
known-answer set `BitLockerCompatTest` decrypts and compares against.

- **Pinned upstream:** cryptsetup `ca4cc7a44e5794d8ad412f6d4f8463a81fe16d4a`
  (2026-09-22); archive SHA-256
  `68bf5669f777668112d497234ebe2166b5feaf0e33b206b095b917f82937bd30`.
- **Why vendored:** BitLocker volumes can only be created by Windows. These are the
  only independent ones available, and each comes with cryptsetup's SHA-256 of the
  whole decrypted volume, so they test the app's decryption byte for byte. Test
  data only; not in the APK. Their unused ciphertext is zeroed upstream to keep the
  archive small, so the NTFS inside mostly decrypts to noise: they cannot carry
  filesystem tests, which use volumes built by `scripts/make_bitlocker_image.py`
  instead.
- **Licence:** GPL-2.0-or-later (cryptsetup's default per its `README.licensing`).
  See `disk-engine/src/test/resources/bitlk/PROVENANCE.md`.

## Patches

| Area | Patch | Commit |
|---|---|---|
| — | none | — |

---

# `disk-engine/src/main/cpp/exfat/`

libexfat ([relan/exfat](https://github.com/relan/exfat)), with the device I/O in
`io.c` replaced by JNI calls into `ExFatNative.pread`/`pwrite`. Its upstream pin
pre-dates this registry (see the note under the index).

## Patches

| Area | Patch | Commit |
|---|---|---|
| `io.c` | E1: `exfat_pread`/`exfat_pwrite` check `NewByteArray` and the Kotlin callback for a pending exception, and return -1 instead of making the next JNI call with it pending, which aborts the app (seen on the emulator: an `OutOfMemoryError` during a benchmark write became SIGABRT in `SetByteArrayRegion`) | the commit adding this row |
| `io.c` | E2: `exfat_generic_pwrite` writes each run of consecutive clusters (up to 1 MiB) in one `exfat_pwrite` instead of one per cluster. Each call is a JNI upcall and a device command, so at 4 KiB clusters a 1 MiB write was 256 commands; `ExFatWriteRunsTest` counts 1.0 per MiB after. exFAT wrote at 0.7–1.8 MB/s on every matrix partition against FAT32's 6–8; 8.95 on D1EXFAT after (OnePlus, `BENCHMARK_RUNS.md` 2026-10-16) | the commit adding this row |
| `log.c`, `exfat.h`, `ExFatNative.cpp` | E3: `exfat_error` and `exfat_warn` also keep their message (first 2 KiB, later ones counted) for `exfat_take_messages()`, which `ExFatNative.takeMessages()` hands to the app's log: every warning at mount, errors only while in use (libexfat warns about reference counts on routine closes), at most 20 lines per mounted volume. They went to logcat only, so issue #98's refused read-write mount reached the user as "Failed to mount exFAT: null". `ExFatMessagesTest` | the commit adding this row |
| `ExFatNative.cpp` | E4: the JNI `flush` returns the error of `exfat_flush_nodes()` or `exfat_flush()` instead of dropping both and returning `exfat_fsync()`, a no-op that always says 0; `ExFatFile.flush()` and `close()` throw it. Both calls still run, and libexfat keeps a node or bitmap that failed dirty, so the next flush retries it. Review finding 6 (2026-11-09); `ExFatFlushErrorTest` fails writes after a file's data is down: the old code flushed "successfully", now it throws and a retry once writes work again leaves fsck.exfat clean | the commit adding this row |

---

# `libaums/`

Vendored fork of [magnusja/libaums](https://github.com/magnusja/libaums).

- **Pinned upstream:** `57fa482`, brought in by `b03705d`.
- **Why vendored:** local patches are required for correctness on real hardware:
  six of them are below, and several are defects upstream has not fixed. The FAT32
  layer also needed changes specific to reading a VeraCrypt volume through a
  userspace block device rather than a kernel-mounted one.
- **Licence:** Apache-2.0 (per-file headers; see the table in `README.md`).

## Patches

| Area | Patch | Commit |
|---|---|---|
| `ScsiBlockDevice` | Clamp oversized REQUEST SENSE response | `69fc0c1` (absorbed upstream) |
| `ByteBlockDevice` | V1: read-modify-write the trailing sector | `f58d556` |
| `FatFile`, `ClusterChain` | V2: sync `entry.startCluster` with the chain | `f58d556` |
| `FatFile` | V3: bound reads to the file length | see below |
| `FatFile` | V4: only flush on close if the handle changed something | see below |
| `ByteBlockDevice` | V5: no `array()`, so direct buffers work | see below |
| `ClusterChain` | V6: coalesce consecutive clusters on read | see below |
| `FatDirectory` | V7: refuse an implausible directory size instead of OOM | see below |
| `FAT` | V8: stop a corrupt chain instead of following it out of the FAT | see below |
| `FAT` | V9: write every FAT copy, clamped to the FAT's own length | see below |
| `ScsiBlockDevice` | V10: retry a medium-changed unit attention during init | see below |
| `ScsiBlockDevice` | V11: restart every retry from the caller's buffer window | see below |
| `ScsiBlockDevice` | V12: Reset Recovery before retrying a failed transfer | see below |
| `usb.c`, `ScsiBlockDevice` | V13: native clear-halt and reset resolve; a missing native cannot crash | see below |
| `FAT` | V14: allocation wraps at the last data cluster instead of running into the table's padding | see below |
| `FatDirectory` | V15: a move gives the entry a short name unique in its new directory, and a moved directory's `..` names its new parent | see below |
| `FatDirectory` | V16: a new file owns no cluster until it is written | see below |
| `FatDirectory` | V17: `listFiles` reads the weak handle cache once, so a GC cannot null it mid-listing. Superseded by V20, which removes that cache | see below |
| `Fat32BootSector` | V18: the 16-bit total-sectors field is used when set (volumes under 32 MiB) | see below |
| `FatDirectory`, `Fat32FileSystem` | V20: one live handle per directory entry, so a GC cannot leave two copies of a directory that overwrite each other's entries | see below |
| `ClusterChain` | V19: write runs of consecutive clusters up to 1 MiB, not four clusters | see below |
| `ByteBlockDevice` | V21: the trailing read-modify-write reads the last sector only. V1 read the whole span: a 1 MiB write ending mid-sector read 1 MiB first, 1 GB extra in a 2.2 GB FAT32 bigwrite with merged runs. `ByteBlockDeviceTailTest` counts the sectors read | the commit adding this row |
| `ScsiBlockDevice`, `AndroidUsbCommunication`, new `UsbDiagnostics` | V22: what libaums told only logcat reaches the app's log: one summary line per command that needed retries (each failure's message, Reset Recovery outcomes) and one per port reset (release, `USBDEVFS_RESET` and claim, with errno). User reports carry the app's log, never logcat, and #29, #71 and #88 were filed without the reason. No behaviour change | the commit adding this row |
| `ScsiBlockDevice`, new `ScsiBlock16` | V23: drives over 2 TiB: READ CAPACITY(16) when READ CAPACITY(10) answers 0xFFFFFFFF, and READ(16)/WRITE(16) for transfers reaching past block 0xFFFFFFFF. Upstream threw "Device requires SCSI READ CAPACITY(16)" at open, so such a drive did not open at all, and its `deviceOffset.toInt()` would have sent a transfer past 2^32 blocks to the start of the drive. Transfers below keep the 10-byte commands. `LargeDiskScsiTest` (issue #87's 5,860,532,224-sector disk) fails on the old code | the commit adding this row |
| `ScsiBlockDevice` | V26: READ CAPACITY(10) asked again, up to 3 times a second apart, before 0xFFFFFFFF is believed. Issue #87's 2 TB SSD (3,907,029,168 blocks) in a Realtek RTL9210 (0bda:9210) enclosure said 0xFFFFFFFF on first plug, then answered no READ CAPACITY(16) (6 attempts, the last Reset Recovery failed) until replugged, and on the replug gave its real size. A disk really over 2 TiB costs 3 s once at open. Both answers go to the app's log. Two `LargeDiskScsiTest` cases; the first sends READ CAPACITY(16) on the old code | the commit adding this row |
| `ScsiBlockDevice` | V25: a count of the Bulk-Only Mass Storage Resets sent, including those inside a retry that succeeded, so the app can tell that a reset happened. A reset can make a drive lose writes it had already acknowledged: on a OnePlus 7 (2026-10-30) a write failed at block 17,607,921, libaums reset the drive six times, and block 17,607,920 (written and confirmed by the command before) read back as zeros, because it shares a 4 KiB unit with the failed write's start. `LibaumsRawBlockDevice` keeps the last 1 MiB written and writes it again after any reset. `WriteReplayTest` fails on the code without the replay | the commit adding this row |
| `FatFile` | V27: a grow zeroes the bytes it exposes between the old end and the new data (old last cluster's slack, reallocated clusters), so deleted data cannot be read back through a write past the end. `Fat32GrowTest` | see below |
| `FatFile` | V28: a length or write past 0xFFFFFFFF bytes is refused with an IOException before anything is allocated, instead of the size wrapping modulo 4 GiB. `Fat32GrowTest` | see below |
| `FAT` | V29: `getChain` stops at a cluster the chain has already named, so a looping chain ends instead of growing until the process runs out of memory. `Fat32CorruptChainTest` | see below |
| `FAT`, `Fat32FileSystem` | V30: free space when FSInfo holds no usable free cluster count (0xFFFFFFFF, "unknown", or a count past the volume): counted from FAT[0] once, kept in step by `alloc` and `free`, never written back. Upstream showed -1 cluster (0 B free) or terabytes. `Fat32FreeSpaceTest`, all three fail on the old code | see below |
| `ScsiInquiryResponse`, `ScsiBlockDevice` | V31: the removable-medium bit is read correctly (upstream compared the signed byte with 0x80, so every unit read as fixed), and a removable unit that says its last block is 0xFFFFFFFF to both READ CAPACITY commands is taken as an empty card slot (`MediaNotInserted`). `LargeDiskScsiTest`, the empty-slot case fails on the old code | see below |
| new `uas/` (`UasDescriptors`, `UasIu`, `UasBlockDevice`, `UasCommunication`, `UasNative`), `src/c/uas.c`, `ScsiBlockDevice`, new `TransportGaveUp`, the SCSI commands | V32: USB Attached SCSI at SuperSpeed, with bulk streams through usbfs, used by the app when a single-unit drive that also offers UAS does not answer Bulk-Only (#304). `ScsiBlockDevice` throws `TransportGaveUp` (an `IOException`, same message) for a command that got no answer and can take a lower per-command attempt budget during init; INQUIRY, TEST UNIT READY, READ CAPACITY(10) and REQUEST SENSE have a `toString`. `UasTest` | see below |

## V32: a drive Android leaves in UAS mode did not open

Issue #304 (Retroid Pocket 6, Android 13, Kingston XS1000 1 TB SSD, 0951:1780). The open
failed with six "Could not read from device, result == -1" on the first INQUIRY, each
followed by a Reset Recovery that succeeded.

What was measured:
- The drive offers Bulk-Only on setting 0 and UAS on setting 1 of interface 0.
- On Linux it works over UAS, and over Bulk-Only after a fresh plug-in. Handed from
  `uas` to `usb-storage` without a replug, it answered no INQUIRY until `usb-storage`
  reset its port, and answered 15 ms after the reset.
- On the Retroid, `uas` is bound at plug-in (`protocol 62 alt 1`) and reads the whole
  drive. Test builds that reset the port and selected setting 0 with SET_INTERFACE did
  not help: `dmesg` shows `uas` binding again when the app releases the interface and
  during `USBDEVFS_RESET`, and talking UAS to the drive before the app claims it back.
  usbfs has no `pre_reset`/`post_reset` hooks (`drivers/usb/core/devio.c`), so the
  reset unbinds the app and `rebind_marked_interfaces` (`driver.c`) gives the interface
  to `uas`. Without root the app cannot stop that, so it cannot get the drive in
  Bulk-Only mode.

So the drive is used in UAS mode, the way Android left it.

- **Descriptors:** `UasDescriptors` reads the Pipe Usage descriptors (type 0x24) that
  name the command, status, data-in and data-out pipes, and the SuperSpeed companion
  descriptors that give each endpoint's stream count. Android's `UsbEndpoint` exposes
  neither.
- **Native:** `uas.c` allocates streams (`USBDEVFS_ALLOC_STREAMS`) on the status and data
  pipes, and runs each command as three URBs in the order Linux's `uas` driver uses:
  status, then data (both on the command's stream), then the Command IU. It reaps them
  with `poll()` and `USBDEVFS_REAPURBNDELAY` under a 5 s timeout, and discards them on
  timeout. URBs the kernel will not give back are leaked rather than freed, because the
  kernel writes into them when they are reaped.
- **SCSI:** `UasBlockDevice` sends the same commands as `ScsiBlockDevice`, reusing its
  classes (the CDB is the bytes after the CBW header). A CHECK CONDITION goes through
  `ScsiRequestSenseResponse`, so it throws the same `SenseException`s. Stalls are cleared
  and retried, timeouts and BUSY retried, and after 6 attempts it throws
  `TransportGaveUp` with Bulk-Only's message. Tags rotate over at most 16 streams.
- **When it is used:** before claiming a drive that lists a UAS setting, the opener asks
  usbfs which kernel driver has the interface (`USBDEVFS_GETDRIVER`, no root needed) and
  logs it. If it is `uas`, the drive is opened over UAS only, with 2 attempts per command
  during init, after waiting for `uas` to be done with it (`UasSettle`, below). Android's `uas` binds only when the host has
  streams and the kernel does not list the drive as having broken UAS (Linux's
  `unusual_uas.h` / `IGNORE_UAS`), so in that case the kernel has already vetted UAS for
  this drive on this phone. A drive that `uas` does not have keeps Bulk-Only first: 2
  attempts per command, then UAS on `TransportGaveUp`.
- **Why not Bulk-Only first in every case:** the first test build did that. Giving up on
  Bulk-Only releases the interface, `uas` binds again at once and starts its own commands,
  and the app's UAS claim then cut one of them off. The drive answered none of the app's
  UAS commands after that. Going to UAS first when `uas` has the drive means nothing is
  released in between.
- **When to claim (app, `UasSettle`):** UAS first was not enough. On the Retroid the open
  still failed after a plug-in with the app running, and after Android started the app for
  the plug-in. dmesg showed the app claiming 30 to 50 ms after `uas` bound, while `uas` had
  a command open: `uas_zap_pending 0 uas-tag 1 inflight: CMD` is `uas_disconnect` logging a
  command it sent and got no status for (`COMMAND_INFLIGHT`, set on submit, cleared by the
  status IU). The app's INQUIRY was then taken and never answered. At some plug-ins
  Android's UsbService also gets -71 reading the drive's strings, `uas`'s first command
  sticks, and the kernel waits 5 s for it (`uas_pre_reset: timed out`), resets the drive and
  binds `uas` again about 5.5 s after the plug-in. So, when `uas` has the drive, the opener
  polls `USBDEVFS_GETDRIVER` and claims no sooner than 7 s after a plug-in or 1.5 s after the
  app released a UAS drive itself, or 1 s after `uas` is seen binding again, whichever
  applies last; while `uas` is unbound it keeps waiting, for at most 5 s past the deadline.
  The Bulk-Only fallback after a UAS failure is gone for these drives: the interface is still
  on the UAS setting, and its claim, 7 ms after the UAS release, cut off `uas` a second time.
- **Diagnostics:** a UAS timeout says how each of the three URBs ended, so the log tells a
  drive that never took the Command IU from one that took it and never answered.

Not implemented: UAS below SuperSpeed, which has no streams and uses Read Ready and Write
Ready IUs instead; such a drive keeps the Bulk-Only error. Also not implemented: task
management (ABORT TASK, LOGICAL UNIT RESET) and more than one command at a time.

`UasTest` covers parsing the XS1000's descriptor layout and a drive below SuperSpeed, the
Command IU and Sense IU formats, and `UasBlockDevice` against a fake drive: init through
a unit attention, reads and writes, a read into an array slice, tag rotation, a retried
timeout and stall, BUSY, giving up, a medium error, a status for the wrong tag, and
descriptor-format sense.

## V31: an empty card-reader slot opened as a 2 TiB drive

Issue #259 (moto g 2025, Realtek 0bda:0306 "USB3.0-CRW", two LUNs): READ CAPACITY(10)
answered 0xFFFFFFFF four times, V23 then asked READ CAPACITY(16), which gave the same last
block, 0xFFFFFFFF, so the unit opened as 4,294,967,296 blocks and every read at block 0
failed. A drive really over 2 TiB answers READ CAPACITY(16) with a larger last block; one
that repeats 0xFFFFFFFF is a slot with nothing in it. A unit whose INQUIRY sets the RMB bit
and answers that way now throws `MediaNotInserted`, and the opener moves to the next slot
(`LunPicker`). A fixed disk of exactly 2^32 blocks still opens.

The check needed the RMB bit, and `ScsiInquiryResponse` never had it: it compared
`buffer.get().toInt()` (-128 for 0x80) with 0x80, so `isRemovableMedia` was always false.
Nothing else in the project reads it.

`LargeDiskScsiTest`: the removable 2^32-block unit throws `MediaNotInserted` (on the old
code it opened); a fixed 2^32-block disk and a removable 5,860,532,224-block disk still
open with their sizes.

## V30: a card Android formatted showed 0 B free

FSInfo's free cluster count is a hint. Microsoft's FAT specification makes 0xFFFFFFFF
mean "unknown, compute it", and a count larger than the volume's cluster count is to be
ignored the same way. Upstream used the field as it stood: read as a signed int, so
0xFFFFFFFF became -1 and `freeSpace` was minus one cluster. A scratch SD card formatted
by Android's vold (`sm partition disk:8,96 public`, OnePlus 7, 2026-11-20) has exactly
that, and the app showed it as "Used 29.1 GB, Free 0 B" straight after the format. The
backup space check, and since 0.5.4 the restore check, compare against that figure, so
both would have refused an empty card as full. The Files app treats a negative
`COLUMN_AVAILABLE_BYTES` as "not reported" and was unaffected.

`FAT.freeClusterCount()` returns the FSInfo count when it is between 0 and the number of
data clusters; otherwise it counts the FAT[0] entries 2 to the last data cluster whose
low 28 bits are zero, once, in 1 MiB reads, and then adjusts that count in `alloc` and
`free`. The count stays in memory. FSInfo keeps its "unknown", which is valid and which
`fsck.fat` accepts, because `queryRoots` reads free space outside the provider's
per-drive lock and a count that raced an allocation must not reach the disk. `alloc`,
`free` and the count are `@Synchronized` on the FAT for the same reason.

`Fat32FreeSpaceTest`: with the count set to 0xFFFFFFFF the old code gave -4,096 bytes,
with 0x7FFFFFFF 8,796,093,018,112 bytes, for a volume with 133,627,904 free; a 10-cluster
write and its delete move the counted figure by exactly 10 clusters, FSInfo still holds
0xFFFFFFFF afterwards, and `fsck.vfat -n` is clean.

On hardware (OnePlus 7, the same card, 2026-11-20): the card showed its true free space,
and a 64 MB backup, check and restore on it matched by SHA-256. On the laptop afterwards,
`fsck.fat` printed "Free cluster summary uninitialized (should be 947665)", which is
informational, and 947,665 is the figure the app counted. Its exit 1 came from the dirty
bit Android's own mount leaves (docs/BENCHMARK_RUNS.md, 2026-11-20).

## V29: a looping FAT chain exhausted memory

From the 2026-11-09 review (finding 12). V8 made `getChain` stop at a cluster outside
the table, but a cluster inside it was always followed, so a chain whose last entry
points back to its first (A -> B -> A), on damaged or hostile media, was walked forever.
Each step appended to the result list until the process ran out of memory, and with it
every other mounted drive and transfer. Now, once a chain passes 4,096 clusters,
`getChain` keeps a bitmap of the clusters it has visited and stops at the first repeat,
keeping the chain up to it, as V8 does, and not caching it. Short chains, nearly every
file, never build the bitmap, and a short loop gets caught once it passes 4,096 steps.
`Fat32CorruptChainTest.aLoopingChainEndsInsteadOfExhaustingMemory` makes a 64-cluster
file loop: the old code threw `OutOfMemoryError`, and now the file reads back intact.

## V27 and V28: growing a file exposed old data, and could pass 4 GiB

Both came from the security and data-integrity review of 2026-11-09 (findings 2 and 3).

**V27.** `FatFile.length` and `FatFile.write` grew the cluster chain and moved the size,
and wrote nothing into the bytes between the old end of the file and the new data. Those
bytes are whatever the drive held: the slack of the old last cluster and every cluster
the allocator handed out. On a VeraCrypt or LUKS volume that is the decrypted plaintext
of deleted files, and any app allowed to write one file could read it back by writing
past the end. `FatFile.read` (V3) stopped reads at the file's size, which did not help,
because these bytes were inside it. Now the grow zeroes them, a 1 MiB chunk at a time.
A write starts zeroing at the old end and stops at its own offset, so an append, which
starts at the old end, writes no extra bytes. `Fat32GrowTest` fills every free cluster
with a pattern first: on the old code a write 200,000 bytes past a 100-byte file read
back 199,900 non-zero bytes, and a grow inside the last cluster 2,990.

**V28.** A FAT32 directory entry stores the size in 32 bits, and `FatDirectoryEntry`
keeps the low 32 bits of whatever it is given. Nothing refused more, so copying a 5 GB
video allocated every cluster and recorded the size modulo 4 GiB. Now a length or write
past 0xFFFFFFFF throws an IOException before anything is allocated. The test's write
ending at 4 GiB + 1 byte was accepted on the old code, which recorded the size as 1.

## V19: `ClusterChain.write` stopped at four clusters

Upstream wrote at most four consecutive clusters per command, with the comment "Set
this value too high may cause problems". At the 4 KiB clusters of the matrix drives that
is 16 KiB, so a 1 MiB write was 64 commands plus the FAT updates: 69.1 per MiB in
`Fat32WriteRunsTest`, against 6.1 after.

The cap guarded against an oversized span reaching the USB stack as one request.
`LibaumsRawBlockDevice` now splits every write into 120 KiB transfers (halving them on a
device that refuses even that, issue #29), which is what V6 relied on to lift the same
cap for reads. So the cap is now 1 MiB, in bytes rather than clusters so it means the same
at any cluster size. A run still ends wherever the chain jumps, and the scan for the run
stops at the cap rather than walking a long contiguous chain on every call.

**History.** V19 was first written for #66 and dropped from it: on the OnePlus it measured
7.79 MB/s against 7.73–8.45 for upstream on earlier days. That build also had V1 reading
the whole span before a partial-sector tail, 1 GB extra per 2.2 GB, which V21 fixes. With
V21, and alternating builds on one drive in one session, V19 measured 7.80 and 7.66 MB/s
against upstream's 5.71 and 5.15 (`BENCHMARK_RUNS.md`, 2026-10-16 night).

## V20: a GC left two copies of a directory, and one wrote over the other

Every `FatDirectory` holds its entry list as read from disk and writes the whole list
back on each change. Two live objects for one directory therefore lose each other's
changes: whichever writes last wins, and the other's creates, moves and deletes are
gone from disk while their clusters stay allocated.

Upstream knew this. `Fat32FileSystem.fileCache` existed to stop it ("they can get
out of sync and only the one which is written latest will actually be persisted",
issue 215). But it was a `WeakHashMap<String, UsbFile>` keyed by path strings that nothing
else holds, so any garbage collection emptied it, even while the objects it pointed to were
still referenced. A file handle keeps its `parent` directory alive. After a GC, the next
lookup of that directory read a second copy.

On the OnePlus (D1FAT32, `BENCHMARK_RUNS.md` 2026-10-16), bigwrite's tree moved
`f71.bin` into one copy of `d2/e2`. A delete through an older handle then wrote the other
copy. After remount the file was missing, and fsck.fat reclaimed its 355 clusters.
The run's build read 1 GB it did not need to, which kept the collector busy. The bug itself
is in every release since the first commit.

Each `FatDirectory` now keeps an `IdentityHashMap` from its entry objects to weak
references to their handles. `listFiles`, `createFile` and `createDirectory` go through it,
and moves carry the handle to the destination's map. A weak reference only clears once
nothing holds the handle. A live handle holds its parent, which holds the map, and so on
up to the root, which the file system holds. So while any handle is live, every lookup
returns that same object. A new one is made only when no other exists, so there is no
copy to diverge from. `fileCache` is removed, and with it V17's code (V17 fixed how that
cache was read).

`Fat32HandleAliasTest` forces a real collection between taking a handle and looking
the directory up again. On the old code a move into the directory followed by a delete
through the older handle loses the moved file, and creates followed by a write through an
older file handle lose the created files. Both pass now, and `fsck.vfat -n` is clean.

## V15: moves left duplicate short names and a stale `..`

`FatDirectory.move` (files) and `FatDirectory.moveTo` (directories) took the entry out
of one directory and added it to another as it was. Two things in it belonged to the
old directory:

- **The 8.3 short name.** It is generated to be unique among its siblings, and
  libaums' generator gives many names the same one (`f32.bin` and `f33.bin` are both
  `F30000~0.BIN`). Moved next to a sibling holding that name, the directory had two
  entries with the same short name. fsck.fat reports "Duplicate directory entry" and
  renames one to `FSCK0000.000`; Windows' chkdsk does the same. Creating and renaming
  already generated against the directory's names, so only moves did this.
- **A moved directory's `..`.** It kept the old parent's cluster. fsck.fat reports
  "Invalid '..' entry in the second slot".

Found on hardware: the device-matrix run 7 (OnePlus 7) wrote the `bigwrite` tree,
which moves 20 files between directories, onto all four FAT32 partitions. Every file
read back correctly, on the phone after a remount and on the host against its
recipe, and fsck.fat failed all four on duplicate entries (four on D1FAT32, whose
full output was checked; the encrypted three report only the tail of fsck's output,
which shows two or three each). No other check could see it: contents were right,
the structure was not.

Fix: the destination generates a new short name if the entry's collides
(`adoptEntry`), and a moved directory's `..` is set to the new parent's start
cluster (0 for the root) and written. `Fat32MoveFsckTest` fails on the old code for
both, with the same fsck.fat messages as the drives.

## V18: a FAT32 volume under 32 MiB had no data area

The boot sector holds the volume's sector count in one of two fields. Below 65,536
sectors (32 MiB at 512 bytes) it is the 16-bit field at offset 19, and the 32-bit
field at offset 32 is zero. That is what `mkfs.vfat` writes, and the FAT
specification says to use whichever is non-zero. `Fat32BootSector` read only the
32-bit field, so on such a volume `totalNumberOfSectors` was 0.

Upstream used it only for `capacity`, which therefore read 0: wrong, but harmless.
V14 then made it load-bearing. The allocation bound derives the last data cluster
from it, so on a small volume the bound was nothing, and every allocation failed
with "FAT32 volume is full".

Found by the parallel E2E run on `96c7843`: `fat32_write`, a 10 MB volume, failed
both attempts. The app logged `FAT32 volume is full: 1 more cluster(s) needed`, and
the test saw `EBADF` on its write pipe. Every host test of V14 used 64 MiB images,
and the device-matrix partitions are 5.6 GB, so none of them reached this layout.
V14 was never in a tagged release.

Fix: use the 16-bit field when it is non-zero, otherwise the 32-bit one.
`Fat32AllocBoundsTest.aVolumeUnder32MibIsNotFullAndReportsItsSize` builds a 10 MB
FAT32 image and checks its layout. It fails on the old code with "FAT32 volume is
full: 196 more cluster(s) needed". On the new code the write succeeds, fsck.fat is
clean, the file reads back, and `capacity` is 10 MiB.

## V17: a GC mid-listing threw NullPointerException

`FatDirectory.listFiles` looked each entry up in `fs.fileCache` twice:
`fileCache[path] != null -> fileCache[path]!!`. The cache is a
`WeakHashMap<String, UsbFile>` keyed by the path string, which nothing else holds, so
any garbage collection can clear an entry. One landing between the two reads made the
second null, and `!!` threw. Every `search` lists its directory, so lookups failed
the same way.

It was intermittent and only on the phone, where heavy I/O keeps the collector busy:
device-matrix run 8 (OnePlus 7, D2BLFAT32) failed "dense opens" with a bare
`java.lang.NullPointerException` right after 2.1 GB of sequential reads. The benchmark
harness had guarded against a "null name" since it was written, without the cause
being known. The same lookups on the host, on a FAT32 image holding the same fixture
tree, did not fail.

Fix: read the cache once into a local. `Fat32ListGcRaceTest` reproduces it on the
host: a thread churning the heap while a 1000-entry directory is listed repeatedly.
The old code threw at `FatDirectory.kt:434` within 10 s. The new code listed 331,582
times in 15 s without failing. The harness now also logs the stack trace of every
failed section, which would have named this line the first time.

## V16: an empty file owned a cluster

`createFile` allocated one cluster for every new file. A file that was never written
was then 0 bytes with a one-cluster chain: fsck.fat reports "File size is 0 bytes,
cluster chain length is > 0 bytes" and a wrong free-cluster count, and the cluster
is lost until it does. Truncating to 0 already freed the whole chain (V2 writes start
cluster 0 back), so only creation did this.

Found alongside V15: the `bigwrite` tree's first file is created 0 bytes, and fsck.fat
flagged it on D1FAT32 (`renamed_f0.bin`) and D2BLFAT32 (`d4/e1/f0.bin`); whether the
other two had it is outside the part of fsck's output the verifier keeps.

Fix: a new file has start cluster 0. `FAT.getChain(0)` is the empty chain, and the
first write allocates and V2 records the start cluster. `Fat32MoveFsckTest` fails on
the old code; after the fix an empty file is fsck-clean, and the same file written to
10,000 bytes later reads back and stays clean.

## V14: allocation ran past the end of the data area

`FAT.alloc` searched for free clusters by counting upward from the FSInfo hint with
no upper bound and no wrap. A FAT32 table is sized in whole sectors, so it nearly
always has entries past the last data cluster (744 of them on the device-matrix
drives' 5600 MiB partitions), and they are zero, which reads as free. On a volume
whose hint sat near the end, `alloc` handed those out, then went on into whatever
followed the table, and the clusters were written past the end of the partition.

Found on hardware: the OnePlus 7 run on device-matrix D1FAT32 (nearly full) failed
`bigwrite` with "Write exceeds slice bounds", `SlicedBlockDevice` refusing a write
past the partition. On a stick with one unsliced partition nothing would refuse it.

Fix: `lastDataCluster` from the boot sector (data sectors / sectors per cluster + 1,
capped at the table's extent); the scan wraps from there to cluster 2, a hint past it
is ignored, and after one full pass `alloc` throws `IOException` (volume full) rather
than looping. `Fat32AllocBoundsTest` reproduces it: a 64 MiB image (128 padding
entries), the hint moved 8 clusters before the end, a 64-cluster file. Before the fix
the image grew by 29,184 bytes (57 clusters written past the end); after it, the image
keeps its size, `fsck.vfat -n` is clean, and the file reads back.

## V13: the native USB helpers never resolved

**What upstream does wrong.** `src/c/usb.c` names its JNI functions
`Java_me_jahnen_libaums_usb_AndroidUsbCommunication_*`, for a package
`me.jahnen.libaums.usb`. The class is `me.jahnen.libaums.core.usb.AndroidUsbCommunication`:
the `core` segment was added upstream without renaming the C side. `libusb-lib.so`
loads, but neither `clearHaltNative` nor `resetUsbDeviceNative` ever resolves, so
`clearFeatureHalt()` and `resetDevice()` throw `UnsatisfiedLinkError`.

**Why it mattered.** Upstream only reached `clearFeatureHalt()` from its pipe-error
and phase-error paths, so it lay dormant. V12 made Reset Recovery run after any
failed transfer, and a card reader's first command fails routinely (V10). OnePlus 7,
SD card in a Realtek reader, build `a25bdc0`: the app crashed on every plug-in:

```
UnsatisfiedLinkError: No implementation found for ... AndroidUsbCommunication.clearHaltNative(int, int)
  at AndroidUsbCommunication.clearFeatureHalt
  at ScsiBlockDevice.bulkOnlyMassStorageReset
  at ScsiBlockDevice.transferCommand
  at ScsiBlockDevice.init
```

V12 caught `Exception`; `UnsatisfiedLinkError` is an `Error`, so it went through.
On the Samsung the reset had failed one step earlier, with an ordinary
`IOException` from the control transfer, which is why V12's validation run did
not show it. V12 was pushed but never tagged; no release carried it.

**The patch.** The two C functions are renamed to the `core.usb` path: verified
in the built APK with `nm -D`. And V12's catch also takes `LinkageError`, so a
native method that fails to resolve can fail a reset but never the app.

`src/c/errno.c` has the same stale naming (`com_github_mjdev_libaums_ErrNo_*`)
and is **not** changed here: `ErrNo` is read on every failed transfer and has
never thrown on-device, reporting `errno 0 null` instead, which is not explained
yet. Left alone until it is.

**Test.** None on the host: the defect is JNI resolution on Android. Verified on
the device that crashed.

## V12: one failed transfer left the drive out of step for good

**What upstream does wrong.** `transferCommand` retries an `IOException` by
sending the command again, and nothing else. It only sends Reset Recovery
(`bulkOnlyMassStorageReset()`, the class reset plus clearing halt on both
endpoints) for a `PipeException` or a phase error. But a transfer that fails
part-way leaves the rest of its data and its CSW queued in the device. The retry
reads that stale CSW, gets `wrong csw tag!`, retries again the same way, and
reaches `MAX_RECOVERY_ATTEMPTS`. The next command then starts one status behind,
and so does every command after it. BOT 1.0 §5.3.4 requires Reset Recovery after
an invalid CSW.

**Why it mattered.** Found by V11's hardware validation. Samsung M30, VeraCrypt +
exFAT, `a192b12`, during `fixtures`:

```
08:16:23.179  Could not read from device, result == -1 errno 0 null, retrying...
08:16:23.286  wrong csw tag!, retrying...      (x5, then MAX_RECOVERY_ATTEMPTS)
08:16:23.865  wrong csw tag!, retrying...      (the next command: the same)
```

V11 had done its part (no `IllegalArgumentException`, nothing misplaced), but
the drive was unusable to the app from that point until replugged; the report
write that followed failed too. A single brief transfer error became the loss of
the drive.

**The patch.** The `IOException` branch sends Reset Recovery before the retry. A
reset that itself fails is logged and the retry proceeds, so the outcome is never
worse than before. The retried command is re-sent whole (V11), which is safe for
READ(10) and WRITE(10).

**Test.** `ScsiResetRecoveryTest`, against a fake that behaves like the device: a
failed command's leftover data and CSW stay queued until the class reset
(`0x21`/`0xFF`) arrives.

| Case | Upstream + V11 | V12 |
|---|---|---|
| read fails part-way | FAIL: `MAX_RECOVERY_ATTEMPTS Exceeded`, the Samsung's error | pass, exactly one reset |
| the command after a failure | FAIL: `MAX_RECOVERY_ATTEMPTS Exceeded` | pass |
| no fault | pass | pass, no reset |

The fake needs real `UsbInterface` / `UsbEndpoint` objects, since the reset reads
the interface id and clears both endpoints. Their constructors are hidden; the
test calls the package-private ones by reflection, which the mockable
`android.jar` allows.

## V11: a retried transfer read into, or wrote from, the wrong place

**What upstream does wrong.** `transferCommand` retries a failed command up to
`MAX_RECOVERY_ATTEMPTS` times, and `transferOneCommand` starts each attempt's data
phase at `inBuffer.position()`. But a transfer that fails part-way has already
moved the position: `JellyBeanMr2Communication` advances it by whatever a partial
`bulkTransfer` moved before a later call returns `-1`. The retry then takes the
advanced position as its start and sets `limit = position + transferLength`.

**Why it mattered.** Two outcomes, depending on the buffer's shape:

- **The limit overruns the capacity** and `ByteBuffer.limit()` throws
  `IllegalArgumentException`. That is not an `IOException`, so it escapes the retry
  loop: a hiccup the loop exists to absorb becomes a hard failure. Observed on a
  Samsung M30 (VeraCrypt + FAT32, `a03da36`): a read returned `-1`, the retry got
  `wrong csw tag!`, the next threw, and `fixtures` failed; the report write after
  it failed too.
- **The limit fits**, and the retry silently transfers from the wrong offset. This
  is the common case, not the exception: `LibaumsRawBlockDevice` passes each chunk
  as `ByteBuffer.wrap(array, offset, length)`, whose capacity is the whole array,
  so every chunk but the last has room. A read then lands shifted and returns
  wrong bytes; **a write sends bytes from partway into the buffer (including the
  next chunk's data) to the chunk's starting block.** No error is raised either
  way. The Samsung failure threw only because its partial read had got far
  enough; a shorter one would have been silent.

**The patch.** `transferCommand` records the buffer's position and limit once and
restores both before every attempt, including the retry after a successful
REQUEST SENSE. Re-sending a whole READ(10) or WRITE(10) is safe: both are
idempotent at the block level.

**Test.** `ScsiRetryPositionTest` drives the real `ScsiBlockDevice` against a fake
reader that delivers half of one data phase and then fails the transfer the way
`JellyBeanMr2Communication` does on `-1`: position already advanced, then an
`IOException`.

| Case | Upstream | V11 |
|---|---|---|
| read cut short, exact-size buffer | FAIL: `newLimit > capacity: (6144 > 4096)`, the Samsung's error | pass |
| read cut short, chunk of a larger array | FAIL: wrong bytes from offset 2048, no error | pass |
| write cut short, chunk of a larger array | FAIL: the device received the wrong bytes, no error | pass |
| no fault | pass | pass |

The write case's data must not repeat within the chunk. The first version used
`0xA5 xor i`, whose 256-byte period made the misplaced bytes identical to the
right ones, and it passed on upstream.

## V10: a USB card reader failed its first open

**What upstream does wrong.** `ScsiBlockDevice.init()` retries `InitRequired` and
`NotReadyTryAgain`, and `checkResponseForError` already maps two unit-attention
codes (reset occurred (0x29), and commands cleared (0x2F)) onto the retryable
`NotReadyTryAgain`. It does not map 0x28, *not ready to ready change, medium may
have changed*, which is what a card reader reports on the first command after a
card goes in. That surfaced as `UnitAttention` and `init()` let it out.

**Why it mattered.** Observed on a Huawei P20 Lite with an SD card in a Realtek
USB reader: `Could not open RawBlockDevice via libaums` with
`UnitAttention (ASC: 40, ASCQ: 0)` (40 decimal is 0x28) on every first plug-in,
twice in a row as the reader re-enumerated. SCSI reports a unit attention once
and then clears it, so tapping Scan USB Devices got through; the first open never
did. USB sticks have no removable medium and never raise it, which is why a fleet
of stick-based drives never showed it.

**The patch.** `init()` catches `UnitAttention` and retries it when, and only
when, the code is 0x28. It is deliberately **not** added to
`checkResponseForError`: that function serves every command, and mid-transfer a
changed medium means the card really was swapped: retrying there would carry on
reading a different card as though it were the same one. During init nothing has
been read yet, so a changed medium is the expected state.

**Test.** `CardReaderUnitAttentionTest` drives the real `ScsiBlockDevice` against a
fake bulk-only reader whose first TEST UNIT READY fails and whose REQUEST SENSE
then reports unit attention 0x28, once.

| Case | Upstream | V10 |
|---|---|---|
| medium-changed reported once | FAIL: `Unit attention (ASC: 40, ASCQ: 0)`, the device's own error | pass |
| medium-changed never clears | FAIL: throws on the first attempt | pass: gives up at `MAX_RECOVERY_ATTEMPTS` |
| unrelated unit attention (0x3F) | pass | pass: still thrown |

The third row passes on both by design: it fails if the retry is ever widened
past the one code a card insertion produces.

**Confirmed on hardware.** Same Huawei P20 Lite and Realtek reader, build
`f8b8042`, card unplugged and reinserted with no rescan:

```
06:38:22.921  W ScsiBlockDevice: Unit attention (ASC: 40, ASCQ: 0)
06:38:22.921  I ScsiBlockDevice: medium changed (unit attention 0x28) during init, retrying
06:38:23.027  I ScsiBlockDevice: Block size: 512
06:38:23.057  I VeraCryptUnlocker: Candidate 'Partition 1': VERACRYPT
```

The same condition that failed the open twice earlier that morning, retried once
and opened 106 ms later.

## V9: the second FAT was never written

**What upstream does wrong.** `FAT` computes `fatOffset[]` for every copy when
the volume is mirrored, and logs that it knows (`"fat is mirrored, fat count:
2"`) then writes only `fatOffset[0]`. Its own comment above the first write:
`// TODO we should write in in all FATs when they are mirrored!`

So FAT[1] stayed exactly as `mkfs` left it, and `fsck.fat` reported `FATs differ`
on every FAT32 volume this app had written to. On the re-prepared benchmark
drive, after one run and with the V8 fix in place, that was the *only* thing
`fsck.fat` found.

**The patch.** Every write in `FAT.kt` (seven sites across `alloc` and `free`)
goes through `writeFat`, which writes the FAT[0] buffer and then the same bytes
at each other copy's offset.

The mirror is **clamped to the FAT's own length**. Writes go in two-block
buffers, and a FAT with an odd sector count ends half-way through its last
buffer, which therefore overhangs into FAT[1]. Replaying the whole buffer at
FAT[1]'s offset writes its second half past FAT[1]'s end: onto cluster 2, the
root directory. The benchmark drive's FAT is 118,073 sectors, so this was a
live path, not a theoretical one.

**Ordering.** V9 was held back deliberately until V8 was confirmed on hardware.
While the free path could still zero entries it did not own, FAT[1] was the only
record of the truth: it is what allowed the FAT32 damage to be diagnosed at all.
Mirroring then would have written the damage into both copies.

**Test.** `Fat32MirrorTest`, verified against three builds:

| Build | Plain write | Write in the FAT's last, overhanging buffer |
|---|---|---|
| upstream, no mirror | FAIL: FATs differ | FAIL: FATs differ |
| mirror, unclamped | pass | **FAIL: root directory overwritten** |
| V9 | pass | pass |

The overhang test places its file with the FSInfo next-free hint, on an image
built with `mkfs.vfat -a` so the FAT keeps an odd sector count, and writes into a
subdirectory. An earlier version wrote into the root and passed on the
*unclamped* build: closing the file rewrites the root directory from memory,
straight over the damage. On a real drive the writes land in subdirectories and
nothing repairs it, so the test was rewritten until the unclamped build failed.

**Existing volumes** keep whatever divergence they already have: V9 mirrors new
writes, it does not copy history. Resync one with `fsck.fat -a` on the decrypted
device, but only after confirming FAT[0] is the correct copy (a baseline compare
showing only expected changes is enough). Doing it over a damaged FAT[0] copies
the damage into the only good copy.

## V8: a corrupt chain destroyed the rest of the volume

**What upstream does wrong.** `FAT.getChain` follows any cluster below
`FAT32_EOF_CLUSTER` (`0x0FFFFFF8`), testing only the upper end:

```kotlin
currentCluster = (buffer.getInt(offsetInBlock.toInt()) and 0x0FFFFFFF).toLong()
} while (currentCluster < FAT32_EOF_CLUSTER)
```

Cluster 0 is below that marker, so a single zero in the middle of a chain does
not end the walk. The loop appends 0, reads FAT entry 0 (the media descriptor,
`0x0FFFFFF0`), finds that below the marker too, and continues to cluster
268,435,440, whose byte offset is about 1.07 GB into a volume whose FAT is
57 MiB. From there it reads the **data area** as though it were FAT entries and
keeps walking. `free()` is then handed the whole fabricated chain and faithfully
writes zeros to every offset in it.

Upstream already refuses `startCluster == 0` in the same function (it knows 0
is not a cluster), but never applies the test mid-walk.

**Why it mattered.** Found by running `fsck.fat` on a benchmark drive after a
run that passed every on-device check: write verify on all three passes,
unaligned A and B, correctness A–G, and `fixtures` against host-computed hashes.
The drive had FAT entry 0 zeroed and roughly 514 MB of an unrelated file's chain
wiped: `/FILL/fill_0023.bin`, a fixture no part of the benchmark writes to.

It stayed invisible because the app reads the same FAT it had corrupted. Only a
byte-level comparison of the two FAT copies exposed it, and that comparison was
only possible because of a *second* upstream defect: libaums writes
`fatOffset[0]` and never mirrors, so FAT[1] still held the correct chains. That
defect is still open, deliberately: fixing it first would have copied the
corruption into the only intact record and made the drive unrecoverable.

**The patch.** Bound the cluster at both ends, against the FAT's own extent:

```kotlin
private fun isValidCluster(cluster: Long): Boolean =
    cluster >= 2 && cluster <= maxValidCluster   // fatSizeBytes / 4 - 1
```

applied in `getChain` (break, with a warning, and do not cache a chain cut short
by corruption) and again in `free` (skip the entry). The check is repeated at the
destructive site on purpose: guarding only the producer leaves any other caller
able to destroy the volume, and `free` is where the zeros are written.

A lower bound alone is not sufficient. Any value in `[2, 0x0FFFFFF7]` past the
end of the table computes an offset outside the FAT and lands in user data;
`0x0FFFFFF0` is itself such a value. The upper bound is what turns "writes zeros
into user data" into "leaks a cluster".

**Test.** `Fat32CorruptChainTest` builds a FAT32 image, creates a file, plants
one zeroed entry mid-chain, deletes the file, and asserts that FAT entry 0 and a
byte in the data area are untouched. It fails on the unpatched code with
`FAT entry 0 … expected:<-8> but was:<0>` (the media descriptor `0xF8` zeroed by
a delete), and passes on the patched code.

The assertions deliberately are not "is `fsck` happy". `fsck.fat` passed the
damaged drive by reading FAT[1], which libaums never writes and which was
therefore fine; a clean checker would not have caught this.

## V1 and V2: reproduced on hardware, then fixed

Both were **silent data corruption** with no crash and no error returned. Neither
was fixable from app code, because the defect is inside libaums' own write path.

Both were reproduced before fixing, on a Pixel 10 Pro XL (Android 17) against a
FAT32 VeraCrypt volume, using the benchmark's `unaligned` section. The pre-fix and
post-fix APKs were confirmed to differ by SHA-256 before each install: an earlier
attempt reported a false pass because the APK had not been rebuilt.

| | Pre-fix | Post-fix |
|---|---|---|
| V1 sector tail | FAIL: a 10-byte write zeroed 502 bytes | PASS |
| V2 truncate+rewrite | FAIL: read back freed content; entry claimed 178 MB for a 2 KiB file | PASS |

exFAT passes both either way: it goes through libexfat's own pread/pwrite, so these
defects are FAT32-only. That bounds the blast radius.

The wider `correct` section (neighbour-file integrity, unaligned offset *and* length,
100 odd-sized appends, recycled-cluster leakage) passes on both filesystems, with
identical SHA-256 across both devices.

### V1. `ByteBlockDevice.write` zero-fills the tail of the final sector

`libaums/src/main/java/me/jahnen/libaums/core/driver/ByteBlockDevice.kt`

A write whose length is not a multiple of `blockSize` allocates a rounded-up
buffer, copies only the source bytes into it, and writes the whole thing, so the
remainder of the last sector is overwritten with zeros instead of the data already
on disk.

```kotlin
if (src.remaining() % blockSize != 0) {
    val rounded = blockSize - src.remaining() % blockSize + src.remaining()
    buffer = ByteBuffer.allocate(rounded)     // zero-filled
    buffer.limit(rounded)
    // TODO: instead of just writing 0s at the end of the buffer do we need to read
    // what is currently on the disk and save that then?     <-- upstream's own TODO
    System.arraycopy(src.array(), src.position(), buffer.array(), 0, src.remaining())
    src.position(src.limit())
}
targetBlockDevice.write(devOffset, buffer)
```

The *leading* partial sector is handled correctly a few lines above: it does a
read, overlays, and writes back. Only the trailing sector is wrong, and upstream's
own TODO comment names the missing step.

**Impact.** Any modification with an unaligned tail destroys up to `blockSize - 1`
bytes past the end of the written range. For an in-place edit of an existing file
that is real user data loss, not merely a stale tail.

**Fix.** Read the tail sector before overlaying: the same read-modify-write the
leading-sector branch already performs.

**Why our block cache did not hide it.** `CachedBlockDevice` sits *below* this, so
it faithfully writes whatever zero-padded buffer it is handed.

### V2. `entry.startCluster` is never synchronised with the cluster chain

`libaums/src/main/java/me/jahnen/libaums/core/fs/fat32/FatFile.kt`,
`ClusterChain.kt`

`ClusterChain` replaces its whole `chain` array when growing or shrinking:

```kotlin
chain = if (newNumberOfClusters > oldNumberOfClusters)
    fat.alloc(chain, newNumberOfClusters - oldNumberOfClusters)
else
    fat.free(chain, oldNumberOfClusters - newNumberOfClusters)
```

so the chain's **first** cluster can change. Nothing propagates that back to
`entry.startCluster`, and `FatFile.flush()` writes the stale entry to disk via
`parent!!.write()`.

The damaging sequence is truncate-then-rewrite, which SAF performs routinely:
`VeraCryptDocumentProvider` sets `file.length = 0` for mode `"t"`:

1. `length = 0` frees every cluster; `chain` becomes empty.
2. A later write allocates a **new** start cluster.
3. `entry.startCluster` still names the original, now-freed cluster.
4. The directory entry is flushed pointing at freed space.

**Impact.** After remount the file reads as garbage, or cross-links into whatever
has since been allocated that cluster: corruption that spreads to *other* files.

**Fix.** Expose the chain's current first cluster from `ClusterChain` (the `chain`
array is `private`, so this needs a vendor-side accessor) and assign it to
`entry.startCluster` whenever the chain is allocated or freed, including setting
it to `0` when the file is truncated to zero length.

**Note on scope.** This cannot be worked around in app code: both `chain` and
`entry` are internal to libaums, and the flush happens inside `FatFile`.

## Not vendor issues

For completeness, the defects found in the same review that live in **our** code,
and so are not listed above: the exFAT `node.size` desynchronisation and the
swallowed native `-1` read error (`ExFatFile.kt`), and the globally serialised
`ProxyFileDescriptorThread` (`VeraCryptDocumentProvider.kt`).

## V3: `FatFile.read` leaked cluster slack

`FatFile.read` handed the caller's buffer straight to `ClusterChain.read`, which
fills whatever it is given, cluster by cluster, with no reference to `fileSize`.

On an encrypted volume this is information disclosure, not untidiness: the slack
holds the **decrypted plaintext** of whatever previously occupied the cluster.
Reading at or past EOF also indexed past the end of the `chain` array.

Reproduced on a Pixel 10 Pro XL, FAT32 VeraCrypt volume: fill 64 KiB with `0xDD`,
delete it, write a 100-byte file into the recycled clusters, then ask for 4096
bytes:

| | Pre-fix | Post-fix |
|---|---|---|
| Over-long read of a 100-byte file | 4096 bytes returned, 25 of them the freed `0xDD` marker | bounded to 100 bytes |
| Read 8 bytes past EOF | 512 bytes returned | clean no-op |

**Note on the fix itself.** The first version computed
`(length - offset).toInt()`, which overflows to negative at exactly 2 GiB, so every
read of a file that size or larger returned zero bytes. The correctness suite passed
all ten cases regardless, because its fixtures are 4–8 KiB; only the SAF section,
which reads `seq_2g.bin`, was large enough to notice. The `min` is now taken in
`Long` before narrowing.

## V4: every close rewrote the parent directory

`close()` called `flush()` unconditionally, and `flush()` calls `parent!!.write()`,
which serialises and rewrites the **entire** parent directory table. `read()` also
touched the access time, so purely reading a file dirtied the entry. Opening 100
files in a 1,000-entry directory rewrote that directory 100 times: write
amplification on a bus measured at single-digit MB/s, plus needless flash wear.

Measured with a device-write counter: a read-only open and close wrote **8 blocks
(32 KiB)** before the fix and **nothing** after.

Fixed with a `dirty` flag, the same pattern `ExFatFile` has used since `a492960`.

## V5: `array()` crashed on direct buffers

`ByteBlockDevice` called `src.array()` / `dest.array()` at four sites.
`ByteBuffer.allocateDirect` and NDK shared memory have no backing array, so
`array()` throws `UnsupportedOperationException`. Replaced with buffer-API copies,
which work for both kinds.

## V6: `ClusterChain.read` issued one command per cluster

`write()` already coalesced up to four consecutive clusters; `read()` read exactly
one at a time, unconditionally. A 512 KiB read at 4 KiB clusters became 128 separate
SCSI commands.

The signature was throughput that ignored the caller's buffer size: 4.53, 4.99 and
4.97 MB/s for 32, 128 and 512 KiB buffers, because each cluster was its own command
regardless. After coalescing it scales: 6.82, 15.23, 14.59 MB/s. That change of
*shape* is the evidence; the absolute figures are cross-session and not sound enough
on their own (see §5.7 for why that distinction is enforced here).

The cap is 32 clusters rather than `write()`'s 4. That lower cap existed because
oversized spans used to reach the USB stack directly, and some stacks reject them,
but `LibaumsRawBlockDevice` now splits anything larger into 120 KiB transfers, so the
original hazard is handled a layer below. 32 clusters is 128 KiB at 4 KiB clusters,
past the knee of the block layer's size/throughput curve.

## V7: a corrupt directory chain OOM'd the process

`FatDirectory` read a directory with `ByteBuffer.allocate(chain.length.toInt())`,
sized from the cluster chain and unbounded. A corrupt chain (circular, or one whose
length overflows an `Int`) reports an enormous size, and the allocation then throws
`OutOfMemoryError`, killing the process merely for opening the directory.

Not hypothetical: during this work a corrupt FAT32 entry reported 178 MB for a 2 KiB
file and OOM'd the app mid-test.

Now bounded at 32 MiB, which is far above anything legitimate (a directory of 10,000
long-name entries is about 1.2 MB), and refused with an `IOException` the caller can
report instead of a process death. Verified on both devices: 10,000-entry directories
still list normally.
