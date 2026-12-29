package com.emilioeh.tomo.data.storage

import android.content.ContentResolver
import android.content.ContentValues
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import java.io.IOException
import java.io.OutputStream

/** `Music/Tomo/` on the phone. Needs no storage permission, because Tomo only touches its own files. */
internal class MediaStoreShelf(private val resolver: ContentResolver) : MusicShelf {

    override fun createHidden(fileName: String): String {
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Audio.Media.MIME_TYPE, MIME_TYPE)
            put(MediaStore.Audio.Media.RELATIVE_PATH, FOLDER)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val shelf = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        return resolver.insert(shelf, values)?.toString() ?: throw IOException("Android gave no file for $fileName")
    }

    override fun open(address: String): OutputStream {
        val file = resolver.openFileDescriptor(Uri.parse(address), "w")
            ?: throw IOException("Android did not open $address")
        return ParcelFileDescriptor.AutoCloseOutputStream(file).buffered(64 * 1024)
    }

    override fun publish(address: String): String? {
        val uri = Uri.parse(address)
        val values = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
        if (resolver.update(uri, values, null, null) != 1) throw IOException("Android did not show $address")
        // Android may have added a number, when the name was taken.
        return resolver.query(uri, arrayOf(MediaStore.Audio.Media.DISPLAY_NAME), null, null, null)?.use { row ->
            if (row.moveToFirst()) row.getString(0) else null
        }
    }

    override fun remove(address: String) {
        resolver.delete(Uri.parse(address), null, null)
    }

    companion object {
        const val FOLDER = "Music/Tomo/"
        const val MIME_TYPE = "audio/x-wav"
    }
}
