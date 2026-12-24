package dev.plume.home

import dev.plume.settings.SettingsTransfer
import org.junit.Assert.*
import org.junit.Test

class IconPacksTest {
    @Test fun normalizesBothComponentFormsWithoutChangingThePackage() {
        assertEquals("tv.example/tv.example.Main", iconComponent("ComponentInfo{tv.example/.Main}"))
        assertEquals("tv.example/tv.other.Main", iconComponent("tv.example/tv.other.Main"))
        for (bad in listOf(null, "", "tv.example", "bad/.Main", "tv.example/", "tv.example/.Main/other", "tv.example/../Main",
            "ComponentInfo{tv.example/.Main", "tv.example/.Main}", "tv.example/tv..Main"))
            assertNull(iconComponent(bad))
    }

    @Test fun unknownPacksResolveExactActivitiesAndOnlyUnambiguousPackageFallbacks() {
        val index = IconPackIndex(setOf("tv.example", "tv.other"))
        index.add("ComponentInfo{tv.example/.Main}", "original")
        index.add("tv.example/tv.example.Main", "alternative")
        index.add("tv.example/.Other", "other")
        index.add("tv.other/.Phone", "shared")
        index.add("tv.other/.Phone2", "shared")
        assertEquals("original", index.resolve("tv.example/.Main"))
        assertNull(index.resolve("tv.example/.Unknown"))
        assertEquals("shared", index.resolve("tv.other/.Tv"))
        assertNull(index.resolve("tv.missing/.Main"))
    }

    @Test fun discardsUninstalledPackagesAndInvalidResourceNames() {
        val index = IconPackIndex(setOf("tv.example"))
        index.add("tv.uninstalled/.Main", "icon")
        index.add("tv.example/.Main", "../icon")
        index.add("tv.example/.Main", "@other:drawable/icon")
        assertNull(index.resolve("tv.uninstalled/.Main"))
        assertNull(index.resolve("tv.example/.Main"))
        index.add("tv.example/.Main", "@drawable/good_icon")
        assertEquals("good_icon", index.resolve("tv.example/.Main"))
    }

    @Test fun settingsTransferAcceptsAnUnknownPackAndRejectsInvalidPackageNames() {
        assertEquals("tv.unknown.pack", SettingsTransfer.portable(mapOf("icon_pack" to "tv.unknown.pack"))["icon_pack"])
        for (bad in listOf("", "../pack", "tv.example/Activity", "a".repeat(256)))
            assertThrows(IllegalArgumentException::class.java) { SettingsTransfer.validate(mapOf("icon_pack" to bad)) }
    }

    @Test fun rasterPackArtTargetsTheDisplaySizeNotTheMatchedAppCount() {
        // 1080p xhdpi and 4K xxxhdpi: a 512 px square icon targets the Largest mark box plus focus headroom.
        assertEquals(204 * 204, iconPackTargetArea(512, 512, 2f, 1920))
        assertEquals(408 * 408, iconPackTargetArea(512, 512, 4f, 3840))
        // A smaller source keeps its own pixels; nothing is upscaled.
        assertEquals(96 * 96, iconPackTargetArea(96, 96, 4f, 3840))
        assertEquals(0, iconPackTargetArea(0, 512, 2f, 1920))
    }

    @Test fun widePackArtTargetsTheLargestRowTileAndStaysUnderThePerIconCap() {
        val max = MAX_PACK_ICON_PIXELS
        // 1080p Largest tile is 408 px wide; 4K art is capped at 768x432.
        assertEquals(408 * 408 * 9 / 16, iconPackTargetArea(1280, 720, 2f, 1920))
        assertEquals(max, iconPackTargetArea(1280, 720, 4f, 3840))
        // A 320x180 source is never enlarged, so bannerTile can still reject it when its tile is wider.
        assertEquals(320 * 180, iconPackTargetArea(320, 180, 2f, 1920))
        assertEquals(max, iconPackTargetArea(1400, 1000, 4f, 3840))
        assertTrue(3L * max * 4 <= 4L * 1024 * 1024)
    }
}
