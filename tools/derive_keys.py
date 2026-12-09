#!/usr/bin/env python3
"""
Re-derive the rolling Find My keys exported by the FindMy-Android app.

The app exports JSON with `masterPrivateKey` (d, 28 bytes) and `initialSeed` (32 bytes).
This script reproduces the exact same key schedule (byte-compatible with OpenHaystack /
the ESP32 firmware / FindMy.py) and prints, for each rotation index, the advertisement
public key and the SHA-256 hash used to look up location reports on Apple's servers.

Feed those hashes to macless-haystack / FindMy.py to fetch and decrypt reports, using the
corresponding private scalar printed here.

Usage:
    python3 derive_keys.py findmy-android-keys.json --count 8

Requires: cryptography
"""
import argparse
import base64
import hashlib
import json

# NIST P-224 (secp224r1) domain parameters
P = 0xFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFF000000000000000000000001
A = 0xFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFFFFFFFFFFFFFFFFFFFE
N = 0xFFFFFFFFFFFFFFFFFFFFFFFFFFFF16A2E0B8F03E13DD29455C5C2A3D
GX = 0xB70E0CBD6BB4BF7F321390B94A03C1D356C21122343280D6115C1D21
GY = 0xBD376388B5F723FB4C22DFE6CD4375A05A07476444D5819985007E34


def inv(x, m):
    return pow(x, -1, m)


def pt_add(p, q):
    if p is None:
        return q
    if q is None:
        return p
    (x1, y1), (x2, y2) = p, q
    if x1 == x2 and (y1 + y2) % P == 0:
        return None
    if p == q:
        l = (3 * x1 * x1 + A) * inv(2 * y1, P) % P
    else:
        l = (y2 - y1) * inv(x2 - x1, P) % P
    x3 = (l * l - x1 - x2) % P
    y3 = (l * (x1 - x3) - y1) % P
    return (x3, y3)


def pt_mul(k, p):
    r = None
    while k:
        if k & 1:
            r = pt_add(r, p)
        p = pt_add(p, p)
        k >>= 1
    return r


def kdf(key: bytes, label: str, out_len: int) -> bytes:
    out = b""
    counter = 1
    while len(out) < out_len:
        out += hashlib.sha256(key + counter.to_bytes(4, "big") + label.encode()).digest()
        counter += 1
    return out[:out_len]


def derive(master_d: int, seed: bytes):
    at = kdf(seed, "diversify", 72)
    u = int.from_bytes(at[0:36], "big") % (N - 1) + 1
    v = int.from_bytes(at[36:72], "big") % (N - 1) + 1
    scalar = (u * master_d + v) % N
    point = pt_mul(scalar, (GX, GY))
    adv = point[0].to_bytes(28, "big")
    return scalar, adv, hashlib.sha256(adv).digest()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("export_json")
    ap.add_argument("--count", type=int, default=8, help="number of rotations to print")
    args = ap.parse_args()

    with open(args.export_json) as f:
        data = json.load(f)

    d = int.from_bytes(base64.b64decode(data["masterPrivateKey"]), "big")
    seed = base64.b64decode(data["initialSeed"])

    print(f"name={data.get('name')} emoji={data.get('emoji')} curve=secp224r1")
    for i in range(args.count):
        scalar, adv, h = derive(d, seed)
        print(f"[{i:03}] hash={base64.b64encode(h).decode()}")
        print(f"      privateKey={base64.b64encode(scalar.to_bytes(28,'big')).decode()}")
        print(f"      advKey={base64.b64encode(adv).decode()}")
        seed = kdf(seed, "update", 32)


if __name__ == "__main__":
    main()
