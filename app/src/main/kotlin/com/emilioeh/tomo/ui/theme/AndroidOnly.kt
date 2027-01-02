package com.emilioeh.tomo.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.emilioeh.tomo.R
import java.io.ByteArrayOutputStream

// The only things in ui/ that need Android itself. Everything else is plain Compose.

/** Gabarito, under the SIL Open Font License (assets/gabarito-license.txt). */
val Gabarito = FontFamily(
    Font(R.font.gabarito_500, FontWeight.W500),
    Font(R.font.gabarito_600, FontWeight.W600),
    Font(R.font.gabarito_700, FontWeight.W700),
    Font(R.font.gabarito_800, FontWeight.W800),
    Font(R.font.gabarito_900, FontWeight.W900),
)

internal fun imageOf(pixels: IntArray, width: Int, height: Int): ImageBitmap =
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

internal fun jpegOf(image: ImageBitmap): ByteArray =
    ByteArrayOutputStream().also { image.asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()

/** A finger that starts here at the edge of the screen means this, and not Android's way back. */
fun Modifier.beforeBack(): Modifier = systemGestureExclusion()
