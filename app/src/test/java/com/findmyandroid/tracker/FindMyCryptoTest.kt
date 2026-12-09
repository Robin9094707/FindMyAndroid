package com.findmyandroid.tracker

import com.findmyandroid.tracker.crypto.FindMyCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FindMyCryptoTest {

    @Test fun keyLengthsAreCorrect() {
        val m = FindMyCrypto.generateMaster()
        assertEquals(28, m.masterPrivate.size)
        assertEquals(32, m.seed.size)
        val k = FindMyCrypto.deriveRollingKey(m, m.seed, 0)
        assertEquals(28, k.advertisementKey.size)
        assertEquals(28, k.privateScalar.size)
        assertEquals(32, k.hashedKey.size)
    }

    @Test fun derivationIsDeterministic() {
        val m = FindMyCrypto.generateMaster()
        val a = FindMyCrypto.deriveRollingKey(m, m.seed, 0)
        val b = FindMyCrypto.deriveRollingKey(m, m.seed, 0)
        assertTrue(a.advertisementKey.contentEquals(b.advertisementKey))
    }

    @Test fun rotationChangesKey() {
        val m = FindMyCrypto.generateMaster()
        val k0 = FindMyCrypto.deriveRollingKey(m, m.seed, 0)
        val seed1 = FindMyCrypto.advanceSeed(m.seed)
        val k1 = FindMyCrypto.deriveRollingKey(m, seed1, 1)
        assertFalse(k0.advertisementKey.contentEquals(k1.advertisementKey))
    }

    @Test fun payloadIsWellFormed() {
        val m = FindMyCrypto.generateMaster()
        val k = FindMyCrypto.deriveRollingKey(m, m.seed, 0)
        val payload = FindMyCrypto.buildManufacturerData(k.advertisementKey, 0x40)
        assertEquals(27, payload.size)
        assertEquals(0x12.toByte(), payload[0])
        assertEquals(0x19.toByte(), payload[1])
        assertEquals(0x40.toByte(), payload[2])
        // bytes [3..25) must equal key[6..28)
        for (i in 0 until 22) assertEquals(k.advertisementKey[6 + i], payload[3 + i])
        // top two bits of key[0]
        assertEquals(((k.advertisementKey[0].toInt() and 0xff) ushr 6).toByte(), payload[25])
    }

    @Test fun intendedMacHasStaticRandomTopBits() {
        val m = FindMyCrypto.generateMaster()
        val k = FindMyCrypto.deriveRollingKey(m, m.seed, 0)
        val mac = FindMyCrypto.intendedMac(k.advertisementKey)
        assertEquals(6, mac.size)
        assertEquals(0xC0, mac[0].toInt() and 0xC0)
    }
}
