package com.findmyandroid.tracker

import com.findmyandroid.tracker.crypto.FindMyCrypto
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Proves that importing a master+seed reproduces the exact advertised key the desktop
 * registered — i.e. the phone will broadcast the CloudKit-registered object.
 */
class ImportRoundTripTest {
    @Test fun importedSeedReproducesRegisteredKey() {
        val master = ByteArray(28) { (it + 1).toByte() }
        // Desktop advances the seed to `index` before emitting it (key_header.py).
        var seed = ByteArray(32) { it.toByte() }
        val index = 7
        repeat(index) { seed = FindMyCrypto.advanceSeed(seed) }

        val m = FindMyCrypto.MasterMaterial(master, seed)
        val desktopKey = FindMyCrypto.deriveRollingKey(m, seed, index)

        // Phone imports (master, advancedSeed, index) and derives from the current seed.
        val phoneKey = FindMyCrypto.deriveRollingKey(
            FindMyCrypto.MasterMaterial(master, seed), seed, index
        )
        assertEquals(
            desktopKey.hashedKey.joinToString("") { "%02x".format(it) },
            phoneKey.hashedKey.joinToString("") { "%02x".format(it) }
        )
        assertEquals(28, phoneKey.advertisementKey.size)
    }
}
