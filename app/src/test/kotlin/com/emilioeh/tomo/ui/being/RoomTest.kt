package com.emilioeh.tomo.ui.being

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Small, in line with the tabs, Tomo has its own box and no more. So however loud it is, it never sways over the first tab or out of the screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class RoomTest {
    @Test
    fun it_dances_in_its_own_box() {
        for (parted in listOf(false, true)) {
            val being = Being(0f, Random(4)).also { it.parted = parted }
            val dance = Dance(being)
            val picture = BeingPicture()
            var far = 0f
            repeat(60 * 20) { i ->
                if (i % 33 == 0) for (kind in GroovePart.entries.take(4)) dance.told(kind, true, 1f)
                dance.step(1 / 60f)
                being.advance(1 / 60f, i / 60.0 * 110 / 60, 110.0)
                if (i % 7 != 0) return@repeat
                val image = ImageBitmap(ROOM, ROOM)
                CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(ROOM.toFloat(), ROOM.toFloat())) {
                    picture.draw(this, being, ROOM / 2f, ROOM / 2f, BOX, sparks = false)
                }
                val seen = image.toPixelMap()
                for (y in 0 until ROOM step 2) for (x in 0 until ROOM step 2) if (seen[x, y].alpha > .5f) far = maxOf(far, abs(x - ROOM / 2f) / BOX)
            }
            assertTrue(far > .4f, "it is there and it moves: $far")
            assertTrue(far < .5f, "it stays in its box: $far")
        }
    }

    private companion object {
        const val ROOM = 360
        const val BOX = 256f
    }
}
