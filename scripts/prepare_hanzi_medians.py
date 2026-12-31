#!/usr/bin/env python3
"""
Downloads Make Me a Hanzi graphics.txt (Arphic Public License) and packs ONLY
stroke median centerlines into a compact little-endian binary ("MFM1") for offline
Android lookup via HanziSkeletonStore.kt.
"""

from __future__ import annotations

import argparse
import json
import struct
import urllib.request
from pathlib import Path

GRAPHICS_URL = "https://raw.githubusercontent.com/skishore/makemeahanzi/master/graphics.txt"
MAGIC = b"MFM1"


def pack_medians(lines: list[str], output_path: Path) -> int:
    entries: list[tuple[int, bytes]] = []

    for raw_line in lines:
        line = raw_line.strip()
        if not line:
            continue
        obj = json.loads(line)
        ch = obj.get("character", "")
        medians = obj.get("medians") or []
        if len(ch) != 1 or not medians:
            continue
        cp = ord(ch)
        if cp > 0x7FFFFFFF:
            continue

        valid_strokes: list[list[tuple[int, int]]] = []
        for stroke in medians:
            if not stroke or len(stroke) < 2:
                continue
            pts: list[tuple[int, int]] = []
            for p in stroke[:255]:
                if len(p) < 2:
                    continue
                x = max(-32768, min(32767, int(round(float(p[0])))))
                # Flip Y from Make Me a Hanzi (+y up, ~[-128, 900]) into Android (+y down).
                y = max(-32768, min(32767, int(round(900.0 - float(p[1])))))
                pts.append((x, y))
            if len(pts) >= 2:
                valid_strokes.append(pts)

        if not valid_strokes or len(valid_strokes) > 255:
            continue

        payload = bytearray()
        payload.append(len(valid_strokes))
        for stroke_pts in valid_strokes:
            payload.append(len(stroke_pts))
            for x, y in stroke_pts:
                payload.extend(struct.pack("<hh", x, y))
        entries.append((cp, bytes(payload)))

    entries.sort(key=lambda item: item[0])

    # Header (8B) + sorted index (count * 8B) + concatenated payloads
    count = len(entries)
    header_and_index_size = 8 + count * 8
    out_buf = bytearray()
    out_buf.extend(MAGIC)
    out_buf.extend(struct.pack("<I", count))

    payload_buf = bytearray()
    for cp, payload in entries:
        data_offset = header_and_index_size + len(payload_buf)
        out_buf.extend(struct.pack("<iI", cp, data_offset))
        payload_buf.extend(payload)

    out_buf.extend(payload_buf)
    output_path.parent.mkdir(parents=True, exist_ok=True)
    output_path.write_bytes(out_buf)

    # Self-verify binary search on representative characters
    verify_sample_chars(bytes(out_buf), ["一", "中", "学"])
    return count


def verify_sample_chars(blob: bytes, chars: list[str]) -> None:
    assert blob[:4] == MAGIC, "Bad magic header"
    count = struct.unpack_from("<I", blob, 4)[0]
    for ch in chars:
        target_cp = ord(ch)
        lo, hi = 0, count - 1
        found = -1
        while lo <= hi:
            mid = (lo + hi) // 2
            cp, off = struct.unpack_from("<iI", blob, 8 + mid * 8)
            if cp < target_cp:
                lo = mid + 1
            elif cp > target_cp:
                hi = mid - 1
            else:
                found = off
                break
        if found < 0:
            raise RuntimeError(f"Verification missing sample char: {ch}")
        stroke_count = blob[found]
        assert stroke_count >= 1, f"Empty stroke list for {ch}"


def main() -> None:
    parser = argparse.ArgumentParser(description="Pack Make Me a Hanzi medians into MFM1 binary.")
    parser.add_argument("--input", type=Path, default=None, help="Optional local graphics.txt path")
    parser.add_argument(
        "--output",
        type=Path,
        default=Path("app/src/main/assets/hanzi_medians.bin"),
        help="Destination binary path",
    )
    args = parser.parse_args()

    if args.input is not None:
        lines = args.input.read_text(encoding="utf-8").splitlines()
    else:
        print(f"Downloading {GRAPHICS_URL} ...")
        req = urllib.request.Request(GRAPHICS_URL, headers={"User-Agent": "MarkFlow-CI"})
        with urllib.request.urlopen(req, timeout=120) as resp:
            lines = resp.read().decode("utf-8").splitlines()

    count = pack_medians(lines, args.output)
    size_mb = args.output.stat().st_size / (1024 * 1024)
    print(f"Packed {count} characters -> {args.output} ({size_mb:.2f} MB)")


if __name__ == "__main__":
    main()
