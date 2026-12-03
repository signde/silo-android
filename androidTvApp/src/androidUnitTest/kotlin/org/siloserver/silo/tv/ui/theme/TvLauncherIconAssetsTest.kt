package org.siloserver.silo.tv.ui.theme

import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TvLauncherIconAssetsTest {

    @Test
    fun adaptiveFelArtworkFitsInsideCircularSafeZone() {
        val foreground = ImageIO.read(
            File("src/androidMain/res/mipmap-xxxhdpi/ic_launcher_foreground.png"),
        )

        assertEquals(432, foreground.width)
        assertEquals(432, foreground.height)
        assertTrue(
            foreground.colorModel.hasAlpha(),
            "Adaptive foreground must use transparency so Google TV can own the launcher mask.",
        )
        assertEquals(0, foreground.alphaAt(0, 0), "Top-left corner should be transparent.")
        assertEquals(0, foreground.alphaAt(foreground.width - 1, 0), "Top-right corner should be transparent.")
        assertEquals(0, foreground.alphaAt(0, foreground.height - 1), "Bottom-left corner should be transparent.")
        assertEquals(0, foreground.alphaAt(foreground.width - 1, foreground.height - 1), "Bottom-right corner should be transparent.")
        assertEquals(0, foreground.alphaAt(foreground.width / 2, 0), "Top edge should be transparent.")
        assertEquals(0, foreground.alphaAt(foreground.width / 2, foreground.height - 1), "Bottom edge should be transparent.")
        assertEquals(0, foreground.alphaAt(0, foreground.height / 2), "Left edge should be transparent.")
        assertEquals(0, foreground.alphaAt(foreground.width - 1, foreground.height / 2), "Right edge should be transparent.")
        val bounds = foreground.opaqueBounds()
        val center = foreground.width / 2.0
        val safeRadius = foreground.width * 33.0 / 108
        for (x in listOf(bounds.minX, bounds.maxX)) {
            for (y in listOf(bounds.minY, bounds.maxY)) {
                assertTrue(Math.hypot(x - center, y - center) <= safeRadius, "Mask clips the FEL lockup: $bounds")
            }
        }
        assertTrue(bounds.height > bounds.width, "The square icon uses the layered F above the smile.")
    }

    @Test
    fun legacyTvLauncherIconsAreOpaqueSquaresAtRequiredDensities() {
        val expected = mapOf(
            "mipmap-mdpi/ic_launcher.png" to 80,
            "mipmap-hdpi/ic_launcher.png" to 120,
            "mipmap-xhdpi/ic_launcher.png" to 160,
            "mipmap-xxhdpi/ic_launcher.png" to 240,
            "mipmap-xxxhdpi/ic_launcher.png" to 320,
        )

        expected.forEach { (path, size) ->
            val image = ImageIO.read(File("src/androidMain/res/$path"))
            assertEquals(size, image.width, path)
            assertEquals(size, image.height, path)
            assertFalse(image.colorModel.hasAlpha(), "$path must be opaque for legacy TV launchers.")
            assertEquals(255, image.alphaAt(0, 0), "$path top-left corner must be opaque.")
            assertEquals(255, image.alphaAt(size - 1, size - 1), "$path bottom-right corner must be opaque.")
        }
    }

    @Test
    fun legacyTvIconHasOrangeSmileBelowFelLettering() {
        val icon = ImageIO.read(File("src/androidMain/res/mipmap-xxxhdpi/ic_launcher.png"))
        val lettering = mutableListOf<Pair<Int, Int>>()
        val arrow = mutableListOf<Pair<Int, Int>>()
        for (x in 0 until icon.width) {
            for (y in 0 until icon.height) {
                val rgb = icon.getRGB(x, y)
                if (rgb.red() > 240 && rgb.green() > 230 && rgb.blue() > 205) lettering.add(x to y)
                if (rgb.red() > 200 && rgb.green() in 80..180 && rgb.blue() < 60) arrow.add(x to y)
            }
        }
        assertTrue(lettering.size > 500 && arrow.size > 100)
        assertTrue(arrow.pixelBounds().minY > lettering.pixelBounds().maxY)
    }

    @Test
    fun tvBannerRemainsOpaqueWordmarkAtRequiredDimensions() {
        val banner = ImageIO.read(File("src/androidMain/res/drawable/tv_banner.png"))
        assertEquals(320, banner.width)
        assertEquals(180, banner.height)
        assertFalse(banner.colorModel.hasAlpha())

        val wordmarkPixels = buildList {
            for (y in 0 until banner.height) {
                for (x in 0 until banner.width) {
                    val rgb = banner.getRGB(x, y)
                    if (rgb.red() > 230 && rgb.green() > 230 && rgb.blue() > 205) {
                        add(x to y)
                    }
                }
            }
        }
        assertTrue(wordmarkPixels.size > 500, "TV banner must retain the cream Felo wordmark.")
        val wordmarkBounds = wordmarkPixels.pixelBounds()
        assertTrue(
            wordmarkBounds.minX >= 70 && wordmarkBounds.maxX <= 249,
            "White wordmark must remain inside Fire TV's centered square crop: $wordmarkBounds",
        )
        assertTrue(
            wordmarkBounds.width in 40..180 && wordmarkBounds.height in 10..90,
            "White wordmark must retain a complete, readable shape: $wordmarkBounds",
        )
        assertTrue(
            wordmarkBounds.width * wordmarkBounds.height >= 500,
            "White wordmark bounds must not collapse to a small or fragmented mark: $wordmarkBounds",
        )
    }

    @Test
    fun tvBannerKeepsColorMarkInsideTheFireTvSquareSafeArea() {
        val banner = ImageIO.read(File("src/androidMain/res/drawable/tv_banner.png"))
        val accentPixels = buildList {
            for (y in 0 until banner.height) {
                for (x in 0 until banner.width) {
                    val rgb = banner.getRGB(x, y)
                    if (rgb.red() > 180 && rgb.red() > rgb.blue() * 1.15 && rgb.green() < 180) {
                        add(x to y)
                    }
                }
            }
        }

        assertTrue(accentPixels.size > 100, "TV banner must retain the orange smile.")
        val minX = accentPixels.minOf { it.first }
        val maxX = accentPixels.maxOf { it.first }
        assertTrue(minX >= 70 && maxX <= 250, "Color mark must fit inside Fire TV's centered square crop.")
    }
}

private fun java.awt.image.BufferedImage.alphaAt(x: Int, y: Int): Int =
    if (colorModel.hasAlpha()) {
        (getRGB(x, y) ushr 24) and 0xff
    } else {
        255
    }

private fun Int.red(): Int = (this ushr 16) and 0xff

private fun Int.green(): Int = (this ushr 8) and 0xff

private fun Int.blue(): Int = this and 0xff

private data class AlphaBounds(
    val minX: Int,
    val minY: Int,
    val maxX: Int,
    val maxY: Int,
) {
    val width: Int = maxX - minX + 1
    val height: Int = maxY - minY + 1
}

private data class PixelBounds(
    val minX: Int,
    val minY: Int,
    val maxX: Int,
    val maxY: Int,
) {
    val width: Int = maxX - minX + 1
    val height: Int = maxY - minY + 1
}

private fun List<Pair<Int, Int>>.pixelBounds(): PixelBounds = PixelBounds(
    minX = minOf { it.first },
    minY = minOf { it.second },
    maxX = maxOf { it.first },
    maxY = maxOf { it.second },
)

private fun java.awt.image.BufferedImage.opaqueBounds(): AlphaBounds {
    var minX = width
    var minY = height
    var maxX = -1
    var maxY = -1
    for (y in 0 until height) {
        for (x in 0 until width) {
            if (alphaAt(x, y) > 16) {
                if (x < minX) minX = x
                if (y < minY) minY = y
                if (x > maxX) maxX = x
                if (y > maxY) maxY = y
            }
        }
    }
    return AlphaBounds(minX = minX, minY = minY, maxX = maxX, maxY = maxY)
}
