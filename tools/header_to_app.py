#!/usr/bin/env python3
"""
Convert the ESP32 project's generated firmware header (firmware/include/device_secrets.h,
produced by `python host/key_header.py` AFTER a successful CloudKit registration) into the
JSON import format used by the FindMy-Android app (Schlüssel -> Importieren).

This lets the Android phone broadcast exactly the keys that were registered in Apple's
Find My via CloudKit on the desktop. No credentials are read; only the local key header.

Usage:
    python3 header_to_app.py /path/to/device_secrets.h [--name "A71"] [--emoji "📍"] > keys.json
"""
import argparse
import base64
import json
import re
import sys


def parse_array(text, name, expected_len):
    m = re.search(name + r"\[\d+\]\s*=\s*\{([^}]*)\}", text)
    if not m:
        sys.exit(f"Array {name} nicht im Header gefunden")
    nums = [int(x) for x in m.group(1).split(",") if x.strip() != ""]
    if len(nums) != expected_len:
        sys.exit(f"{name}: {len(nums)} Bytes, erwartet {expected_len}")
    return bytes(nums)


def parse_scalar(text, name):
    m = re.search(name + r"\s*=\s*(\d+)", text)
    if not m:
        sys.exit(f"Wert {name} nicht gefunden")
    return int(m.group(1))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("header")
    ap.add_argument("--name", default="Galaxy A71 Tracker")
    ap.add_argument("--emoji", default="\U0001F4CD")
    args = ap.parse_args()

    with open(args.header) as f:
        text = f.read()

    master = parse_array(text, "MASTER_KEY", 28)
    seed = parse_array(text, "INITIAL_SEED", 32)
    index = parse_scalar(text, "INITIAL_INDEX")

    out = {
        "schema": "findmy-android-export-v1",
        "name": args.name,
        "emoji": args.emoji,
        "curve": "secp224r1",
        "masterPrivateKey": base64.b64encode(master).decode(),
        "initialSeed": base64.b64encode(seed).decode(),
        "currentIndex": index,
    }
    print(json.dumps(out, indent=2, ensure_ascii=False))


if __name__ == "__main__":
    main()
