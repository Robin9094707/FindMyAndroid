package com.findmyandroid.tracker

import com.findmyandroid.tracker.crypto.FindMyCrypto
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Known-answer test proving byte-compatibility with the desktop tooling (tools/derive_keys.py
 * and thereby OpenHaystack / FindMy.py). If these hashes ever change, the app's keys would no
 * longer match what the ecosystem derives, and location reports could not be fetched/decrypted.
 *
 * Vectors: master d = bytes 0x01..0x1C, seed = bytes 0x00..0x1F.
 */
class VectorTest {
    private val expected = listOf(
        "250273f1ecff4dfcf6524b9fc4ec397f6ade9f2e7166ccb48b8255241579ab6b",
        "6159c468a6eac567d4c47b0862fe924f93bfd1f32e7bf055ff9301872735a66a",
        "2b4c43ef0cc0f081fba5138b5f2b98c76b462f0dd9cfc704b995d8970e9b7753",
    )

    @Test fun matchesDesktopDerivation() {
        val d = ByteArray(28) { (it + 1).toByte() }
        val seed = ByteArray(32) { it.toByte() }
        val m = FindMyCrypto.MasterMaterial(d, seed)
        var s = seed
        for (i in expected.indices) {
            val k = FindMyCrypto.deriveRollingKey(m, s, i)
            assertEquals(expected[i], k.hashedKey.joinToString("") { "%02x".format(it) })
            s = FindMyCrypto.advanceSeed(s)
        }
    }
}
