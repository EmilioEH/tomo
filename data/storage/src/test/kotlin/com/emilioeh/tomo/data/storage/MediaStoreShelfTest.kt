package com.emilioeh.tomo.data.storage

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import com.emilioeh.tomo.contracts.FileWords
import com.emilioeh.tomo.fakes.TonePcmSource
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** [MediaStoreShelf] against a stand-in for Android's media database, which Robolectric does not have. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34, 36])
class MediaStoreShelfTest {
    class StandInMedia : ContentProvider() {
        val folder: File = Files.createTempDirectory("tomo-media-test").toFile()
        val rows = sortedMapOf<Long, ContentValues>()

        private fun file(id: Long) = File(folder, "$id")
        override fun onCreate() = true
        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri {
            val id = rows.size + 1L
            rows[id] = ContentValues(values)
            return ContentUris.withAppendedId(uri, id)
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            assertEquals("w", mode)
            return ParcelFileDescriptor.open(
                file(ContentUris.parseId(uri)),
                ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY or
                    ParcelFileDescriptor.MODE_TRUNCATE,
            )
        }

        override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?): Int {
            val row = rows[ContentUris.parseId(uri)] ?: return 0
            row.putAll(values)
            row.put(MediaStore.MediaColumns.DISPLAY_NAME, "Jam (1).wav")
            return 1
        }

        override fun query(uri: Uri, columns: Array<String>?, w: String?, a: Array<String>?, s: String?): Cursor {
            val row = rows[ContentUris.parseId(uri)]
            return MatrixCursor(columns).apply {
                if (row != null) addRow(columns!!.map { row.getAsString(it) })
            }
        }

        override fun delete(uri: Uri, where: String?, args: Array<String>?): Int {
            file(ContentUris.parseId(uri)).delete()
            return if (rows.remove(ContentUris.parseId(uri)) == null) 0 else 1
        }
    }

    private val media: StandInMedia =
        Robolectric.buildContentProvider(StandInMedia::class.java).create(MediaStore.AUTHORITY).get()
    private val shelf = MediaStoreShelf(RuntimeEnvironment.getApplication().contentResolver)

    @AfterTest
    fun tearDown() {
        media.folder.deleteRecursively()
    }

    @Test
    fun export_fills_the_file_and_then_shows_it() = runBlocking<Unit> {
        val wav = RealWavExporter(shelf).export(FileWords("Jam"), TonePcmSource(440.0, 2, 4_800)).getOrThrow()

        val row = media.rows.getValue(1)
        assertEquals("Music/Tomo/", row.getAsString(MediaStore.MediaColumns.RELATIVE_PATH))
        assertEquals("audio/x-wav", row.getAsString(MediaStore.MediaColumns.MIME_TYPE))
        assertEquals(0, row.getAsInteger(MediaStore.MediaColumns.IS_PENDING))
        assertTrue(File(media.folder, "1").length() > 44L + 4_800 * 4, "the sound, and the name after it")
        // The name Android gave it, not the one Tomo asked for.
        assertEquals("Jam (1).wav", wav.fileName)
        assertTrue(wav.contentUri.startsWith("content://media/external_primary/audio/media/"), wav.contentUri)
    }

    @Test
    fun a_new_file_is_hidden_and_can_be_taken_away() {
        val address = shelf.createHidden("Jam.wav", "audio/x-wav")
        assertEquals(1, media.rows.getValue(1).getAsInteger(MediaStore.MediaColumns.IS_PENDING))
        shelf.remove(address)
        assertNull(media.rows[1])
    }
}
