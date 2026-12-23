package app.calstats.ui

import android.graphics.Bitmap
import kotlin.math.abs

/**
 * Локальное удаление однотонного фона: заливка от углов по похожему цвету.
 * Работает без сети и ML-модели; для сложного фона — только вспомогательный результат.
 */
fun removePlainBackground(src: Bitmap, tolerance: Int = 42): Bitmap {
    val w = src.width
    val h = src.height
    if (w == 0 || h == 0) return src
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val out = pixels.copyOf()
    val visited = BooleanArray(w * h)
    val queue = IntArray(w * h)

    fun near(a: Int, b: Int): Boolean {
        return abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) +
            abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) +
            abs((a and 0xFF) - (b and 0xFF)) <= tolerance
    }

    fun flood(start: Int) {
        if (visited[start]) return
        val base = pixels[start]
        if ((base ushr 24) == 0) return
        var head = 0
        var tail = 0
        queue[tail++] = start
        visited[start] = true
        while (head < tail) {
            val idx = queue[head++]
            out[idx] = pixels[idx] and 0x00FFFFFF
            val x = idx % w
            val y = idx / w
            fun push(nx: Int, ny: Int) {
                if (nx in 0 until w && ny in 0 until h) {
                    val ni = ny * w + nx
                    if (!visited[ni] && near(pixels[ni], base)) {
                        visited[ni] = true
                        queue[tail++] = ni
                    }
                }
            }
            push(x - 1, y); push(x + 1, y); push(x, y - 1); push(x, y + 1)
        }
    }

    flood(0)
    flood(w - 1)
    flood((h - 1) * w)
    flood(h * w - 1)
    val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    result.setPixels(out, 0, w, 0, 0, w, h)
    return result
}
