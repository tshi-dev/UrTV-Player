package com.urtv.player

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The TV banner and launcher icon come from the UrTV icon family: the manifest points at them and the banner is a real 16:9 raster. */
class LauncherArtTest {
    private val main = listOf("src/main", "app/src/main").map(::File).first { it.isDirectory }
    private val manifest by lazy { File(main, "AndroidManifest.xml").readText().replace(Regex("(?s)<!--.*?-->"), "") }

    @Test fun manifestPointsAtTheFamily() {
        assertTrue(manifest.contains("""android:banner="@drawable/banner""""))
        assertTrue(manifest.contains("""android:icon="@mipmap/ic_launcher""""))
        val adaptive = File(main, "res/mipmap-anydpi-v26/ic_launcher.xml").readText()
        for (l in listOf("ic_launcher_bg", "ic_launcher_fg", "ic_launcher_mono")) {
            assertTrue(adaptive.contains("@drawable/$l"), l); assertTrue(File(main, "res/drawable-v26/$l.xml").exists(), l)
        }
        for (d in listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")) assertTrue(File(main, "res/mipmap-$d/ic_launcher.png").exists(), d)
    }

    @Test fun bannerIsA16by9RasterAtLeast320x180() {
        val banners = File(main, "res").listFiles()!!.filter { it.name.startsWith("drawable") }.mapNotNull { d -> d.listFiles()!!.firstOrNull { it.nameWithoutExtension == "banner" } }
        assertTrue(banners.isNotEmpty())
        for (b in banners) {
            assertEquals("png", b.extension, "${b.path}: no old webp/vector banner left")
            // The PNG's own header (IHDR: width, height as big-endian ints at bytes 16 and 20); javax.imageio is not on the Android test classpath.
            val h = b.readBytes()
            fun be(o: Int) = ((h[o].toInt() and 255) shl 24) or ((h[o + 1].toInt() and 255) shl 16) or ((h[o + 2].toInt() and 255) shl 8) or (h[o + 3].toInt() and 255)
            val w = be(16); val ht = be(20)
            assertTrue(w >= 320 && ht >= 180, b.path); assertTrue(w * 9 == ht * 16, "${b.path}: 16:9")
        }
    }
}
