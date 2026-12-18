package app.calstats

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import javax.crypto.KeyGenerator

class FileChunkCryptoTest {
    private fun key() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test fun roundTripAcrossChunks() {
        val data = ByteArray(FileChunkCrypto.CHUNK + 123) { (it * 31 % 251).toByte() }
        val file = File.createTempFile("zrf-test-", ".bin")
        val k = key()
        try {
            FileChunkCrypto.seal(ByteArrayInputStream(data), file, k)
            assertTrue(FileChunkCrypto.isSealed(file))
            assertFalse(file.readBytes().contentEquals(data))
            val out = ByteArrayOutputStream()
            FileChunkCrypto.open(file.inputStream(), out, k)
            assertArrayEquals(data, out.toByteArray())
        } finally {
            file.delete()
        }
    }

    @Test fun wrongKeyOrCorruptionFails() {
        val data = ByteArray(200_000) { it.toByte() }
        val file = File.createTempFile("zrf-test-", ".bin")
        try {
            FileChunkCrypto.seal(ByteArrayInputStream(data), file, key())
            assertThrows(Exception::class.java) {
                FileChunkCrypto.open(file.inputStream(), ByteArrayOutputStream(), key())
            }
            val raw = file.readBytes()
            raw[raw.size - 1] = (raw[raw.size - 1].toInt() xor 1).toByte()
            file.writeBytes(raw)
            assertThrows(Exception::class.java) {
                FileChunkCrypto.open(file.inputStream(), ByteArrayOutputStream(), key())
            }
        } finally {
            file.delete()
        }
    }

    @Test fun plainFileIsNotSealed() {
        val file = File.createTempFile("zrf-test-", ".bin")
        try {
            file.writeText("обычный текст")
            assertFalse(FileChunkCrypto.isSealed(file))
        } finally {
            file.delete()
        }
    }
}
