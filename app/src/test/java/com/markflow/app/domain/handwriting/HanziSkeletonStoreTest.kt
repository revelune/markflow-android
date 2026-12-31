package com.markflow.app.domain.handwriting

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class HanziSkeletonStoreTest {

    @Test
    fun binarySearchLoadsValidEntriesAndRejectsCorruptHeader() {
        val payloadOne = byteArrayOf(
            1, 2, // 1 stroke, 2 points
            10, 0, 20, 0,
            100.toByte(), 0, 20, 0
        )
        val payloadTwo = byteArrayOf(
            1, 2,
            50, 0, 10, 0,
            50, 0, 200.toByte(), 0
        )
        val headerAndIndex = 8 + 2 * 8
        val off1 = headerAndIndex
        val off2 = headerAndIndex + payloadOne.size
        val buf = ByteBuffer.allocate(off2 + payloadTwo.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.put('M'.code.toByte()).put('F'.code.toByte()).put('M'.code.toByte()).put('1'.code.toByte())
        buf.putInt(2)
        buf.putInt("一".codePointAt(0)).putInt(off1)
        buf.putInt("丨".codePointAt(0)).putInt(off2)
        buf.put(payloadOne)
        buf.put(payloadTwo)

        val store = HanziSkeletonStore.fromBytes(buf.array())
        assertNotNull(store)
        store!!
        assertEquals(2, store.entryCount)

        val strokes = store.lookup("一")
        assertNotNull(strokes)
        assertEquals(1, strokes!!.size)
        assertEquals(10f, strokes[0][0].x, 0.01f)
        assertEquals(20f, strokes[0][0].y, 0.01f)
        assertEquals(100f, strokes[0][1].x, 0.01f)

        assertNull(store.lookup("永"))
        assertNull(HanziSkeletonStore.fromBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)))
    }
}
