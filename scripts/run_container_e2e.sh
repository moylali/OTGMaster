#!/usr/bin/env bash
# Container Master's E2E suite (architecture proposal, Milestone 3). Drives the real app on one
# device or emulator: the system picker, the unlock form, Lock and Lock all, and reads through
# tools/saf-probe, an independent SAF client with its own picker grants, so every read crosses
# Container Master's provider as another app's would. Results go to a Markdown report.
#
#   scripts/run_container_e2e.sh -s <adb serial> [--only <case>]...
#
# Fixtures it makes itself (ZIP, ISO, AES Crypt) go in testdata-container/, not testdata/: OTG's
# runner takes every folder under testdata/ for a case of its own (cm_luks was "not run" on 9b3342e).
# Fixtures: testdata/ext4 and testdata/ntfs, VeraCrypt AES/SHA-512 volumes made by desktop
# VeraCrypt and filled without root (scripts/generate_noroot_testdata.sh, docs/TEST_DATA.md).
# They are pushed to the device's Download folder as cm-ext4.hc and cm-ntfs.hc.
set -uo pipefail
cd "$(dirname "$0")/.."
S=""; ONLY=()
while [ $# -gt 0 ]; do case $1 in -s) S=$2; shift ;; --only) ONLY+=("$2"); shift ;; *) echo "Unknown option: $1"; exit 1 ;; esac; shift; done
[ -n "$S" ] || { echo "usage: $0 -s <adb serial> [--only <case>]"; exit 1; }
source scripts/container_e2e_lib.sh

COMMIT=$(git describe --always --dirty --abbrev=7 --match 'container-v[0-9]*')
TS=$(date +%Y%m%d_%H%M%S)
REPORT="e2e_container_report_${COMMIT}_${TS}.md"
FLOWER=$(sha256sum testdata/flower.jpg | cut -d' ' -f1)
SPACES=$(printf 'Hello World\n' | sha256sum | cut -d' ' -f1)
EMPTY=$(printf '' | sha256sum | cut -d' ' -f1)
HELLO=$(printf 'Hello, World!\n' | sha256sum | cut -d' ' -f1)  # inside aescrypt.com's hello_world.txt

for t in ext4 ntfs; do
  [ -f testdata/$t/test.img ] || { bash scripts/generate_noroot_testdata.sh || { echo "fixture generation failed"; exit 1; }; }
done
# A ZIP made by Info-ZIP: the shared fixture files, and a 20 MiB entry, past the 16 MiB that is
# inflated whole, so its reads go through the streamed path.
if [ ! -f testdata-container/zip/test.zip ]; then
  t=$(mktemp -d); mkdir -p "$t/nested/very/deep/folder" testdata-container/zip
  cp testdata/flower.jpg "$t/"; printf 'Hello World\n' > "$t/file with spaces.txt"; : > "$t/nested/very/deep/folder/empty_file.txt"
  python3 -c 'import sys; open(sys.argv[1],"wb").write(bytes((i // 7) % 251 for i in range(20 << 20)))' "$t/big.bin"
  (cd "$t" && zip -q -r -6 "$OLDPWD/testdata-container/zip/test.zip" .) || { echo "ZIP fixture failed"; exit 1; }
  rm -rf "$t"
fi
# An ISO 9660 image with Joliet names: xorriso if installed, else pycdlib through uv.
if [ ! -f testdata-container/iso/test.iso ]; then
  t=$(mktemp -d); mkdir -p "$t/nested/very/deep/folder" testdata-container/iso
  cp testdata/flower.jpg "$t/"; printf 'Hello World\n' > "$t/file with spaces.txt"; : > "$t/nested/very/deep/folder/empty_file.txt"
  if command -v xorriso >/dev/null; then xorriso -as mkisofs -quiet -J -o testdata-container/iso/test.iso "$t" || exit 1
  else uv run --quiet --with pycdlib python - "$t" testdata-container/iso/test.iso <<'PY' || { echo "ISO fixture failed"; exit 1; }
import pycdlib, sys, os
src, out = sys.argv[1], sys.argv[2]
iso = pycdlib.PyCdlib(); iso.new(interchange_level=3, joliet=3)
for d in ['nested', 'nested/very', 'nested/very/deep', 'nested/very/deep/folder']:
    iso.add_directory('/' + d.upper(), joliet_path='/' + d)
for rel, short in [('flower.jpg', 'FLOWER.JPG'), ('file with spaces.txt', 'SPACES.TXT'), ('nested/very/deep/folder/empty_file.txt', 'NESTED/VERY/DEEP/FOLDER/EMPTY.TXT')]:
    iso.add_file(os.path.join(src, rel), '/' + short + ';1', joliet_path='/' + rel)
iso.write(out); iso.close()
PY
  fi
  rm -rf "$t"
fi
# TAR (GNU tar, plain and gzipped) and 7z (p7zip: plain, and encrypted with its file list hidden)
# archives of the same tree as the ZIP, the 20 MiB entry included, so the streamed paths run too.
if [ ! -f testdata-container/archives/test.7zenc ]; then
  t=$(mktemp -d); mkdir -p "$t/nested/very/deep/folder" testdata-container/archives
  cp testdata/flower.jpg "$t/"; printf 'Hello World\n' > "$t/file with spaces.txt"; : > "$t/nested/very/deep/folder/empty_file.txt"
  python3 -c 'import sys; open(sys.argv[1],"wb").write(bytes((i // 7) % 251 for i in range(20 << 20)))' "$t/big.bin"
  A="$PWD/testdata-container/archives"
  (cd "$t" && tar -cf "$A/test.tar" . && tar -czf "$A/test.tar.gz" . && 7z a -bd -bso0 "$A/test.7z" . && 7z a -bd -bso0 -ppassword123 -mhe=on "$A/test.7zenc" .) \
    || { echo "TAR or 7z fixture failed (needs tar, gzip and p7zip's 7z)"; rm -f "$A/test.7zenc"; exit 1; }
  rm -rf "$t"
fi
# A macOS disk image: the APFS GPT disk a Mac made for OTG Master's apfs_cs case, wrapped as UDIF
# (LZFSE, zlib, raw and bzip2 chunks) by scripts/make_udif.py, since this host has no hdiutil.
if [ ! -f testdata-container/dmg/test.dmg ]; then
  [ -f testdata/apfs/apfs_cs/test.img ] || { echo "testdata/apfs/apfs_cs is missing: unpack testdata/apfs/apfs-images.tar.xz"; exit 1; }
  mkdir -p testdata-container/dmg
  uv run --quiet --with pyliblzfse python scripts/make_udif.py testdata/apfs/apfs_cs/test.img testdata-container/dmg/test.dmg \
    --types lzfse,zlib,raw,bzip2 --name "disk image" || { echo "DMG fixture failed"; exit 1; }
fi
# A sparse bundle (the folder format of Time Machine on a network disk) of the same APFS disk,
# cut into 1 MiB bands by scripts/make_sparsebundle.py, zero bands left out and some cut short.
if [ ! -f testdata-container/sparse/cm-sparse.sparsebundle/Info.plist ]; then
  mkdir -p testdata-container/sparse
  python3 scripts/make_sparsebundle.py testdata/apfs/apfs_cs/test.img testdata-container/sparse/cm-sparse.sparsebundle || { echo "sparse bundle fixture failed"; exit 1; }
fi
# A restic repository (desktop restic), one snapshot of the shared tree. restic keeps each file's
# absolute path, so the tree is backed up from a fixed place and RESTIC_PATH is where it sits in the snapshot.
RESTIC_SRC=/tmp/cm-e2e-restic-src
RESTIC_PATH=${RESTIC_SRC#/}
if [ ! -f testdata-container/restic/config ]; then
  command -v restic >/dev/null || { echo "restic is not installed; the restic fixture needs it"; exit 1; }
  rm -rf "$RESTIC_SRC"; mkdir -p "$RESTIC_SRC/nested/very/deep/folder" testdata-container
  cp testdata/flower.jpg "$RESTIC_SRC/"; printf 'Hello World\n' > "$RESTIC_SRC/file with spaces.txt"; : > "$RESTIC_SRC/nested/very/deep/folder/empty_file.txt"
  RESTIC_PASSWORD=password123 restic init --repo testdata-container/restic -q && \
    RESTIC_PASSWORD=password123 restic backup --repo testdata-container/restic --host cm-e2e -q "$RESTIC_SRC" \
    || { echo "restic fixture failed"; rm -rf testdata-container/restic; exit 1; }
  rm -rf "$RESTIC_SRC"
fi
# Raw disk images (F20), ext4 filled by mkfs.ext4 -d (no root): two.img, an MBR with partition 2
# at an odd sector after a gap; gpt.img, a GPT with named partitions; whole.img, one volume and no
# table; bad.img, an MBR written by hand (sfdisk refuses it) whose 1 and 2 overlap and 3 runs past the end.
if [ ! -f testdata-container/image/bad.img ]; then
  command -v sfdisk >/dev/null && command -v mkfs.ext4 >/dev/null || { echo "the disk image fixtures need sfdisk and mkfs.ext4"; exit 1; }
  t=$(mktemp -d); I=testdata-container/image; mkdir -p $I "$t/a/nested/very/deep/folder" "$t/b"
  cp testdata/flower.jpg "$t/a/"; : > "$t/a/nested/very/deep/folder/empty_file.txt"; printf 'Hello World\n' > "$t/b/file with spaces.txt"
  mkfs.ext4 -q -F -b 4096 -L PHOTOS -d "$t/a" "$t/a.img" 16M && mkfs.ext4 -q -F -b 4096 -L NOTES -d "$t/b" "$t/b.img" 12M || { echo "ext4 for the disk images failed"; exit 1; }
  put() { dd if="$2" of="$1" bs=512 seek="$3" conv=notrunc status=none; }
  truncate -s 40M $I/two.img
  printf 'label: dos\nstart=2048, size=32768, type=83\nstart=35593, size=24576, type=83\n' | sfdisk -q $I/two.img >/dev/null 2>&1 || { echo "sfdisk (MBR) failed"; exit 1; }
  put $I/two.img "$t/a.img" 2048; put $I/two.img "$t/b.img" 35593
  truncate -s 40M $I/gpt.img
  printf 'label: gpt\nstart=2048, size=32768, name="Photos"\nstart=40960, size=24576, name="Notes"\n' | sfdisk -q $I/gpt.img >/dev/null 2>&1 || { echo "sfdisk (GPT) failed"; exit 1; }
  put $I/gpt.img "$t/a.img" 2048; put $I/gpt.img "$t/b.img" 40960
  cp "$t/a.img" $I/whole.img
  truncate -s 24M $I/bad.img; put $I/bad.img "$t/a.img" 2048
  python3 - $I/bad.img <<'PY' || { echo "the broken MBR fixture failed"; exit 1; }
import struct, sys
s = bytearray(512)
for i, (first, count) in enumerate([(2048, 32768), (30000, 4000), (40000, 100000)]):
    struct.pack_into('<B3xB3xII', s, 446 + 16 * i, 0, 0x83, first, count)
s[510:512] = b'\x55\xaa'
with open(sys.argv[1], 'r+b') as f: f.write(s)
PY
  rm -rf "$t"
fi
# The ID Container Master gives a disk image's volume: SHA-256 of "disk-image:<length>:<first>:<count>:"
# and the image's first 32 KiB, first 10 hex (DiskImageLayout.sliceId).
img_id() { python3 -c 'import hashlib,os,sys; f,a,c=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]); h=open(f,"rb").read(32768); print(hashlib.sha256(b"disk-image:%d:%d:%d:"%(os.path.getsize(f),a,c)+h).hexdigest()[:10])' "$@"; }
ID_IMG1=$(img_id testdata-container/image/two.img 2048 32768); ID_IMG2=$(img_id testdata-container/image/two.img 35593 24576)
# An AES Crypt version 2 file, made by pyAesCrypt through uv, holding flower.jpg.
if [ ! -f testdata-container/aes/flower.jpg.aes ]; then
  mkdir -p testdata-container/aes
  uv run --quiet --with pyAesCrypt python -c 'import pyAesCrypt,sys; pyAesCrypt.encryptFile(sys.argv[1], sys.argv[2], "password123")' \
    testdata/flower.jpg testdata-container/aes/flower.jpg.aes || { echo "AES Crypt fixture failed"; exit 1; }
fi
BIG=$(python3 -c 'import hashlib; print(hashlib.sha256(bytes((i // 7) % 251 for i in range(20 << 20))).hexdigest())')
# The public ID Container Master must give each container: SHA-256 of "veracrypt-salt:" and the
# header's first 64 bytes, first 10 hex (ContainerSessions.idForSalt).
cid() { python3 -c 'import hashlib,sys; d=open(sys.argv[1],"rb").read(64); print(hashlib.sha256(b"veracrypt-salt:"+d).hexdigest()[:10])' "$1"; }
ID_EXT4=$(cid testdata/ext4/test.img); ID_NTFS=$(cid testdata/ntfs/test.img)
# A LUKS volume's ID: SHA-256 of "luks-uuid:" and the header's 40 bytes at 168 (its UUID).
lid() { python3 -c 'import hashlib,sys; d=open(sys.argv[1],"rb").read(208); print(hashlib.sha256(b"luks-uuid:"+d[168:208]).hexdigest()[:10])' "$1"; }
for t in m_luks2_ext4 m_luks1_ext4; do [ -f testdata/$t/test.img ] || { echo "testdata/$t is missing: sudo bash scripts/generate_testdata.sh makes it"; exit 1; }; done
ID_LUKS2=$(lid testdata/m_luks2_ext4/test.img); ID_LUKS1=$(lid testdata/m_luks1_ext4/test.img)

echo "Building Container Master and saf-probe..."
./gradlew -q :container-app:assembleDebug || exit 1
[ -f tools/saf-probe/local.properties ] || cp local.properties tools/saf-probe/ 2>/dev/null || true
./gradlew -q -p tools/saf-probe assembleDebug || exit 1
APK_COMMIT=$(grep -oE 'GIT_COMMIT = "[^"]*"' container-app/build/generated/source/buildConfig/debug/app/fayaz/containermaster/BuildConfig.java | cut -d'"' -f2)
adb -s "$S" install -r container-app/build/outputs/apk/debug/container-app-debug.apk >/dev/null || exit 1
adb -s "$S" install -r tools/saf-probe/build/outputs/apk/debug/saf-probe-debug.apk >/dev/null || exit 1
for t in ext4 ntfs luks2 luks1 zip iso tar targz 7z 7zenc dmg img2 imggpt imgwhole imgbad imgapfs; do
  case $t in imgapfs) src=testdata/apfs/apfs_cs/test.img ;; img2) src=testdata-container/image/two.img ;; imggpt) src=testdata-container/image/gpt.img ;;
    imgwhole) src=testdata-container/image/whole.img ;; imgbad) src=testdata-container/image/bad.img ;; luks2) src=testdata/m_luks2_ext4/test.img ;; luks1) src=testdata/m_luks1_ext4/test.img ;; zip) src=testdata-container/zip/test.zip ;; iso) src=testdata-container/iso/test.iso ;;
    dmg) src=testdata-container/dmg/test.dmg ;; tar) src=testdata-container/archives/test.tar ;; targz) src=testdata-container/archives/test.tar.gz ;; 7z) src=testdata-container/archives/test.7z ;; 7zenc) src=testdata-container/archives/test.7zenc ;;
    *) src=testdata/$t/test.img ;; esac
  want=$(sha256sum $src | cut -d' ' -f1)
  have=$(adb -s "$S" shell sha256sum /sdcard/Download/cm-$t.hc 2>/dev/null | cut -d' ' -f1)
  [ "$want" = "$have" ] || adb -s "$S" push $src /sdcard/Download/cm-$t.hc >/dev/null
done
# The restic repository is a folder: pushed whole when it is not there.
adb -s "$S" shell test -f /sdcard/Download/cm-restic/config || adb -s "$S" push testdata-container/restic /sdcard/Download/cm-restic >/dev/null
adb -s "$S" shell test -f /sdcard/Download/cm-sparse.sparsebundle/Info.plist || adb -s "$S" push testdata-container/sparse/cm-sparse.sparsebundle /sdcard/Download/cm-sparse.sparsebundle >/dev/null
# Version 3 (AES Crypt 4). hello.txt.aes is aescrypt.com's own hello_world.txt, written by
# aescrypt_cli 4.0.0.0 ("Hello, World!\n" under "apples"): a writer this project did not make.
# flower-v3.jpg.aes is flower.jpg in the same layout, by the Python below, for a file of many blocks.
if [ ! -f testdata-container/aes/hello.txt.aes ]; then
  python3 -c 'import sys; open(sys.argv[1],"wb").write(bytes.fromhex(sys.argv[2]))' testdata-container/aes/hello.txt.aes \
    4145530300001f435245415445445f42590061657363727970745f636c6920342e302e302e300000000493e0947021f8eeb32ea44ea823720a912a18d5ec63f1417b7737b00c450ce3a6ce1077897895ed48b4567a360462fb242d5c8abc448d47852eeb9dc3b7911f4bf002e9ee26bfea2ffc4712d3619885505345f5357363d90b6a2fac2b37d1db8f34f606a2de1e8c662a94c03b15fdf94ace23835b909e3fef96a7071411fd72517862cb008cb590a405654ba8d3a718d3a8fa \
    || { echo "AES Crypt v3 fixture failed"; exit 1; }
fi
if [ ! -f testdata-container/aes/flower-v3.jpg.aes ]; then
  python3 - testdata/flower.jpg testdata-container/aes/flower-v3.jpg.aes password123 <<'PY' || { echo "AES Crypt v3 fixture failed"; exit 1; }
import hashlib, hmac, os, struct, sys
from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes
src, dst, pw = sys.argv[1], sys.argv[2], sys.argv[3].encode()
cbc = lambda k, iv, d: (lambda e: e.update(d) + e.finalize())(Cipher(algorithms.AES(k), modes.CBC(iv)).encryptor())
data = open(src, "rb").read(); n = 16 - len(data) % 16; data += bytes([n]) * n
rounds = 300000; iv1, iv0, key = os.urandom(16), os.urandom(16), os.urandom(32)
kek = hashlib.pbkdf2_hmac("sha512", pw, iv1, rounds, 32)
enc = cbc(kek, iv1, iv0 + key); ct = cbc(key, iv0, data)
open(dst, "wb").write(b"AES\x03\x00\x00\x00" + struct.pack(">I", rounds) + iv1 + enc +
    hmac.new(kek, enc + b"\x03", "sha256").digest() + ct + hmac.new(key, ct, "sha256").digest())
PY
fi
want=$(sha256sum testdata-container/aes/flower.jpg.aes | cut -d' ' -f1)
[ "$want" = "$(adb -s "$S" shell sha256sum /sdcard/Download/flower.jpg.aes 2>/dev/null | cut -d' ' -f1)" ] || adb -s "$S" push testdata-container/aes/flower.jpg.aes /sdcard/Download/flower.jpg.aes >/dev/null
for f in hello.txt.aes flower-v3.jpg.aes; do
  want=$(sha256sum testdata-container/aes/$f | cut -d' ' -f1)
  [ "$want" = "$(adb -s "$S" shell sha256sum /sdcard/Download/$f 2>/dev/null | cut -d' ' -f1)" ] || adb -s "$S" push testdata-container/aes/$f /sdcard/Download/$f >/dev/null
done
# The owner's Mac samples (CM_SAMPLES=<folder>, opt-in: they are not in the repository): disk
# images and sparse bundles hdiutil made, HFS+ and APFS, and cm-sample.sha256, the checksums the
# Mac took of the 9 files each holds. Pushed to Download when missing or different.
if [ -n "${CM_SAMPLES:-}" ]; then
  for f in cm-hfs-zlib.dmg cm-hfs-lzfse.dmg cm-apfs-lzfse.dmg; do
    [ "$(sha256sum "$CM_SAMPLES/$f" | cut -d' ' -f1)" = "$(adb -s "$S" shell sha256sum /sdcard/Download/$f 2>/dev/null | cut -d' ' -f1)" ] || adb -s "$S" push "$CM_SAMPLES/$f" /sdcard/Download/$f >/dev/null
  done
  for d in cm-hfs.sparsebundle cm-apfs.sparsebundle; do
    adb -s "$S" shell test -f /sdcard/Download/$d/Info.plist || adb -s "$S" push "$CM_SAMPLES/$d" /sdcard/Download/$d >/dev/null
  done
fi
# VeraCrypt's options (OTG Master's fixtures, made by desktop VeraCrypt; docs/TEST_DATA.md): each
# volume goes to Download as cm-vc-<case>.hc, its keyfiles as cm-key-<case>-<name>, so each picks by
# a name no other file has.
VC_CASES="serpent twofish serpent_aes unlock_opt_aes_twofish unlock_opt_serpent_twofish_aes unlock_opt_twofish_serpent aes_twofish_serpent_argon2
  fat32_keyfile fat32_keyfile_pim unlock_opt_keyfiles_2 unlock_opt_keyfiles_only unlock_opt_no_pim unlock_opt_backup_header
  hidden_unlock hidden_outer_unlock hidden_wrong_password hidden_opt_cipher hidden_opt_hash hidden_opt_keyfile hidden_opt_pim
  hidden_protect_safe hidden_protect_trigger hidden_protect_wrong_password"
for c in $VC_CASES; do
  [ -f testdata/$c/test.img ] || { echo "testdata/$c is missing: the VeraCrypt option fixtures come with OTG Master's E2E (docs/TEST_DATA.md)"; exit 1; }
  [ "$(sha256sum testdata/$c/test.img | cut -d' ' -f1)" = "$(adb -s "$S" shell sha256sum /sdcard/Download/cm-vc-$c.hc 2>/dev/null | cut -d' ' -f1)" ] \
    || adb -s "$S" push testdata/$c/test.img /sdcard/Download/cm-vc-$c.hc >/dev/null
  for k in testdata/$c/*.key; do [ -f "$k" ] || continue
    adb -s "$S" shell test -f "/sdcard/Download/cm-key-$c-$(basename "$k")" || adb -s "$S" push "$k" "/sdcard/Download/cm-key-$c-$(basename "$k")" >/dev/null
  done
done
adb -s "$S" shell input keyevent KEYCODE_WAKEUP
DEVICE="$(adb -s "$S" shell getprop ro.product.model | tr -d '\r') / Android $(adb -s "$S" shell getprop ro.build.version.release | tr -d '\r')"

RESULTS=(); PASS=0; FAIL=0; SKIPPED=0
fail() { echo "  FAIL: $*"; WHY="$*"; return 1; }
run_case() {
  local name=$1 desc=$2; shift 2
  if [ ${#ONLY[@]} -gt 0 ] && [[ ! " ${ONLY[*]} " =~ " $name " ]]; then return; fi
  echo "== $name"; WHY=""; SKIP=0; local t0=$SECONDS
  lock_all >/dev/null
  if "$@"; then RESULTS+=("| \`$name\` | $desc | ✅ PASSED | $((SECONDS - t0))s |"); PASS=$((PASS + 1))
  elif [ "$SKIP" = 1 ]; then echo "  skipped: $WHY"; RESULTS+=("| \`$name\` | $desc | ⏭️ SKIPPED: $WHY | $((SECONDS - t0))s |"); SKIPPED=$((SKIPPED + 1))
  else RESULTS+=("| \`$name\` | $desc | ❌ FAILED: $WHY | $((SECONDS - t0))s |"); FAIL=$((FAIL + 1)); fi
  lock_all >/dev/null
}

open_and_grant() { # open_and_grant <file> <password> <pim> <expected id>; sets TREE
  cm_front; pick "$1" || { fail "could not pick $1"; return 1; }
  local out; out=$(unlock "$2" "$3"); [ "$out" = "opened $4" ] || { fail "unlock: got '$out', expected 'opened $4'"; return 1; }
  TREE=$(grant "$4"); [ -n "$TREE" ] || { fail "no grant on $4"; return 1; }
}

case_unlock_read() {
  open_and_grant cm-ext4.hc password123 1 "$ID_EXT4" || return 1
  local r
  r=$(read_sha "$TREE" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower.jpg: $r"; return 1; }
  r=$(read_sha "$TREE" "file with spaces.txt"); [ "$r" = "\"sha256\": \"$SPACES\"" ] || { fail "file with spaces.txt: $r"; return 1; }
  r=$(read_sha "$TREE" nested/very/deep/folder/empty_file.txt); [ "$r" = "\"sha256\": \"$EMPTY\"" ] || { fail "empty_file.txt: $r"; return 1; }
  probe read --es tree "'$TREE'" --es path flower.jpg | grep -q '"flags": "0"' || { fail "flower.jpg offered write, delete or rename"; return 1; }
}

case_ntfs() {
  open_and_grant cm-ntfs.hc password123 1 "$ID_NTFS" || return 1
  local r; r=$(read_sha "$TREE" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower.jpg: $r"; return 1; }
}

case_wrong_password() {
  cm_front; pick cm-ext4.hc || { fail "could not pick"; return 1; }
  local out; out=$(unlock not-the-password 1)
  [[ "$out" == message:* ]] || { fail "expected a refusal, got '$out'"; return 1; }
  [ -z "$(open_ids)" ] || { fail "something is open after a wrong password"; return 1; }
}

case_relock_grant() {
  open_and_grant cm-ext4.hc password123 1 "$ID_EXT4" || return 1
  local held=$TREE r
  lock_all
  r=$(read_sha "$held" flower.jpg); [[ "$r" == '"error"'* ]] || { fail "read after lock: $r"; return 1; }
  cm_front; pick cm-ext4.hc || { fail "could not pick again"; return 1; }
  local out; out=$(unlock password123 1); [ "$out" = "opened $ID_EXT4" ] || { fail "second unlock: $out"; return 1; }
  r=$(read_sha "$held" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "the held grant after a fresh unlock: $r"; return 1; }
}

case_already_open() {
  cm_front; pick cm-ext4.hc || { fail "could not pick"; return 1; }
  [ "$(unlock password123 1)" = "opened $ID_EXT4" ] || { fail "first unlock"; return 1; }
  cm_front; pick cm-ext4.hc || { fail "could not pick again"; return 1; }
  local out; out=$(unlock password123 1); [[ "$out" == message:* ]] || { fail "second open of the same file: '$out'"; return 1; }
  [ "$(open_ids | wc -l)" = 1 ] || { fail "not exactly one open"; return 1; }
}

case_lock_all_service() {
  local before; before=$(adb -s "$S" shell sha256sum /sdcard/Download/cm-ext4.hc | cut -d' ' -f1)
  cm_front; pick cm-ext4.hc || { fail "could not pick"; return 1; }
  [ "$(unlock password123 1)" = "opened $ID_EXT4" ] || { fail "unlock"; return 1; }
  [ "$(adb -s "$S" shell "dumpsys activity services $CM | grep -c ServiceRecord" | tr -d '\r')" -ge 1 ] || { fail "no foreground service while open"; return 1; }
  lock_all; sleep 2
  [ -z "$(open_ids)" ] || { fail "still open after Lock all"; return 1; }
  [ "$(adb -s "$S" shell "dumpsys activity services $CM | grep -c ServiceRecord" | tr -d '\r')" = 0 ] || { fail "the service kept running"; return 1; }
  [ "$(adb -s "$S" shell sha256sum /sdcard/Download/cm-ext4.hc | cut -d' ' -f1)" = "$before" ] || { fail "the container changed"; return 1; }
}

luks_case() { # luks_case <file> <expected id>
  cm_front; pick "$1" || { fail "could not pick $1"; return 1; }
  local X; X=$(dump)
  echo "$X" | grep -q 'LUKS volume' || { fail "the format line does not name LUKS"; return 1; }
  echo "$X" | grep -q 'content-desc="pim"' && { fail "a PIM field for a LUKS volume"; return 1; }
  local out; out=$(unlock password123); [ "$out" = "opened $2" ] || { fail "unlock: got '$out', expected 'opened $2'"; return 1; }
  TREE=$(grant "$2"); [ -n "$TREE" ] || { fail "no grant on $2"; return 1; }
  local r; r=$(read_sha "$TREE" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower.jpg: $r"; return 1; }
}
case_luks2() { luks_case cm-luks2.hc "$ID_LUKS2"; }
case_luks1() { luks_case cm-luks1.hc "$ID_LUKS1"; }

case_logs_report() {
  cm_front; pick cm-ext4.hc || { fail "could not pick"; return 1; }
  [ "$(unlock password123 1)" = "opened $ID_EXT4" ] || { fail "unlock"; return 1; }
  cm_front; local X; X=$(dump)
  echo "$X" | grep -q 'Unlocked and mounted' || { fail "the log does not show the unlock"; return 1; }
  echo "$X" | grep -q 'offered as VeraCrypt' || { fail "the log does not show the detected format"; return 1; }
  tap 'content-desc="report_issue"' || { fail "no Report issue"; return 1; }; sleep 3
  X=$(dump)
  echo "$X" | grep -q 'Report an issue' || { fail "Report issue did not open"; return 1; }
  echo "$X" | grep -q 'USB drive make' && { fail "Report issue offers a USB row in Container Master"; return 1; }
  echo "$X" | grep -q 'Container Master 0' || { fail "the report does not name Container Master's version"; return 1; }
  adb -s "$S" shell input keyevent KEYCODE_BACK; sleep 1
  return 0
}

set_idle() { # set_idle <minutes>: Settings, Lock after no use for
  setting_open idle || return 1; tap "content-desc=\"idle_$1\"" || { setting_close; return 1; }
  sleep 1; setting_close; }

case_idle_lock() {
  set_idle 1 || { fail "no 1-minute idle choice"; return 1; }
  open_and_grant cm-ext4.hc password123 1 "$ID_EXT4" || { set_idle 15; return 1; }
  local r; r=$(read_sha "$TREE" flower.jpg)
  [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "read before the timeout: $r"; set_idle 15; return 1; }
  sleep 75
  r=$(read_sha "$TREE" flower.jpg)
  [[ "$r" == '"error"'* ]] || { fail "a read after 75 s idle with a 1-minute timeout: $r"; set_idle 15; return 1; }
  [ -z "$(open_ids)" ] || { fail "still listed as open after the idle timeout"; set_idle 15; return 1; }
  cm_front; dump | grep -q 'idle for more than 1 min' || { fail "the log does not say it locked for idleness"; set_idle 15; return 1; }
  set_idle 15
}

# A held descriptor runs inside a saf-probe activity that stays open. Every probe is started in
# a task of its own (-f 0x18080000: NEW_TASK, MULTIPLE_TASK, NEW_DOCUMENT): otherwise Android
# delivered the next probe's intent to the holding instance on top, and its read never ran
# (zip_and_veracrypt, c390cfa and f2d1c4b).
case_held_fd_lock() {
  open_and_grant cm-ext4.hc password123 1 "$ID_EXT4" || return 1
  adb -s "$S" shell "rm -f $F/result-hold.json $F/result-hold-open.json; am start -f 0x18080000 -n app.fayaz.safprobe/.ProbeActivity --es cmd hold --es tree '$TREE' --es path flower.jpg --ei wait 25" >/dev/null
  local i; for i in $(seq 1 30); do adb -s "$S" shell "test -f $F/result-hold-open.json" && break; sleep 1; done
  adb -s "$S" shell cat $F/result-hold-open.json | grep -q '"firstRead":"65536 bytes"' || { fail "first read: $(adb -s "$S" shell cat $F/result-hold-open.json)"; return 1; }
  lock_all
  # Unlock the same container again while the old descriptor is still held, so a late read
  # resolving to the new session would succeed; it must not.
  cm_front; pick cm-ext4.hc || { fail "could not pick again"; return 1; }
  [ "$(unlock password123 1)" = "opened $ID_EXT4" ] || { fail "second unlock"; return 1; }
  for i in $(seq 1 60); do adb -s "$S" shell "test -f $F/result-hold.json" && break; sleep 1; done
  local r; r=$(adb -s "$S" shell cat $F/result-hold.json | tr -d '\n')
  echo "$r" | grep -q '"lateRead": "error' || { fail "the held descriptor read after the lock: $r"; return 1; }
  echo "$r" | grep -q '"closed": true' || { fail "the held descriptor did not close: $r"; return 1; }
  local r2; r2=$(read_sha "$TREE" flower.jpg); [ "$r2" = "\"sha256\": \"$FLOWER\"" ] || { fail "a fresh read after the relock: $r2"; return 1; }
}

open_zip_and_grant() { # sets TREE and ZID
  cm_front; pick cm-zip.hc || { fail "could not pick the ZIP"; return 1; }
  dump | grep -q 'opens without a password' || { fail "the ZIP was not recognised"; return 1; }
  dump | grep -q 'content-desc="password"' && { fail "a password form for a ZIP"; return 1; }
  tap 'content-desc="open_zip"' || { fail "no Open for the ZIP"; return 1; }
  local i; for i in $(seq 1 60); do sleep 1; on_screen 'content-desc="chosen_file"' || break; on_screen 'content-desc="message"' && break; done
  on_screen 'content-desc="message"' && { fail "the ZIP did not open: $(dump | grep -oE 'text="[^"]*"[^>]*content-desc="message"')"; return 1; }
  ZID=$(open_ids | tail -1); [ -n "$ZID" ] || { fail "the ZIP is not listed as open"; return 1; }
  TREE=$(grant "$ZID"); [ -n "$TREE" ] || { fail "no grant on the ZIP"; return 1; }
}

case_zip_read() {
  open_zip_and_grant || return 1
  local r
  r=$(read_sha "$TREE" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower.jpg: $r"; return 1; }
  r=$(read_sha "$TREE" "file with spaces.txt"); [ "$r" = "\"sha256\": \"$SPACES\"" ] || { fail "file with spaces.txt: $r"; return 1; }
  r=$(read_sha "$TREE" nested/very/deep/folder/empty_file.txt); [ "$r" = "\"sha256\": \"$EMPTY\"" ] || { fail "empty_file.txt: $r"; return 1; }
  r=$(read_sha "$TREE" big.bin); [ "$r" = "\"sha256\": \"$BIG\"" ] || { fail "big.bin (streamed): $r"; return 1; }
}

case_iso_read() {
  cm_front; pick cm-iso.hc || { fail "could not pick the ISO"; return 1; }
  dump | grep -q 'ISO 9660' || { fail "the ISO was not recognised"; return 1; }
  tap 'content-desc="open_zip"' || { fail "no Open for the ISO"; return 1; }
  local i; for i in $(seq 1 60); do sleep 1; on_screen 'content-desc="chosen_file"' || break; on_screen 'content-desc="message"' && break; done
  on_screen 'content-desc="message"' && { fail "the ISO did not open"; return 1; }
  local id; id=$(open_ids | tail -1); [ -n "$id" ] || { fail "the ISO is not listed as open"; return 1; }
  TREE=$(grant "$id"); [ -n "$TREE" ] || { fail "no grant on the ISO"; return 1; }
  local r
  r=$(read_sha "$TREE" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower.jpg: $r"; return 1; }
  r=$(read_sha "$TREE" "file with spaces.txt"); [ "$r" = "\"sha256\": \"$SPACES\"" ] || { fail "file with spaces.txt: $r"; return 1; }
  r=$(read_sha "$TREE" nested/very/deep/folder/empty_file.txt); [ "$r" = "\"sha256\": \"$EMPTY\"" ] || { fail "empty_file.txt: $r"; return 1; }
}

case_aescrypt() {
  cm_front; pick flower.jpg.aes || { fail "could not pick the AES Crypt file"; return 1; }
  dump | grep -q 'AES Crypt file' || { fail "not recognised as AES Crypt"; return 1; }
  dump | grep -q 'content-desc="pim"' && { fail "a PIM field for AES Crypt"; return 1; }
  local out; out=$(unlock not-the-password); [[ "$out" == message:* ]] || { fail "a wrong password: '$out'"; return 1; }
  out=$(unlock password123); [[ "$out" == opened\ * ]] || { fail "unlock: '$out'"; return 1; }
  local id=${out#opened }
  TREE=$(grant "$id"); [ -n "$TREE" ] || { fail "no grant"; return 1; }
  local r; r=$(read_sha "$TREE" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower.jpg: $r"; return 1; }
}

# Version 3: aescrypt.com's own file, then a many-block one. Only the right password opens each.
case_aescrypt_v3() {
  cm_front; pick hello.txt.aes || { fail "could not pick hello.txt.aes"; return 1; }
  dump | grep -q 'AES Crypt file' || { fail "hello.txt.aes not recognised as AES Crypt"; return 1; }
  local out; out=$(unlock pears); [[ "$out" == message:* ]] || { fail "a wrong password: '$out'"; return 1; }
  out=$(unlock apples); [[ "$out" == opened\ * ]] || { fail "unlock hello.txt.aes: '$out'"; return 1; }
  TREE=$(grant "${out#opened }"); [ -n "$TREE" ] || { fail "no grant on hello.txt.aes"; return 1; }
  local r; r=$(read_sha "$TREE" hello.txt); [ "$r" = "\"sha256\": \"$HELLO\"" ] || { fail "hello.txt: $r"; return 1; }
  cm_front; pick flower-v3.jpg.aes || { fail "could not pick flower-v3.jpg.aes"; return 1; }
  out=$(unlock not-the-password); [[ "$out" == message:* ]] || { fail "a wrong password on flower-v3: '$out'"; return 1; }
  out=$(unlock password123); [[ "$out" == opened\ * ]] || { fail "unlock flower-v3.jpg.aes: '$out'"; return 1; }
  TREE=$(grant "${out#opened }"); [ -n "$TREE" ] || { fail "no grant on flower-v3.jpg.aes"; return 1; }
  r=$(read_sha "$TREE" flower-v3.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower-v3.jpg: $r"; return 1; }
}

case_ui_killed() {
  open_zip_and_grant || return 1
  local engine; engine=$(adb -s "$S" shell pidof $CM | tr -d '\r')
  local ui; ui=$(adb -s "$S" shell pidof $CM:ui | tr -d '\r')
  [ -n "$engine" ] && [ -n "$ui" ] && [ "$engine" != "$ui" ] || { fail "expected an engine and a :ui process, got engine '$engine' ui '$ui'"; return 1; }
  adb -s "$S" shell "rm -f $F/result-hold.json $F/result-hold-open.json; am start -f 0x18080000 -n app.fayaz.safprobe/.ProbeActivity --es cmd hold --es tree '$TREE' --es path big.bin --ei wait 15" >/dev/null
  local i; for i in $(seq 1 30); do adb -s "$S" shell "test -f $F/result-hold-open.json" && break; sleep 1; done
  # The screen's process dies while another app holds a descriptor on the container.
  adb -s "$S" shell run-as $CM kill -9 "$ui"; sleep 2
  [ -z "$(adb -s "$S" shell pidof $CM:ui | tr -d '\r')" ] || { fail "the :ui process survived kill -9"; return 1; }
  [ "$(adb -s "$S" shell pidof $CM | tr -d '\r')" = "$engine" ] || { fail "the engine process changed when the UI died"; return 1; }
  for i in $(seq 1 40); do adb -s "$S" shell "test -f $F/result-hold.json" && break; sleep 1; done
  adb -s "$S" shell cat $F/result-hold.json | tr -d '\n' | grep -q '"lateRead": "65536 bytes"' || { fail "the held read after the UI died: $(adb -s "$S" shell cat $F/result-hold.json | tr -d '\n')"; return 1; }
  local r; r=$(read_sha "$TREE" big.bin); [ "$r" = "\"sha256\": \"$BIG\"" ] || { fail "a fresh read after the UI died: $r"; return 1; }
  [ "$(open_ids | tail -1)" = "$ZID" ] || { fail "the relaunched screen does not list the container"; return 1; }
}

case_zip_and_veracrypt() {
  open_and_grant cm-ext4.hc password123 1 "$ID_EXT4" || return 1
  local vtree=$TREE
  open_zip_and_grant || return 1
  local ztree=$TREE r
  # A descriptor held on the ZIP's streamed entry, seeking to 1 MiB after a wait, while the
  # VeraCrypt container is read: both through the same provider code.
  adb -s "$S" shell "rm -f $F/result-hold.json $F/result-hold-open.json; am start -f 0x18080000 -n app.fayaz.safprobe/.ProbeActivity --es cmd hold --es tree '$ztree' --es path big.bin --ei wait 8" >/dev/null
  r=$(read_sha "$vtree" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "VeraCrypt flower.jpg beside the ZIP: $r"; return 1; }
  r=$(read_sha "$ztree" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "ZIP flower.jpg beside VeraCrypt: $r"; return 1; }
  local i; for i in $(seq 1 40); do adb -s "$S" shell "test -f $F/result-hold.json" && break; sleep 1; done
  adb -s "$S" shell cat $F/result-hold.json | tr -d '\n' | grep -q '"lateRead": "65536 bytes"' || { fail "the ZIP seek: $(adb -s "$S" shell cat $F/result-hold.json | tr -d '\n')"; return 1; }
  [ "$(open_ids | wc -l)" = 2 ] || { fail "not both open"; return 1; }
}

# write_case <file on the phone> <fixture> VERACRYPT|LUKS <pim or empty> <expected id>: Read-only mode
# off, unlock, write through saf-probe's write grant, lock, then the host decrypts the pulled file
# with tools that share no code with the app, runs the checker, and reads the files back.
write_case() {
  set_read_only off
  cm_front; pick "$1" || { fail "could not pick $1"; set_read_only on; return 1; }
  local out; out=$(unlock password123 $4); [ "$out" = "opened $5" ] || { fail "unlock: got '$out'"; set_read_only on; return 1; }
  panel_open; on_screen 'read and write' || { fail "the panel does not say read and write"; panel_close; set_read_only on; return 1; }; panel_close
  TREE=$(grant_rw "$5"); [ -n "$TREE" ] || { fail "no write grant on $5"; set_read_only on; return 1; }
  local w; w=$(probe write --es tree "'$TREE'" --es name cm-write.bin --ez keep true)
  echo "$w" | grep -q '"match": true' || { fail "the write did not read back: $w"; set_read_only on; return 1; }
  local wsha; wsha=$(echo "$w" | grep -oE '"rewritten": \{ "bytes": [0-9]+, "sha256": "[0-9a-f]+"' | grep -oE '[0-9a-f]{64}')
  lock_all; set_read_only on
  local tmp; tmp=$(mktemp -d); adb -s "$S" pull /sdcard/Download/"$1" "$tmp/c.img" >/dev/null
  local host; host=$(python3 scripts/check_container_write.py "$tmp/c.img" "$3" password123 "${4:-0}" cm-write.bin "$wsha" flower.jpg "$FLOWER" 2>&1)
  rm -rf "$tmp"
  # The fixture goes back, so later cases and runs start from the file the host made.
  adb -s "$S" push "$2" /sdcard/Download/"$1" >/dev/null
  [ "$host" = CLEAN ] || { fail "host check: $host"; return 1; }
}
case_write_veracrypt() { write_case cm-ext4.hc testdata/ext4/test.img VERACRYPT 1 "$ID_EXT4"; }
case_write_luks2() { write_case cm-luks2.hc testdata/m_luks2_ext4/test.img LUKS "" "$ID_LUKS2"; }
case_read_only_default() {
  # Read-only mode is on unless turned off: a VeraCrypt file opens read-only, and a write grant cannot create.
  cm_front; pick cm-ext4.hc || { fail "could not pick"; return 1; }
  local out; out=$(unlock password123 1); [ "$out" = "opened $ID_EXT4" ] || { fail "unlock: $out"; return 1; }
  panel_open; on_screen 'ext4, read-only' || { fail "the panel does not say read-only"; panel_close; return 1; }; panel_close
  local before; before=$(adb -s "$S" shell sha256sum /sdcard/Download/cm-ext4.hc | cut -d' ' -f1)
  TREE=$(grant_rw "$ID_EXT4"); [ -n "$TREE" ] || { fail "no grant"; return 1; }
  local w; w=$(probe write --es tree "'$TREE'" --es name cm-write.bin)
  echo "$w" | grep -q '"error"' || { fail "a write into a read-only container was not refused: $w"; return 1; }
  lock_all
  [ "$(adb -s "$S" shell sha256sum /sdcard/Download/cm-ext4.hc | cut -d' ' -f1)" = "$before" ] || { fail "the container changed"; return 1; }
}

# archive_case <file> <recognised text> [password]: open, grant, and read the shared tree by SHA-256.
archive_case() {
  cm_front; pick "$1" || { fail "could not pick $1"; return 1; }
  dump | grep -q "$2" || { fail "not recognised as: $2"; return 1; }
  if [ -n "${3+x}" ]; then
    local out; out=$(unlock "$3"); [[ "$out" == opened\ * ]] || { fail "open: $out"; return 1; }
  else
    tap 'content-desc="open_zip"' || { fail "no Open"; return 1; }
    local i; for i in $(seq 1 60); do sleep 1; on_screen 'content-desc="chosen_file"' || break; on_screen 'content-desc="message"' && break; done
    on_screen 'content-desc="message"' && { fail "did not open: $(dump | grep -oE 'text="[^"]*"[^>]*content-desc="message"')"; return 1; }
  fi
  local id; id=$(open_ids | tail -1); [ -n "$id" ] || { fail "not listed as open"; return 1; }
  TREE=$(grant "$id"); [ -n "$TREE" ] || { fail "no grant"; return 1; }
  local r
  r=$(read_sha "$TREE" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower.jpg: $r"; return 1; }
  r=$(read_sha "$TREE" "file with spaces.txt"); [ "$r" = "\"sha256\": \"$SPACES\"" ] || { fail "file with spaces.txt: $r"; return 1; }
  r=$(read_sha "$TREE" nested/very/deep/folder/empty_file.txt); [ "$r" = "\"sha256\": \"$EMPTY\"" ] || { fail "empty_file.txt: $r"; return 1; }
  r=$(read_sha "$TREE" big.bin); [ "$r" = "\"sha256\": \"$BIG\"" ] || { fail "big.bin: $r"; return 1; }
}
case_tar_read() { archive_case cm-tar.hc 'a TAR archive'; }
case_targz_read() { archive_case cm-targz.hc 'gzip-compressed TAR'; }
case_7z_read() { archive_case cm-7z.hc 'a 7z archive' ""; }
case_7z_encrypted() {
  cm_front; pick cm-7zenc.hc || { fail "could not pick"; return 1; }
  local out; out=$(unlock not-the-password); [[ "$out" == message:* ]] || { fail "a wrong password was not refused: $out"; return 1; }
  [ -z "$(open_ids)" ] || { fail "something opened with a wrong password"; return 1; }
  lock_all; archive_case cm-7zenc.hc 'a 7z archive' password123
}
case_open_with_targz() {
  view_file cm-targz.hc application/gzip || { fail "saf-probe could not hand the file over"; return 1; }
  local i; for i in $(seq 1 60); do sleep 1; on_screen 'content-desc="close_open_containers"' && break; on_screen 'content-desc="message"' && break; done
  on_screen 'content-desc="close_open_containers"' || { fail "a handed-over .tar.gz did not mount"; return 1; }
  [ -n "$(open_ids | tail -1)" ] || { fail "not listed"; return 1; }
}

case_restic_read() {
  cm_front; pick_folder cm-restic config || { fail "could not pick the cm-restic folder"; return 1; }
  dump | grep -q 'restic repository' || { fail "not recognised as a restic repository"; return 1; }
  local out; out=$(unlock not-the-password); [[ "$out" == message:* ]] || { fail "a wrong password was not refused: $out"; return 1; }
  out=$(unlock password123); [[ "$out" == opened\ * ]] || { fail "open: $out"; return 1; }
  local id=${out#opened }
  TREE=$(grant "$id"); [ -n "$TREE" ] || { fail "no grant"; return 1; }
  local snap; snap=$(probe list --es tree "'$TREE'" | grep -oE '"names": \[ "[^"]+"' | sed -E 's/.*\[ "//; s/"$//')
  [ -n "$snap" ] || { fail "no snapshot folder at the root"; return 1; }
  local r
  r=$(read_sha "$TREE" "$snap/$RESTIC_PATH/flower.jpg"); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower.jpg in $snap: $r"; return 1; }
  r=$(read_sha "$TREE" "$snap/$RESTIC_PATH/file with spaces.txt"); [ "$r" = "\"sha256\": \"$SPACES\"" ] || { fail "file with spaces.txt: $r"; return 1; }
  r=$(read_sha "$TREE" "$snap/$RESTIC_PATH/nested/very/deep/folder/empty_file.txt"); [ "$r" = "\"sha256\": \"$EMPTY\"" ] || { fail "empty_file.txt: $r"; return 1; }
}

case_dmg_read() {
  cm_front; pick cm-dmg.hc || { fail "could not pick the disk image"; return 1; }
  dump | grep -q 'macOS disk image' || { fail "not recognised as a macOS disk image"; return 1; }
  local out; out=$(unlock ""); [[ "$out" == opened\ * ]] || { fail "open: $out"; return 1; }
  local id=${out#opened }
  panel_open; on_screen 'DMG, APFS, read-only' || { fail "the panel does not say DMG, APFS, read-only"; panel_close; return 1; }; panel_close
  TREE=$(grant "$id"); [ -n "$TREE" ] || { fail "no grant"; return 1; }
  local r; r=$(read_sha "$TREE" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower.jpg: $r"; return 1; }
}

case_sparsebundle_read() {
  cm_front; pick_folder cm-sparse.sparsebundle Info.plist || { fail "could not pick the sparse bundle folder"; return 1; }
  dump | grep -q 'macOS sparse bundle' || { fail "not recognised as a sparse bundle"; return 1; }
  local out; out=$(unlock ""); [[ "$out" == opened\ * ]] || { fail "open: $out"; return 1; }
  local id=${out#opened }
  TREE=$(grant "$id"); [ -n "$TREE" ] || { fail "no grant"; return 1; }
  local r; r=$(read_sha "$TREE" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower.jpg: $r"; return 1; }
}

# open_slice <n>: taps the Open of a disk image's volume n; prints "opened" or "message: <text>".
open_slice() {
  tap "content-desc=\"open_slice_$1\"" || { echo "message: no Open for volume $1"; return 1; }
  local X i; for i in $(seq 1 60); do sleep 1; X=$(dump)
    echo "$X" | grep -q 'content-desc="message"' && break
    echo "$X" | grep -q 'content-desc="close_open_containers"' && break; done
  if echo "$X" | grep -q 'content-desc="message"'; then
    echo "message: $(echo "$X" | grep -oE 'text="[^"]*"[^>]*content-desc="message"' | sed -E 's/text="([^"]*)".*/\1/')"
  else panel_close; echo opened; fi; }
lock_one() { panel_open; tap "content-desc=\"lock_$1\""; sleep 3; panel_close; }
device_sha() { adb -s "$S" shell sha256sum "/sdcard/Download/$1" | cut -d' ' -f1; }

case_image_two_partitions() {
  local before; before=$(device_sha cm-img2.hc)
  cm_front; pick cm-img2.hc || { fail "could not pick the disk image"; return 1; }
  dump | grep -q 'This is a disk image' || { fail "not recognised as a disk image"; return 1; }
  on_screen 'content-desc="slice_1"' && on_screen 'content-desc="slice_2"' || { fail "the two partitions are not listed"; return 1; }
  local r; r=$(open_slice 1); [ "$r" = opened ] || { fail "partition 1: $r"; return 1; }
  r=$(open_slice 2); [ "$r" = opened ] || { fail "partition 2: $r"; return 1; }
  local ids; ids=$(open_ids | sort | tr '\n' ' ')
  [ "$ids" = "$(printf '%s\n' "$ID_IMG1" "$ID_IMG2" | sort | tr '\n' ' ')" ] || { fail "open IDs '$ids', expected $ID_IMG1 and $ID_IMG2"; return 1; }
  local t1 t2; t1=$(grant "$ID_IMG1"); t2=$(grant "$ID_IMG2"); [ -n "$t1" ] && [ -n "$t2" ] || { fail "no grant on a partition"; return 1; }
  r=$(read_sha "$t1" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "partition 1 flower.jpg: $r"; return 1; }
  r=$(read_sha "$t1" nested/very/deep/folder/empty_file.txt); [ "$r" = "\"sha256\": \"$EMPTY\"" ] || { fail "partition 1 empty_file.txt: $r"; return 1; }
  r=$(read_sha "$t2" "file with spaces.txt"); [ "$r" = "\"sha256\": \"$SPACES\"" ] || { fail "partition 2 file with spaces.txt: $r"; return 1; }
  r=$(read_sha "$t1" "file with spaces.txt"); [[ "$r" == '"error"'* ]] || { fail "partition 1 shows partition 2's file: $r"; return 1; }
  # Lock one: its grant reads nothing, its sibling's still reads.
  lock_one "$ID_IMG1"
  r=$(read_sha "$t1" flower.jpg); [[ "$r" == '"error"'* ]] || { fail "partition 1 read after its lock: $r"; return 1; }
  r=$(read_sha "$t2" "file with spaces.txt"); [ "$r" = "\"sha256\": \"$SPACES\"" ] || { fail "partition 2 after partition 1 was locked: $r"; return 1; }
  # Picked again: partition 1 opens under the same ID, so the held grant reads again.
  cm_front; pick cm-img2.hc || { fail "could not pick the image again"; return 1; }
  r=$(open_slice 1); [ "$r" = opened ] || { fail "partition 1 again: $r"; return 1; }
  r=$(read_sha "$t1" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "the held grant after a fresh open: $r"; return 1; }
  [ "$(device_sha cm-img2.hc)" = "$before" ] || { fail "the image changed"; return 1; }
}

case_image_gpt() {
  cm_front; pick cm-imggpt.hc || { fail "could not pick the disk image"; return 1; }
  on_screen 'text="Photos"' && on_screen 'text="Notes"' || { fail "the GPT names are not shown"; return 1; }
  local r; r=$(open_slice 2); [ "$r" = opened ] || { fail "Notes: $r"; return 1; }
  local id; id=$(open_ids | tail -1); local tree; tree=$(grant "$id"); [ -n "$tree" ] || { fail "no grant"; return 1; }
  r=$(read_sha "$tree" "file with spaces.txt"); [ "$r" = "\"sha256\": \"$SPACES\"" ] || { fail "file with spaces.txt: $r"; return 1; }
}

case_image_whole() {
  cm_front; pick cm-imgwhole.hc || { fail "could not pick the disk image"; return 1; }
  on_screen 'text="Whole image"' || { fail "not listed as one whole volume"; return 1; }
  local r; r=$(open_slice 1); [ "$r" = opened ] || { fail "open: $r"; return 1; }
  panel_open; on_screen 'Disk image, ext4, read-only' || { fail "the panel does not say Disk image, ext4, read-only"; panel_close; return 1; }; panel_close
  local id; id=$(open_ids | tail -1); local tree; tree=$(grant "$id"); [ -n "$tree" ] || { fail "no grant"; return 1; }
  r=$(read_sha "$tree" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower.jpg: $r"; return 1; }
}

case_image_apfs() {
  cm_front; pick cm-imgapfs.hc || { fail "could not pick the disk image"; return 1; }
  dump | grep -q 'This is a disk image' || { fail "not recognised as a disk image"; return 1; }
  local X; X=$(dump); echo "$X" | grep -q 'APFS' || { fail "no APFS partition listed"; return 1; }
  local n; n=$(echo "$X" | grep -oE 'resource-id="open_slice_[0-9]+"[^>]*enabled="true"' | head -1 | sed -E 's/.*open_slice_([0-9]+).*/\1/')
  [ -n "$n" ] || { fail "no partition can be opened"; return 1; }
  local r; r=$(open_slice "$n"); [ "$r" = opened ] || { fail "open: $r"; return 1; }
  panel_open; on_screen 'Disk image, APFS, read-only' || { fail "the panel does not say Disk image, APFS, read-only"; panel_close; return 1; }; panel_close
  local id; id=$(open_ids | tail -1); local tree; tree=$(grant "$id"); [ -n "$tree" ] || { fail "no grant"; return 1; }
  r=$(read_sha "$tree" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower.jpg: $r"; return 1; }
}

case_image_invalid() {
  cm_front; pick cm-imgbad.hc || { fail "could not pick the disk image"; return 1; }
  local X; X=$(dump)
  echo "$X" | grep -q 'overlaps partition 2' && echo "$X" | grep -q 'overlaps partition 1' || { fail "the overlap is not named"; return 1; }
  echo "$X" | grep -q 'runs past the end of the image' || { fail "the range past the end is not named"; return 1; }
  local n; for n in 1 2 3; do
    # The button's own node carries the test tag as resource-id and its enabled state; content-desc is on a child.
    echo "$X" | grep -qE "resource-id=\"open_slice_$n\"[^>]*enabled=\"false\"" || { fail "volume $n can be opened"; return 1; }
  done
  [ -z "$(open_ids)" ] || { fail "something opened"; return 1; }
}

# sample_reads <tree>: every file in cm-sample.sha256 read through the grant, by SHA-256.
sample_reads() {
  local n=0 h p r
  # The list on descriptor 3: adb reads stdin, and on stdin it swallowed the list after one file.
  while read -r h p <&3; do p=${p#./}
    r=$(read_sha "$1" "$p"); [ "$r" = "\"sha256\": \"$h\"" ] || { echo "$p: $r"; return 1; }; n=$((n + 1))
  done 3< "$CM_SAMPLES/cm-sample.sha256"
  [ "$n" = "$(grep -c . "$CM_SAMPLES/cm-sample.sha256")" ] || { echo "only $n files read"; return 1; }
  echo "$n files"; }

case_mac_samples() {
  [ -n "${CM_SAMPLES:-}" ] || { SKIP=1; WHY="CM_SAMPLES not set (the owner's Mac samples)"; return 1; }
  local f out id tree r
  for f in cm-hfs-zlib.dmg cm-hfs-lzfse.dmg cm-apfs-lzfse.dmg cm-hfs.sparsebundle cm-apfs.sparsebundle; do
    lock_all >/dev/null; cm_front
    case $f in *.sparsebundle) pick_folder "$f" Info.plist ;; *) pick "$f" ;; esac || { fail "could not pick $f"; return 1; }
    out=$(unlock ""); [[ "$out" == opened\ * ]] || { fail "$f: $out"; return 1; }
    id=${out#opened }; tree=$(grant "$id"); [ -n "$tree" ] || { fail "$f: no grant"; return 1; }
    r=$(sample_reads "$tree") || { fail "$f: $r"; return 1; }
    echo "  $f: $r match"
  done
}

# The form's lower controls scroll into view: tap_down <pattern> swipes up until it can tap.
tap_down() { local i; for i in 1 2 3 4; do tap "$1" && return 0; swipe_up; sleep 1; done; return 1; }
# cipher_name "AES-Twofish-Serpent" -> AES_TWOFISH_SERPENT (VeraCryptCipher); hash "SHA-512" -> SHA512, "Argon2" -> ARGON2.
enum_name() { echo "$1" | tr 'a-z-' 'A-Z_' | sed 's/^SHA_/SHA/'; }
# add_keyfiles <desc> <case> <names...>: each through the picker, found by its unique name.
add_keyfiles() {
  local desc=$1 c=$2 k; shift 2
  for k in "$@"; do
    tap_down "content-desc=\"add_$desc\"" || return 1; sleep 4
    local X; X=$(dump)
    if echo "$X" | grep -q 'content-desc="Clear query"'; then tap 'content-desc="Clear query"'
    elif echo "$X" | grep -q 'text="Search this device"'; then tap 'text="Search this device"'
    else tap 'content-desc="Search"'; fi; sleep 1
    adb -s "$S" shell input text "cm-key-$c-${k%.*}"; adb -s "$S" shell input keyevent KEYCODE_ENTER; sleep 4
    tap "text=\"cm-key-$c-$k\"" || return 1; sleep 3
  done; }
# vc_form <case>: picks cm-vc-<case>.hc and fills the form from testdata/<case>: password ("none"
# is empty), PIM, encryption, hash and keyfiles; [backup] also turns on the backup header.
vc_form() {
  local c=$1 d=testdata/$1
  cm_front; pick "cm-vc-$c.hc" || { echo "could not pick cm-vc-$c.hc"; return 1; }
  local pw; pw=$(cat $d/password.txt); [ "$pw" = none ] && pw=""
  tap 'content-desc="password"'; sleep 1; clear_field; [ -n "$pw" ] && adb -s "$S" shell input text "$pw"; adb -s "$S" shell input keyevent KEYCODE_BACK; sleep 1
  tap 'content-desc="pim"'; sleep 1; clear_field; [ -s $d/pim.txt ] && adb -s "$S" shell input text "$(cat $d/pim.txt)"; adb -s "$S" shell input keyevent KEYCODE_BACK; sleep 1
  tap_down 'content-desc="vc_options"' || { echo "no More options"; return 1; }; sleep 1
  # Encryption and hash are chosen only when not the defaults (AES, SHA-512), as a user would.
  local ci; ci=$(enum_name "$(cat $d/cipher.txt 2>/dev/null)")
  if [ -n "$ci" ] && [ "$ci" != AES ]; then tap_down 'content-desc="vc_cipher"'; sleep 1; tap "content-desc=\"vc_cipher_$ci\"" || { echo "no cipher $ci"; return 1; }; sleep 1; fi
  local ha; ha=$(enum_name "$(cat $d/hash.txt 2>/dev/null)")
  if [ -n "$ha" ] && [ "$ha" != SHA512 ]; then tap_down 'content-desc="vc_hash"'; sleep 1; tap "content-desc=\"vc_hash_$ha\"" || { echo "no hash $ha"; return 1; }; sleep 1; fi
  local keys; keys=$(cd $d && ls *.key 2>/dev/null | grep -v '^hidden' | tr '\n' ' ')
  [ -n "$keys" ] && { add_keyfiles keyfiles "$c" $keys || { echo "keyfiles not added"; return 1; }; }
  [ "${2:-}" = backup ] && { tap_down 'content-desc="backup_header"' || { echo "no backup header switch"; return 1; }; sleep 1; }
  return 0; }
# vc_unlock: taps Unlock and prints "opened <id>" or "message: <text>", as unlock does.
vc_unlock() {
  tap_down 'content-desc="unlock"' || { echo "message: no Unlock"; return 1; }
  local X i; for i in $(seq 1 180); do sleep 1; X=$(dump)
    echo "$X" | grep -q 'content-desc="message"' && break
    echo "$X" | grep -q 'content-desc="chosen_file"' || break; done
  if echo "$X" | grep -q 'content-desc="message"'; then
    echo "message: $(echo "$X" | grep -oE 'text="[^"]*"[^>]*content-desc="message"' | sed -E 's/text="([^"]*)".*/\1/')"
  else echo "opened $(open_ids | tail -1)"; fi; }

# vc_option_case <case> [backup]: the option must decrypt the volume. A FAT16 fixture proves it by
# reaching "FAT16 is not supported"; the others open and flower.jpg reads by SHA-256.
vc_option_case() {
  local c=$1 f; f=$(vc_form "$@") || { fail "$f"; return 1; }
  local out; out=$(vc_unlock)
  if [ -s testdata/$c/expected_fs.txt ]; then
    [[ "$out" == *"$(cat testdata/$c/expected_fs.txt) is not supported"* ]] || { fail "expected the $(cat testdata/$c/expected_fs.txt) refusal, which proves it decrypted; got '$out'"; return 1; }
    return 0
  fi
  [[ "$out" == opened\ * ]] || { fail "unlock: $out"; return 1; }
  local tree; tree=$(grant "${out#opened }"); [ -n "$tree" ] || { fail "no grant"; return 1; }
  local file=flower.jpg want=$FLOWER
  local r; r=$(read_sha "$tree" $file); [ "$r" = "\"sha256\": \"$want\"" ] || { fail "$file: $r"; return 1; }
}

# hidden_case <case>: the hidden or outer volume opens by its own password with its own ID and file.
hidden_case() {
  local c=$1 f; f=$(vc_form "$c") || { fail "$f"; return 1; }
  local out; out=$(vc_unlock); [[ "$out" == opened\ * ]] || { fail "unlock: $out"; return 1; }
  local id=${out#opened } salt_at=0; [ "$(cat testdata/$c/expected_volume_tag.txt)" = HIDDEN ] && salt_at=65536
  local want; want=$(python3 -c 'import hashlib,sys; f=open(sys.argv[1],"rb"); f.seek(int(sys.argv[2])); print(hashlib.sha256(b"veracrypt-salt:"+f.read(64)).hexdigest()[:10])' testdata/$c/test.img $salt_at)
  [ "$id" = "$want" ] || { fail "opened as $id, expected $want (the salt of the header at $salt_at)"; return 1; }
  panel_open
  if [ $salt_at = 65536 ]; then on_screen 'VeraCrypt hidden volume' || { fail "the panel does not say hidden volume"; panel_close; return 1; }; fi
  panel_close
  local tree; tree=$(grant "$id"); [ -n "$tree" ] || { fail "no grant"; return 1; }
  local r; r=$(read_sha "$tree" "$(cat testdata/$c/expect_file.txt)"); [[ "$r" == '"sha256"'* ]] || { fail "$(cat testdata/$c/expect_file.txt): $r"; return 1; }
  r=$(read_sha "$tree" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower.jpg: $r"; return 1; }
}

case_hidden_wrong_password() {
  local f; f=$(vc_form hidden_wrong_password) || { fail "$f"; return 1; }
  local out; out=$(vc_unlock); [[ "$out" == message:* ]] || { fail "a wrong password opened: $out"; return 1; }
  [ -z "$(open_ids)" ] || { fail "something opened"; return 1; }
}

# The hidden volume's raw bytes, which protection must keep: its data area from its own header.
hidden_region_sha() {
  python3 - "$1" "$(cat testdata/$2/hidden_password.txt)" "$(cat testdata/$2/hidden_pim.txt)" <<'PY'
import hashlib, sys
sys.path.insert(0, "scripts")
import fill_veracrypt_volume as v
_, start, size = v.open_header(sys.argv[1], sys.argv[2], int(sys.argv[3] or 0), header_offset=65536)
with open(sys.argv[1], "rb") as f:
    f.seek(start); print(hashlib.sha256(f.read(size)).hexdigest())
PY
}

# protect_case <case> <bytes> <expect: lands|refused>: Read-only mode off, the outer volume opened
# with the hidden volume's credentials; a write of <bytes> through saf-probe's write grant, then
# the host checks the hidden volume's bytes are unchanged.
protect_case() {
  local c=$1 bytes=$2 expect=$3 f
  set_read_only off
  f=$(vc_form "$c") || { fail "$f"; set_read_only on; return 1; }
  tap_down 'content-desc="protect_hidden"' || { fail "no Protect the hidden volume"; set_read_only on; return 1; }; sleep 1
  tap_down 'content-desc="hidden_password"'; sleep 1; clear_field; adb -s "$S" shell input text "$(cat testdata/$c/hidden_password.txt)"; adb -s "$S" shell input keyevent KEYCODE_BACK; sleep 1
  tap_down 'content-desc="hidden_pim"'; sleep 1; clear_field; adb -s "$S" shell input text "$(cat testdata/$c/hidden_pim.txt)"; adb -s "$S" shell input keyevent KEYCODE_BACK; sleep 1
  local out; out=$(vc_unlock)
  if [ "$expect" = wrong ]; then
    set_read_only on
    [[ "$out" == *"hidden volume"* ]] || { fail "expected the hidden volume's credentials refused; got '$out'"; return 1; }
    return 0
  fi
  [[ "$out" == opened\ * ]] || { fail "unlock: $out"; set_read_only on; return 1; }
  local id=${out#opened }
  panel_open; on_screen 'hidden volume protected' || { fail "the panel does not say hidden volume protected"; panel_close; set_read_only on; return 1; }; panel_close
  local tree; tree=$(grant_rw "$id"); [ -n "$tree" ] || { fail "no write grant"; set_read_only on; return 1; }
  local w; w=$(probe write --es tree "'$tree'" --es name cm-protect.bin --ei bytes "$bytes" --ez keep true)
  lock_all; set_read_only on
  if [ "$expect" = lands ]; then echo "$w" | grep -q '"match": true' || { fail "the write clear of the hidden volume did not land: $w"; return 1; }
  else echo "$w" | grep -q '"match": true' && { fail "a write reaching the hidden volume landed: $w"; return 1; }; fi
  local tmp; tmp=$(mktemp -d); adb -s "$S" pull /sdcard/Download/cm-vc-$c.hc "$tmp/c.img" >/dev/null
  local before after; before=$(hidden_region_sha testdata/$c/test.img $c); after=$(hidden_region_sha "$tmp/c.img" $c)
  rm -rf "$tmp"; adb -s "$S" push testdata/$c/test.img /sdcard/Download/cm-vc-$c.hc >/dev/null
  [ -n "$before" ] && [ "$before" = "$after" ] || { fail "the hidden volume changed ($before -> $after)"; return 1; }
}

# pick_otg <file> [backup]: Choose a file, then OTG Master's drive (the root whose title starts
# with $CM_OTG_ROOT), its containers folder and <file>. With backup, <file> is in a backup folder
# (containers/<folder>/<file>, given as "<folder>/<file>") and the folder picker the app opens next
# is accepted.
# tap_last <pattern>: taps the last node on screen matching <pattern> (tap takes the first).
tap_last() {
  local xy; xy=$(dump | grep -oE "$1[^>]*bounds=\"\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]\"" | tail -1 | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' \
    | sed -E 's/\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]/\1 \2 \3 \4/' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}')
  [ -n "$xy" ] || return 1; adb -s "$S" shell input tap $xy; }
pick_otg() {
  tap 'content-desc="choose_file"' || return 1; sleep 4
  # The picker reopens where it was: inside containers (it lists apfs.sparsebundle, the first
  # fixture), at the drive's root (it lists containers), in Recent (the drive is among "Browse
  # files in other apps"), or elsewhere: then the roots list. The drive's name is tapped where it
  # appears last on screen: the first match can be a breadcrumb or a list still sliding in.
  local X; X=$(dump)
  if ! echo "$X" | grep -q 'text="apfs.sparsebundle"'; then
    if ! echo "$X" | grep -q 'text="containers"'; then
      echo "$X" | grep -q "text=\"$CM_OTG_ROOT" || { tap 'content-desc="Show roots"'; sleep 3; }
      tap_last "text=\"$CM_OTG_ROOT[^\"]*\"" || return 1; sleep 4
    fi
    tap 'text="containers"' || return 1; sleep 3
  fi
  local part; IFS=/ read -ra parts <<< "$1"
  # A folder of 21 entries runs past the screen: scroll down until the name shows, then back up.
  local h; h=$(adb -s "$S" shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | cut -dx -f2)
  for part in "${parts[@]}"; do
    local i; for i in $(seq 0 12); do tap "text=\"$part\"" && break
      [ $i = 12 ] && return 1
      adb -s "$S" shell input swipe 300 $((h * 7 / 10)) 300 $((h * 3 / 10)) 300; sleep 1; done
    sleep 3
  done
  if [ "${2:-}" = backup ]; then
    tap_any 'text="Use this folder"' 'text="USE THIS FOLDER"' || return 1; sleep 2
    tap_any 'text="Allow"' 'text="ALLOW"' || return 1; sleep 4
  fi
  on_screen 'content-desc="chosen_file"'; }

# otg_read <label> <file> <how> <password> <pim> <path> <sha>: one container on OTG Master's drive.
otg_read() {
  local label=$1 file=$2 how=$3 pw=$4 pim=$5 path=$6 want=$7 out id tree r
  lock_all >/dev/null; cm_front
  pick_otg "$file" $([ "$how" = backup ] && echo backup) || { echo "$label: could not pick $file on the drive"; return 1; }
  case $how in
    open) tap 'content-desc="open_zip"' || { echo "$label: no Open"; return 1; }
          local i; for i in $(seq 1 60); do sleep 1; on_screen 'content-desc="chosen_file"' || break; on_screen 'content-desc="message"' && break; done
          on_screen 'content-desc="message"' && { echo "$label: did not open"; return 1; }
          id=$(open_ids | tail -1) ;;
    slice) out=$(open_slice "$pim"); [ "$out" = opened ] || { echo "$label: $out"; return 1; }; id=$(open_ids | tail -1) ;;
    *) out=$(unlock "$pw" "$pim"); [[ "$out" == opened\ * ]] || { echo "$label: $out"; return 1; }; id=${out#opened } ;;
  esac
  [ -n "$id" ] || { echo "$label: nothing open"; return 1; }
  tree=$(grant "$id"); [ -n "$tree" ] || { echo "$label: no grant"; return 1; }
  if [ "$path" = SNAPSHOT ]; then
    local snap; snap=$(probe list --es tree "'$tree'" | grep -oE '"names": \[ "[^"]+"' | sed -E 's/.*\[ "//; s/"$//')
    path="$snap/$RESTIC_PATH/flower.jpg"
  fi
  r=$(read_sha "$tree" "$path"); [ "$r" = "\"sha256\": \"$want\"" ] || { echo "$label: $path: $r"; return 1; }
  echo "  $label: $path matches"; }

# Every kind of container, opened from a VeraCrypt drive OTG Master has mounted: Container Master
# reads them through OTG Master's provider, as any app would. Opt-in: CM_OTG_ROOT names the drive's
# root in the picker; the drive holds the fixtures under containers/ (docs/TEST_DATA.md).
case_otg_drive() {
  [ -n "${CM_OTG_ROOT:-}" ] || { SKIP=1; WHY="CM_OTG_ROOT not set (a drive OTG Master has mounted)"; return 1; }
  local r
  for t in "VeraCrypt ext4|veracrypt-ext4.hc|unlock|password123|1|flower.jpg|$FLOWER" \
           "VeraCrypt NTFS|veracrypt-ntfs.hc|unlock|password123|1|flower.jpg|$FLOWER" \
           "LUKS1|luks1-ext4.img|unlock|password123||flower.jpg|$FLOWER" \
           "LUKS2|luks2-ext4.img|unlock|password123||flower.jpg|$FLOWER" \
           "ZIP|archive.zip|open|||flower.jpg|$FLOWER" \
           "ISO|disc.iso|open|||flower.jpg|$FLOWER" \
           "TAR|archive.tar|open|||flower.jpg|$FLOWER" \
           "TAR.GZ|archive.tar.gz|open|||flower.jpg|$FLOWER" \
           "7z|archive.7z|unlock|||flower.jpg|$FLOWER" \
           "7z encrypted|archive-encrypted.7z|unlock|password123||flower.jpg|$FLOWER" \
           "AES Crypt v2|flower.jpg.aes|unlock|password123||flower.jpg|$FLOWER" \
           "AES Crypt v3|hello.txt.aes|unlock|apples||hello.txt|$HELLO" \
           "DMG (APFS)|apfs-disk.dmg|unlock|||flower.jpg|$FLOWER" \
           "disk image, partition 1|mbr-two-partitions.img|slice||1|flower.jpg|$FLOWER" \
           "disk image, partition 2|mbr-two-partitions.img|slice||2|file with spaces.txt|$SPACES" \
           "restic|restic-repo/config|backup|password123||SNAPSHOT|$FLOWER" \
           "sparse bundle (APFS)|apfs.sparsebundle/Info.plist|backup|||flower.jpg|$FLOWER"; do
    IFS='|' read -r label file how pw pim path want <<< "$t"
    if [ "$how" = backup ]; then r=$(otg_read "$label" "$file" backup "$pw" "$pim" "$path" "$want") || { fail "$r"; return 1; }
    else r=$(otg_read "$label" "$file" "$how" "$pw" "$pim" "$path" "$want") || { fail "$r"; return 1; }; fi
    echo "$r"
  done
  lock_all >/dev/null
}

case_screen_settings() {
  cm_front
  local X; X=$(dump)
  echo "$X" | grep -q 'content-desc="choose_file"' || { fail "no Choose a file"; return 1; }
  echo "$X" | grep -q 'content-desc="choose_folder"' && { fail "a second button for backup folders"; return 1; }
  echo "$X" | grep -q 'Its files then show up' && { fail "the intro text is still under the title"; return 1; }
  # The info icon beside it lists what opens, and which file to choose in a backup folder.
  tap 'content-desc="supported_types"' || { fail "no info icon beside Choose a file"; return 1; }; sleep 1; X=$(dump)
  echo "$X" | grep -q 'file named config' && echo "$X" | grep -q 'file named Info.plist' || { fail "the info dialog does not say which file to choose in a backup folder"; tap 'content-desc="supported_types_close"'; return 1; }
  tap 'content-desc="supported_types_close"'; sleep 1
  panel_open; on_screen 'text="Mounted containers"' || { fail "the panel is not called Mounted containers"; panel_close; return 1; }; panel_close
  tap 'content-desc="settings"' || { fail "no Settings"; return 1; }; sleep 1; X=$(dump)
  # One row per setting, as in OTG Master; scrolled down to when needed.
  local d; for d in theme idle screen_off read_only remember version donate; do
    echo "$X" | grep -q "content-desc=\"settings_row_$d\"" || { swipe_up; sleep 1; X=$(dump); }
    echo "$X" | grep -q "content-desc=\"settings_row_$d\"" || { fail "Settings has no $d row"; tap 'content-desc="close_settings"'; return 1; }
  done
  echo "$X" | grep -q "text=\"Version [^\"]*$APK_COMMIT\"" || { fail "the version row does not name $APK_COMMIT"; tap 'content-desc="close_settings"'; return 1; }
  # Report issue sits above the log, as in OTG Master, and not in Settings as well.
  echo "$X" | grep -q 'content-desc="settings_row_report_issue"' && { fail "Settings still has a Report issue row"; tap 'content-desc="close_settings"'; return 1; }
  # Each row opens its dialog: the controls are in there.
  for d in "remember:remember_passwords forget_passwords" "donate:donate_kofi donate_support_link" "idle:idle_15 idle_0" "read_only:read_only_mode" "screen_off:lock_on_screen_off"; do
    tap "content-desc=\"settings_row_${d%%:*}\"" || { fail "could not open ${d%%:*}"; tap 'content-desc="close_settings"'; return 1; }; sleep 1; X=$(dump)
    # Ko-fi's button and the support sentence carry their name as a test tag, as in OTG Master.
    local c; for c in ${d#*:}; do echo "$X" | grep -qE "(content-desc|resource-id)=\"$c\"" || { fail "the ${d%%:*} dialog has no $c"; tap 'content-desc="settings_dialog_close"'; tap 'content-desc="close_settings"'; return 1; }; done
    if [ "${d%%:*}" = donate ]; then
      echo "$X" | grep -q 'content-desc="Support me on Ko-fi"' && echo "$X" | grep -q 'text="See more options here"' && echo "$X" | grep -q 'text="Thank you"' \
        || { fail "the donate dialog is not OTG Master's: Ko-fi button, See more options here, Thank you"; tap 'content-desc="settings_dialog_close"'; tap 'content-desc="close_settings"'; return 1; }
    fi
    tap 'content-desc="settings_dialog_close"'; sleep 1
  done
  tap 'content-desc="close_settings"'
}

# The MIME type Android's own map gives each extension Container Master opens (MediaStore on
# Android 16), and the ones file managers use for the same files: Open with must list the app for each.
case_open_with_types() {
  local m n=0
  for m in application/octet-stream application/zip application/x-iso9660-image application/x-tar application/gzip \
           application/x-gtar-compressed application/x-7z-compressed application/x-apple-diskimage \
           application/x-zip-compressed application/x-cd-image application/x-iso-image application/x-gtar application/x-raw-disk-image; do
    adb -s "$S" shell cmd package query-activities --brief -a android.intent.action.VIEW \
      -d content://com.android.externalstorage.documents/document/x -t $m 2>/dev/null | grep -q "$CM/" \
      || { fail "Open with does not list Container Master for $m"; return 1; }
    n=$((n + 1))
  done
  echo "  $n types resolve to Container Master"
}

case_open_with_zip() {
  view_file cm-zip.hc application/zip || { fail "saf-probe could not hand the ZIP over"; return 1; }
  # A ZIP needs no password, so Open with mounts it at once and shows Mounted containers.
  local i; for i in $(seq 1 30); do sleep 1; on_screen 'content-desc="close_open_containers"' && break; on_screen 'content-desc="message"' && break; done
  on_screen 'content-desc="message"' && { fail "refused: $(dump | grep -oE 'text="[^"]*"[^>]*content-desc="message"')"; return 1; }
  on_screen 'content-desc="close_open_containers"' || { fail "Mounted containers did not open after the ZIP mounted"; return 1; }
  ZID=$(open_ids | tail -1); [ -n "$ZID" ] || { fail "the ZIP is not listed"; return 1; }
  TREE=$(grant "$ZID"); [ -n "$TREE" ] || { fail "no grant on the ZIP"; return 1; }
  local r; r=$(read_sha "$TREE" flower.jpg); [ "$r" = "\"sha256\": \"$FLOWER\"" ] || { fail "flower.jpg: $r"; return 1; }
}

case_open_with_veracrypt() {
  view_file cm-ext4.hc application/octet-stream || { fail "saf-probe could not hand the file over"; return 1; }
  # A VeraCrypt file needs its password: the form shows it, ready to unlock.
  local i; for i in $(seq 1 15); do sleep 1; on_screen 'text="File: cm-ext4.hc"' && break; done
  on_screen 'text="File: cm-ext4.hc"' || { fail "the handed-over file is not on the form"; return 1; }
  local out; out=$(unlock password123 1); [ "$out" = "opened $ID_EXT4" ] || { fail "unlock: got '$out', expected 'opened $ID_EXT4'"; return 1; }
}

# Needs a screen lock, which this sets (PIN 1234) and clears; on an emulator only, so a phone kept
# awake for the suite is never left behind a PIN.
case_remember_password() {
  [ "$(adb -s "$S" shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ] || [ "$(adb -s "$S" shell getprop ro.boot.qemu | tr -d '\r')" = 1 ] || { WHY="not an emulator: skipped, it sets a PIN"; SKIP=1; return 1; }
  adb -s "$S" shell locksettings set-pin 1234 >/dev/null
  local rc=0; remember_inner || rc=1
  adb -s "$S" shell locksettings clear --old 1234 >/dev/null
  return $rc
}
remember_inner() {
  setting_open remember
  dump | grep -oE '<node[^>]*content-desc="remember_passwords"[^>]*' | grep -q 'checked="true"' || tap 'content-desc="remember_passwords"'; sleep 1
  setting_close
  pick cm-ext4.hc || { fail "could not pick"; return 1; }
  local out; out=$(unlock password123 1); [ "$out" = "opened $ID_EXT4" ] || { fail "first unlock: $out"; return 1; }
  lock_all
  cm_front; pick cm-ext4.hc >/dev/null
  local i; for i in $(seq 1 10); do sleep 1; on_screen 'Open with the saved password' && break; done
  on_screen 'Open with the saved password' || { fail "no phone-lock prompt on re-picking the same file"; return 1; }
  adb -s "$S" shell input text 1234; adb -s "$S" shell input keyevent KEYCODE_ENTER
  for i in $(seq 1 60); do sleep 1; [ "$(open_ids | tail -1)" = "$ID_EXT4" ] && break; done
  [ "$(open_ids | tail -1)" = "$ID_EXT4" ] || { fail "the saved password did not open it"; return 1; }
  lock_all; setting_open remember; tap 'content-desc="forget_passwords"'; sleep 1
  tap 'content-desc="remember_passwords"'; sleep 1; setting_close
}

run_case unlock_read "Pick a VeraCrypt file (ext4 inside), unlock, and read flower.jpg, a name with spaces and an empty file six folders down through saf-probe's grant, by SHA-256; no write, delete or rename offered." case_unlock_read
run_case ntfs "The same, with NTFS inside the container." case_ntfs
run_case wrong_password "A wrong password is refused with a message, and nothing opens." case_wrong_password
run_case relock_grant "Lock: a read through the held grant fails. Pick and unlock again: the same ID, and the same grant reads again." case_relock_grant
run_case already_open "The same file picked and unlocked a second time while open is refused; one stays open." case_already_open
run_case luks2_ext4 "A LUKS2 file (Argon2id, ext4 inside, made by cryptsetup) is recognised, asks for a password and no PIM, unlocks with the ID from its UUID, and flower.jpg reads by SHA-256." case_luks2
run_case luks1_ext4 "The same for a LUKS1 file (PBKDF2)." case_luks1
run_case logs_report "The log shows the detected format and the unlock; Report issue (shared with OTG Master) opens with Container Master's version and no USB row." case_logs_report
run_case idle_lock "Lock after 1 minute without use: a read works, then after 75 s with no I/O the held grant's read fails, nothing is open, and the log says it locked for idleness." case_idle_lock
run_case held_fd_lock "A client holds a descriptor across Lock and a fresh unlock of the same container: its late read fails rather than reaching the new session, it still closes, and a fresh open reads the file." case_held_fd_lock
run_case zip_read "A ZIP made by Info-ZIP opens with no password; flower.jpg, a name with spaces, an empty file six folders down and a 20 MiB streamed entry read by SHA-256 through saf-probe's grant." case_zip_read
run_case iso_read "An ISO 9660 image with Joliet names opens with no password; flower.jpg, a name with spaces and an empty file six folders down read by SHA-256 through saf-probe's grant." case_iso_read
run_case aescrypt "An AES Crypt file made by pyAesCrypt: a wrong password refused, the right one opens it, and the one file inside, flower.jpg, reads by SHA-256 through saf-probe's grant." case_aescrypt
run_case aescrypt_v3 "AES Crypt version 3: aescrypt.com's own file (aescrypt_cli 4.0.0.0) refuses a wrong password and opens with apples, and hello.txt inside reads by SHA-256; flower.jpg in the same layout, 300,000 PBKDF2 rounds, reads by SHA-256 through saf-probe's grant." case_aescrypt_v3
run_case ui_killed "Milestone 2b: the screen's process (:ui) is killed while another app holds a descriptor on an open ZIP; the engine process lives on, the held read and a fresh read return the right bytes, and the relaunched screen lists the container." case_ui_killed
run_case zip_and_veracrypt "A ZIP and a VeraCrypt container open together; the same flower.jpg reads from both through the same provider code, while a descriptor held on the ZIP's streamed entry seeks to 1 MiB." case_zip_and_veracrypt
run_case screen_settings "The main screen has one Choose a file button under the title, and an info icon beside it listing what opens and which file to choose in a restic repository or sparse bundle; the panel is called Mounted containers; Settings is one row per setting as in OTG Master (theme, idle lock, lock on screen off, read-only, remember passwords, Report issue, version with this build's commit, support), and each row's dialog holds its controls." case_screen_settings
run_case open_with_types "Open with lists Container Master for every MIME type its files arrive as: octet-stream (VeraCrypt, LUKS, AES Crypt, raw images), ZIP, ISO, TAR, gzip, .tgz (x-gtar-compressed), 7z and DMG, and the other names file managers use, as Android's own resolver answers." case_open_with_types
run_case open_with_zip "Open with: a ZIP handed over by another app (saf-probe, ACTION_VIEW, a read grant) mounts at once, Mounted containers opens, and flower.jpg reads by SHA-256." case_open_with_zip
run_case open_with_veracrypt "Open with: a VeraCrypt file handed over as octet-stream lands on the form, and its password unlocks it under its usual ID." case_open_with_veracrypt
run_case remember_password "Remember passwords on, with a PIN set: the password is saved after an unlock; picking the same file again asks for the PIN and opens it. Emulator only." case_remember_password
run_case read_only_default "Read-only mode on, the default: a VeraCrypt file opens read-only, the panel says so, a write through a write grant is refused, and the file is unchanged." case_read_only_default
run_case write_veracrypt "Read-only mode off: a VeraCrypt file (ext4) opens read and write; saf-probe writes a file through a write grant and reads it back; locked and pulled, the host decrypts it in Python, e2fsck -fn is clean, and the written file and flower.jpg match by SHA-256." case_write_veracrypt
run_case write_luks2 "The same for a LUKS2 file (Argon2id, ext4), decrypted on the host with cryptsetup's layout and Python's AES." case_write_luks2
run_case tar_read "A TAR archive made by GNU tar opens with no password; flower.jpg, a name with spaces, an empty file six folders down and a 20 MiB file read by SHA-256 through saf-probe's grant." case_tar_read
run_case targz_read "The same for a gzip-compressed TAR; the 20 MiB file is past the 16 MiB read into memory, so it streams." case_targz_read
run_case sevenzip_read "The same for a 7z archive made by p7zip (solid LZMA2), opened with no password." case_7z_read
run_case sevenzip_encrypted "A 7z archive encrypted by p7zip with its file list hidden: a wrong password is refused and nothing opens; the right one opens it and every file reads by SHA-256." case_7z_encrypted
run_case open_with_targz "Open with: a .tar.gz handed over as application/gzip mounts at once." case_open_with_targz
run_case restic_read "A restic repository made by desktop restic, opened by choosing its config file, then its folder in the picker the app opens there: recognised, a wrong password refused, the right one mounts it with its snapshot as a folder, and flower.jpg, a name with spaces and an empty file six folders down read by SHA-256." case_restic_read
run_case dmg_read "A macOS disk image (UDIF with LZFSE, zlib, raw and bzip2 chunks) of the APFS GPT disk a Mac made: recognised by its trailer, opened with no password, the APFS partition found in the GPT inside, and flower.jpg reads by SHA-256." case_dmg_read
run_case sparsebundle_read "A macOS sparse bundle (the APFS GPT disk a Mac made, in 1 MiB bands, zero bands absent and some cut short), opened by choosing its Info.plist, then its folder: recognised, opened with no password, and flower.jpg reads by SHA-256." case_sparsebundle_read
run_case image_two_partitions "A raw disk image with an MBR and two ext4 partitions, the second at an odd sector after a gap: both listed, both open at once under their own IDs, each reads its own files by SHA-256 and not the other's; locking one leaves the other readable; picked again, the first opens under the same ID and its held grant reads again; the image is unchanged." case_image_two_partitions
run_case image_gpt "A GPT image: the partitions show their GPT names, and the second one opens and reads by SHA-256." case_image_gpt
run_case image_whole "An ext4 volume written straight to the file, no partition table: one whole-image volume, opened read-only, flower.jpg reads by SHA-256." case_image_whole
run_case image_apfs "The APFS GPT disk a Mac made, as a raw image: its APFS partition is listed, opens read-only, and flower.jpg reads by SHA-256." case_image_apfs
run_case image_invalid "An MBR whose partitions 1 and 2 overlap and whose 3 runs past the end: each is listed with the reason and none can be opened." case_image_invalid
run_case mac_samples "The owner's Mac samples (opt-in, CM_SAMPLES): hdiutil disk images with HFS+ (zlib and LZFSE) and APFS (LZFSE) inside, and HFS+ and APFS sparse bundles, each opened with no password; all 9 files of each read through saf-probe's grant match the SHA-256 the Mac took." case_mac_samples
for c in serpent twofish serpent_aes unlock_opt_aes_twofish unlock_opt_serpent_twofish_aes unlock_opt_twofish_serpent; do
  run_case vc_cipher_$c "VeraCrypt, encryption $(cat testdata/$c/cipher.txt) chosen under More options (desktop VeraCrypt's volume): it decrypts." vc_option_case $c
done
run_case vc_cascade_argon2 "VeraCrypt AES-Twofish-Serpent with Argon2, both chosen under More options: it decrypts and flower.jpg reads." vc_option_case aes_twofish_serpent_argon2
run_case vc_keyfile "VeraCrypt with a password and one keyfile, added through the picker: it opens and flower.jpg reads." vc_option_case fat32_keyfile
run_case vc_keyfile_pim "A password, a keyfile and PIM 123." vc_option_case fat32_keyfile_pim
run_case vc_keyfiles_2 "A password and two keyfiles, in order." vc_option_case unlock_opt_keyfiles_2
run_case vc_keyfiles_only "Two keyfiles and no password." vc_option_case unlock_opt_keyfiles_only
run_case vc_no_pim "No PIM: VeraCrypt's default iterations." vc_option_case unlock_opt_no_pim
run_case vc_backup_header "Use the backup header, on a volume whose main header is damaged." vc_option_case unlock_opt_backup_header backup
run_case vc_hidden_unlock "The hidden volume's password opens the hidden volume, under the ID from its own header at 64 KiB, the panel says so, and its own file and flower.jpg read." hidden_case hidden_unlock
run_case vc_hidden_outer "The outer volume's password on the same file opens the outer volume, under the main header's ID, with its decoy file." hidden_case hidden_outer_unlock
run_case vc_hidden_wrong_password "A password that is neither volume's is refused, and nothing opens." case_hidden_wrong_password
run_case vc_hidden_cipher "A hidden volume encrypted Serpent-Twofish-AES opens with that chosen." vc_option_case hidden_opt_cipher
run_case vc_hidden_hash "A hidden volume with Argon2 opens with that chosen." vc_option_case hidden_opt_hash
run_case vc_hidden_keyfile "A hidden volume with a keyfile opens with it." vc_option_case hidden_opt_keyfile
run_case vc_hidden_pim "A hidden volume with PIM 7 opens with it." vc_option_case hidden_opt_pim
run_case vc_protect_safe "Read-only mode off, Protect the hidden volume with its password: the outer volume opens for writing, a 1 MiB write lands, and the host finds the hidden volume's bytes unchanged." protect_case hidden_protect_safe 1048576 lands
run_case vc_protect_trigger "The same, with a 28 MiB write that would reach the hidden volume: refused, and the host finds the hidden volume's bytes unchanged." protect_case hidden_protect_trigger 29360128 refused
run_case vc_protect_wrong_password "Protection with a wrong hidden volume password: the outer volume does not open, and the message says the hidden volume's credentials." protect_case hidden_protect_wrong_password 0 wrong
run_case otg_drive "Opt-in (CM_OTG_ROOT): a USB stick OTG Master has unlocked (VeraCrypt, ext4 inside) holds every kind of container; each is chosen on OTG Master's drive in the picker and opened, and a file inside reads by SHA-256 through saf-probe's grant: VeraCrypt (ext4, NTFS), LUKS1, LUKS2, ZIP, ISO, TAR, TAR.GZ, 7z (plain, encrypted), AES Crypt v2 and v3, a DMG, both partitions of an MBR disk image, a restic repository and a sparse bundle (each by its file, then its folder)." case_otg_drive
run_case lock_all_service "The foreground service runs while a container is open; Lock all closes it and the service stops; the container file is unchanged." case_lock_all_service

{
  echo "# Container Master E2E Test Report"; echo
  echo "| Field | Value |"; echo "|-------|-------|"
  echo "| Commit | \`$COMMIT\` |"; echo "| APK | debug \`$APK_COMMIT\` |"
  echo "| Device | $DEVICE (\`$S\`) |"; echo "| Date | $(date '+%Y-%m-%d %H:%M:%S') |"; echo
  echo "## Results"; echo; echo "| Test Case | Description | Result | Duration |"; echo "|---|---|---|---|"
  printf '%s\n' "${RESULTS[@]}"; echo
  echo "## Summary"; echo; echo "| Metric | Value |"; echo "|---|---|"
  echo "| Ran | $((PASS + FAIL)) |"; echo "| Passed | $PASS |"; echo "| Failed | $FAIL |"; echo "| Skipped | $SKIPPED |"
  echo "| Overall | $([ $FAIL = 0 ] && echo '✅ PASSED' || echo '❌ FAILED') |"
} > "$REPORT"
echo "Report saved to: $REPORT"; echo "Passed $PASS, failed $FAIL, skipped $SKIPPED"
[ $FAIL = 0 ]
