package com.tallyra.ledger

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.tallyra.ledger.data.local.ImageTooLargeException
import com.tallyra.ledger.data.local.TransactionImageCompressor
import com.tallyra.ledger.data.local.TransactionImageEntity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class TransactionImageCompressorTest {

    @Test
    fun `computeTargetDimensions caps largest edge while preserving aspect ratio`() {
        val (w1, h1) = TransactionImageCompressor.computeTargetDimensions(4000, 2000, 960)
        assertEquals(960, w1)
        assertEquals(480, h1)

        val (w2, h2) = TransactionImageCompressor.computeTargetDimensions(1500, 3000, 720)
        assertEquals(360, w2)
        assertEquals(720, h2)

        val (w3, h3) = TransactionImageCompressor.computeTargetDimensions(600, 400, 960)
        assertEquals(600, w3)
        assertEquals(400, h3)
    }

    @Test(expected = ImageTooLargeException::class)
    fun `validateByteSize rejects payloads above 400 KB cap`() {
        TransactionImageCompressor.validateByteSize(TransactionImageEntity.MAX_BYTE_SIZE + 1)
    }

    @Test
    fun `validateByteSize allows payloads at or below 400 KB cap`() {
        TransactionImageCompressor.validateByteSize(TransactionImageEntity.MAX_BYTE_SIZE)
        TransactionImageCompressor.validateByteSize(50_000)
    }

    @Test
    fun `compressBitmap scales large bitmap down to 960 px max edge`() {
        val large = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        try {
            val result = TransactionImageCompressor.compressBitmap(large)
            assertEquals(960, result.width)
            assertEquals(540, result.height)
            assertEquals(TransactionImageEntity.MIME_WEBP, result.mimeType)
            assertTrue(result.byteSize <= TransactionImageEntity.MAX_BYTE_SIZE)
        } finally {
            large.recycle()
        }
    }

    @Test
    fun `deleteTempCameraFile removes file only inside camera cache directory`() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val tempCam = TransactionImageCompressor.createTempCameraFile(context)
        tempCam.writeBytes(byteArrayOf(1, 2, 3))
        assertTrue(tempCam.exists())

        val outsideFile = File(context.cacheDir, "keep_me.tmp").apply { writeBytes(byteArrayOf(9)) }
        try {
            TransactionImageCompressor.deleteTempCameraFile(context, tempCam.absolutePath)
            assertFalse(tempCam.exists())

            TransactionImageCompressor.deleteTempCameraFile(context, outsideFile.absolutePath)
            assertTrue(outsideFile.exists())
        } finally {
            outsideFile.delete()
        }
    }
}
