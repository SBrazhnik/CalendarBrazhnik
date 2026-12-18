package app.calstats

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import javax.crypto.KeyGenerator

class PrivateCloudFileTest {
    private fun key() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test fun fileEnvelopeRoundTrip() {
        val k = key()
        val data = ByteArray(500_000) { (it * 17 % 251).toByte() }
        val enc = PrivateCloud.sealFileWithKey(k, data)
        assertFalse(enc.contentEquals(data))
        assertArrayEquals(data, PrivateCloud.openFileWithKey(k, enc))
    }

    @Test fun wrongKeyOrCorruptionFails() {
        val data = ByteArray(200_000) { it.toByte() }
        val enc = PrivateCloud.sealFileWithKey(key(), data)
        assertNull(PrivateCloud.openFileWithKey(key(), enc))
        enc[enc.size - 1] = (enc[enc.size - 1].toInt() xor 1).toByte()
        assertNull(PrivateCloud.openFileWithKey(key(), enc))
        assertNull(PrivateCloud.openFileWithKey(key(), ByteArray(10)))
    }
}
