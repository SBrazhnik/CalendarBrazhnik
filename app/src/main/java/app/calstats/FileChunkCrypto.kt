package app.calstats

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Формат зашифрованного файла (без Android-зависимостей, чтобы проверяться JVM-тестами):
 * "ZRF1" + 8 байт nonce + 4 байта число кусков, затем куски
 * [4 байта длина шифртекста с тегом][шифртекст + тег GCM].
 */
object FileChunkCrypto {
    const val MAGIC = "ZRF1"
    const val CHUNK = 1 shl 20

    private fun nonce(base: ByteArray, index: Int): ByteArray {
        val n = ByteArray(12)
        System.arraycopy(base, 0, n, 0, 8)
        n[8] = (index ushr 24).toByte()
        n[9] = (index ushr 16).toByte()
        n[10] = (index ushr 8).toByte()
        n[11] = index.toByte()
        return n
    }

    fun isSealed(file: File): Boolean = runCatching {
        if (!file.isFile || file.length() < 16) return false
        file.inputStream().use { i ->
            val b = ByteArray(4)
            var n = 0
            while (n < 4) {
                val r = i.read(b, n, 4 - n)
                if (r < 0) return false
                n += r
            }
            String(b, Charsets.US_ASCII) == MAGIC
        }
    }.getOrDefault(false)

    fun seal(input: InputStream, dst: File, key: SecretKey) {
        val nonceBase = ByteArray(8).also { SecureRandom().nextBytes(it) }
        dst.parentFile?.mkdirs()
        var count = 0
        DataOutputStream(BufferedOutputStream(dst.outputStream())).use { out ->
            out.write(MAGIC.toByteArray(Charsets.US_ASCII))
            out.write(nonceBase)
            out.writeInt(0)
            val buf = ByteArray(CHUNK)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (n == 0) continue
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce(nonceBase, count)))
                val ct = c.doFinal(buf, 0, n)
                out.writeInt(ct.size)
                out.write(ct)
                count++
            }
        }
        RandomAccessFile(dst, "rw").use { raf ->
            raf.seek(12)
            raf.writeInt(count)
        }
    }

    fun open(input: InputStream, out: OutputStream, key: SecretKey) {
        val din = DataInputStream(BufferedInputStream(input))
        val magic = ByteArray(4)
        din.readFully(magic)
        if (String(magic, Charsets.US_ASCII) != MAGIC) throw IOException("Неизвестный формат файла")
        val nonceBase = ByteArray(8)
        din.readFully(nonceBase)
        val count = din.readInt()
        if (count < 0) throw IOException("Файл повреждён")
        var seen = 0
        while (seen < count) {
            val len = din.readInt()
            if (len < 16 || len > CHUNK + 16) throw IOException("Файл повреждён")
            val ct = ByteArray(len)
            din.readFully(ct)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, nonce(nonceBase, seen)))
            out.write(c.doFinal(ct))
            seen++
        }
        out.flush()
    }
}
