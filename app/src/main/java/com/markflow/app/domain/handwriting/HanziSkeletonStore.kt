package com.markflow.app.domain.handwriting

import com.markflow.app.domain.model.Vec2
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Compact binary reader for Make Me a Hanzi median skeletons packed by scripts/prepare_hanzi_medians.py.
 * Format ("MFM1", little-endian):
 *   Header: 4 bytes magic "MFM1", 4 bytes uint32 entryCount
 *   Index:  entryCount * (int32 codepoint, uint32 dataOffset), sorted ascending by codepoint
 *   Entry:  uint8 strokeCount, then per stroke: uint8 pointCount, pointCount * (int16 x, int16 y)
 * Coordinates are already flipped to screen +y-down space inside [0..1024] logical grid.
 */
class HanziSkeletonStore private constructor(
    private val data: ByteArray,
    val entryCount: Int
) {
    private val buffer: ByteBuffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)

    fun lookup(ch: String): List<List<Vec2>>? {
        if (ch.isEmpty() || entryCount <= 0) return null
        val cp = ch.codePointAt(0)
        return lookup(cp)
    }

    fun lookup(codepoint: Int): List<List<Vec2>>? {
        if (entryCount <= 0) return null
        var low = 0
        var high = entryCount - 1
        var foundOffset = -1

        while (low <= high) {
            val mid = (low + high) ushr 1
            val idxPos = HEADER_SIZE + mid * INDEX_ENTRY_SIZE
            val midCp = buffer.getInt(idxPos)
            when {
                midCp < codepoint -> low = mid + 1
                midCp > codepoint -> high = mid - 1
                else -> {
                    foundOffset = buffer.getInt(idxPos + 4)
                    break
                }
            }
        }
        if (foundOffset < 0 || foundOffset >= data.size) return null

        var pos = foundOffset
        val strokeCount = data[pos].toInt() and 0xFF
        pos += 1
        val strokes = ArrayList<List<Vec2>>(strokeCount)
        for (s in 0 until strokeCount) {
            if (pos >= data.size) return null
            val pointCount = data[pos].toInt() and 0xFF
            pos += 1
            val pts = ArrayList<Vec2>(pointCount)
            for (p in 0 until pointCount) {
                if (pos + 4 > data.size) return null
                val x = buffer.getShort(pos).toFloat()
                val y = buffer.getShort(pos + 2).toFloat()
                pos += 4
                pts.add(Vec2(x, y))
            }
            if (pts.isNotEmpty()) strokes.add(pts)
        }
        return strokes
    }

    companion object {
        private const val HEADER_SIZE = 8
        private const val INDEX_ENTRY_SIZE = 8
        private val MAGIC = byteArrayOf('M'.code.toByte(), 'F'.code.toByte(), 'M'.code.toByte(), '1'.code.toByte())

        fun fromBytes(bytes: ByteArray): HanziSkeletonStore? {
            if (bytes.size < HEADER_SIZE) return null
            for (i in 0..3) {
                if (bytes[i] != MAGIC[i]) return null
            }
            val count = ByteBuffer.wrap(bytes, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (count < 0 || HEADER_SIZE + count.toLong() * INDEX_ENTRY_SIZE > bytes.size) return null
            return HanziSkeletonStore(bytes, count)
        }

        fun empty(): HanziSkeletonStore = HanziSkeletonStore(
            data = byteArrayOf('M'.code.toByte(), 'F'.code.toByte(), 'M'.code.toByte(), '1'.code.toByte(), 0, 0, 0, 0),
            entryCount = 0
        )
    }
}
