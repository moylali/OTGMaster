#!/usr/bin/env python3
"""
Encrypts a plain image into, or decrypts it out of, a LUKS1/LUKS2 image file —
without root, and without the app's code.

cryptsetup supplies the master key (`luksDump --dump-volume-key`) and the data
segment's offset, sector size and IV start; Python's `cryptography` does
aes-xts-plain64 with one XTS data unit per sector and the tweak counted in
512-byte units whatever the sector size, as dm-crypt does for LUKS (cryptsetup
offers large-sector IVs for plain devices only). Until 2026-11-28 this counted the
tweak in whole sectors, which agreed with the app and with nothing else: every
sector after the first of a 4096-byte-sector volume came out as noise through
cryptsetup. Opening the image for real needs dm-crypt and root; this is the same
transform without either.

    python3 scripts/luks_payload.py encrypt LUKS.img PASSWORD PLAIN.img
    python3 scripts/luks_payload.py decrypt LUKS.img PASSWORD OUT.img
    python3 scripts/luks_payload.py retweak LUKS.img PASSWORD -

retweak rewrites, in place, a payload encrypted with the old whole-sector tweak
(this script and the app before 2026-11-28) the way cryptsetup expects it: the test
images and device-matrix partitions built with 4096-byte sectors before then. A
512-byte-sector image is the same either way and is left alone.
"""
import json
import re
import subprocess
import sys

from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes


def layout(image, password):
    dump = subprocess.run(["cryptsetup", "luksDump", "--dump-volume-key", "--batch-mode", "--disable-locks", image],
                          input=password, capture_output=True, text=True)
    if "MK dump:" not in dump.stdout:
        raise SystemExit(f"cryptsetup could not open {image}:\n{dump.stderr}")
    key = bytes.fromhex("".join(re.findall(r"\b[0-9a-f]{2}\b", dump.stdout.split("MK dump:")[1])))
    plain = subprocess.run(["cryptsetup", "luksDump", "--disable-locks", image],
                           capture_output=True, text=True).stdout
    mode = re.search(r"Cipher mode:\s+(\S+)", plain) or re.search(r"cipher:\s+aes-(\S+)", plain)
    if not mode or "xts-plain64" not in mode.group(1):
        raise SystemExit("only aes-xts-plain64 is supported")
    if "Version:" in plain and re.search(r"Version:\s+2", plain):
        offset = int(re.search(r"offset:\s+(\d+) \[bytes\]", plain).group(1))
        sector = int(re.search(r"sector:\s+(\d+) \[bytes\]", plain).group(1))
        # luksDump does not print iv_tweak (cryptsetup 2.8), so it was taken as 0 even when
        # the segment set one; read it from the JSON metadata instead.
        meta = subprocess.run(["cryptsetup", "luksDump", "--dump-json-metadata", "--disable-locks", image],
                              capture_output=True, text=True)
        segments = json.loads(meta.stdout)["segments"]
        if len(segments) != 1:
            raise SystemExit("only one data segment is supported")
        iv_start = int(next(iter(segments.values())).get("iv_tweak", "0"))
    else:
        offset = int(re.search(r"Payload offset:\s+(\d+)", plain).group(1)) * 512
        sector, iv_start = 512, 0
    return key, offset, sector, iv_start


def crypt(encrypt, key, sector, first, data):
    """`first` is the tweak of data[0], in 512-byte units."""
    out = bytearray()
    for i in range(0, len(data), sector):
        c = Cipher(algorithms.AES(key), modes.XTS((first + i // 512).to_bytes(16, "little")))
        op = c.encryptor() if encrypt else c.decryptor()
        out += op.update(data[i:i + sector]) + op.finalize()
    return bytes(out)


def main(action, image, password, other):
    key, offset, sector, iv_start = layout(image, password)
    if action == "encrypt":
        with open(other, "rb") as src, open(image, "r+b") as dst:
            pos = 0
            while chunk := src.read(1 << 20):
                if len(chunk) % sector:
                    raise SystemExit(f"plain image is not a whole number of {sector}-byte sectors")
                dst.seek(offset + pos)
                dst.write(crypt(True, key, sector, iv_start + pos // 512, chunk))
                pos += len(chunk)
    elif action == "decrypt":
        with open(image, "rb") as src, open(other, "wb") as dst:
            src.seek(offset)
            pos = 0
            while chunk := src.read(1 << 20):
                chunk = chunk[: len(chunk) // sector * sector]
                dst.write(crypt(False, key, sector, iv_start + pos // 512, chunk))
                pos += len(chunk)
    elif action == "retweak":
        if sector == 512:
            print(f"{image}: 512-byte sectors, the tweak is the same either way; nothing to do")
            return
        with open(image, "r+b") as f:
            pos = 0
            while True:
                f.seek(offset + pos)
                chunk = f.read(1 << 22)
                chunk = chunk[: len(chunk) // sector * sector]
                if not chunk:
                    break
                old = bytearray()
                for i in range(0, len(chunk), sector):
                    t = iv_start + (pos + i) // sector   # the old, wrong, whole-sector count
                    d = Cipher(algorithms.AES(key), modes.XTS(t.to_bytes(16, "little"))).decryptor()
                    old += d.update(chunk[i:i + sector]) + d.finalize()
                f.seek(offset + pos)
                f.write(crypt(True, key, sector, iv_start + pos // 512, bytes(old)))
                pos += len(chunk)
    else:
        raise SystemExit(__doc__)
    print(f"{action}ed {image}: payload at {offset}, {sector}-byte sectors, {len(key) * 8}-bit key")


if __name__ == "__main__":
    if len(sys.argv) != 5:
        raise SystemExit(__doc__)
    main(*sys.argv[1:])
