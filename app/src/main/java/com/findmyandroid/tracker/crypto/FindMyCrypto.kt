package com.findmyandroid.tracker.crypto

import org.bouncycastle.jce.ECNamedCurveTable
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.jce.spec.ECNamedCurveParameterSpec
import java.math.BigInteger
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Security

/**
 * Apple "Find My" / OpenHaystack compatible cryptography for a rolling BLE beacon.
 *
 * This is a faithful Kotlin port of the key schedule proven out by OpenHaystack and the
 * ESP32 Find My firmware, so the keys we generate here are byte-compatible with the desktop
 * tooling (FindMy.py / macless-haystack) used to fetch and decrypt location reports.
 *
 * Scheme
 * ------
 *  - A 28-byte master private scalar `d` and a 32-byte rolling symmetric `seed` are generated once.
 *  - For each rotation the advertised key pair is derived deterministically:
 *      at       = X9.63-KDF(seed, "diversify", 72)        // SHA-256 based
 *      u        = (at[0..36)  mod (n-1)) + 1
 *      v        = (at[36..72) mod (n-1)) + 1
 *      scalar   = (u*d + v) mod n                          // private key of this rotation
 *      P        = scalar * G                               // public point
 *      advKey   = P.x as 28 big-endian bytes               // what nearby iPhones store
 *  - Rotation advances the seed:  seed = X9.63-KDF(seed, "update", 32); index++
 *
 * Because the owner knows `d` and the seed chain, they can recompute `scalar` for any index and
 * decrypt the ECIES location reports that nearby Apple devices filed under SHA-256(advKey).
 */
object FindMyCrypto {

    private const val CURVE = "secp224r1" // NIST P-224
    const val KEY_LEN = 28
    const val SEED_LEN = 32

    private val params: ECNamedCurveParameterSpec by lazy {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(BouncyCastleProvider())
        }
        ECNamedCurveTable.getParameterSpec(CURVE)
    }

    private val rng = SecureRandom()

    data class RollingKey(
        /** index of this rotation in the seed chain */
        val index: Int,
        /** 28-byte private scalar of this rotation (needed to decrypt reports) */
        val privateScalar: ByteArray,
        /** 28-byte advertised public key (P.x) */
        val advertisementKey: ByteArray,
        /** SHA-256 of the advertised key, used to query reports from Apple */
        val hashedKey: ByteArray,
    )

    data class MasterMaterial(
        val masterPrivate: ByteArray, // d, 28 bytes
        val seed: ByteArray,          // 32 bytes
    )

    /** Generate fresh master material with a valid P-224 private scalar and random seed. */
    fun generateMaster(): MasterMaterial {
        val n = params.n
        var d: BigInteger
        do {
            d = BigInteger(KEY_LEN * 8, rng)
        } while (d < BigInteger.ONE || d >= n)
        val seed = ByteArray(SEED_LEN).also { rng.nextBytes(it) }
        return MasterMaterial(d.toFixed(KEY_LEN), seed)
    }

    /** X9.63 KDF with SHA-256: concat( SHA256(key || be32(counter) || label) ) starting at counter=1. */
    private fun kdf(key: ByteArray, label: String, outLen: Int): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        val out = ByteArray(outLen)
        var counter = 1
        var off = 0
        val labelBytes = label.toByteArray(Charsets.US_ASCII)
        while (off < outLen) {
            md.reset()
            md.update(key)
            md.update(byteArrayOf(
                (counter ushr 24).toByte(), (counter ushr 16).toByte(),
                (counter ushr 8).toByte(), counter.toByte()
            ))
            md.update(labelBytes)
            val digest = md.digest()
            val take = minOf(32, outLen - off)
            System.arraycopy(digest, 0, out, off, take)
            off += take
            counter++
        }
        return out
    }

    /** Advance a seed by one rotation. */
    fun advanceSeed(seed: ByteArray): ByteArray = kdf(seed, "update", SEED_LEN)

    /** Derive the rolling key for the current seed value. */
    fun deriveRollingKey(master: MasterMaterial, seed: ByteArray, index: Int): RollingKey {
        val n = params.n
        val nMinus1 = n.subtract(BigInteger.ONE)
        val at = kdf(seed, "diversify", 72)
        val u = BigInteger(1, at.copyOfRange(0, 36)).mod(nMinus1).add(BigInteger.ONE)
        val v = BigInteger(1, at.copyOfRange(36, 72)).mod(nMinus1).add(BigInteger.ONE)
        val d = BigInteger(1, master.masterPrivate)
        val scalar = u.multiply(d).add(v).mod(n)
        val point = params.g.multiply(scalar).normalize()
        val advKey = point.affineXCoord.toBigInteger().toFixed(KEY_LEN)
        val hash = MessageDigest.getInstance("SHA-256").digest(advKey)
        return RollingKey(index, scalar.toFixed(KEY_LEN), advKey, hash)
    }

    /**
     * Build the Apple Offline-Finding manufacturer payload (company id 0x004C is added by Android).
     *
     *  [0]      0x12   Offline Finding type
     *  [1]      0x19   length (25)
     *  [2]      status byte (battery state in top bits, optional)
     *  [3..25)  advertisement key bytes [6..28)   (22 bytes)
     *  [25]     advertisement key[0] >> 6          (top two bits)
     *  [26]     hint (0x00)
     *
     * NOTE: In the real protocol bytes [0..6) of the key live in the BLE MAC address. Android does
     * not let an app set that address, so on a non-rooted device those six bytes are replaced by a
     * random value chosen by the OS. See BleCapabilities / README for the consequences.
     */
    fun buildManufacturerData(advertisementKey: ByteArray, statusByte: Int = 0x00): ByteArray {
        require(advertisementKey.size == KEY_LEN)
        val data = ByteArray(27)
        data[0] = 0x12
        data[1] = 0x19
        data[2] = statusByte.toByte()
        System.arraycopy(advertisementKey, 6, data, 3, 22)
        data[25] = ((advertisementKey[0].toInt() and 0xff) ushr 6).toByte()
        data[26] = 0x00
        return data
    }

    /** The BLE static-random address the protocol *wants* (first 6 key bytes, top bits forced). */
    fun intendedMac(advertisementKey: ByteArray): ByteArray {
        val mac = advertisementKey.copyOfRange(0, 6)
        mac[0] = (mac[0].toInt() or 0xC0).toByte()
        return mac
    }

    private fun BigInteger.toFixed(len: Int): ByteArray {
        val raw = toByteArray()
        val body = if (raw.size > 1 && raw[0] == 0.toByte()) raw.copyOfRange(1, raw.size) else raw
        require(body.size <= len) { "integer too large for $len bytes" }
        return ByteArray(len - body.size) + body
    }
}
