package dev.plume.home

import org.junit.Assert.assertEquals
import org.junit.Test

class GlyphSizeTest {
    @Test fun glyphRenderSideAddsFocusHeadroomAndCapsAtTheBitmapLimit() {
        assertEquals(2, glyphRenderSide(1))
        assertEquals(100, glyphRenderSide(80))
        assertEquals(125, glyphRenderSide(100))
        assertEquals(MAX_GLYPH_RENDER, glyphRenderSide(1000))
        assertEquals(MAX_GLYPH_RENDER, glyphRenderSide(Int.MAX_VALUE))
    }

    @Test fun glyphRefineSideEnlargesSmallSymbolsButNeverShrinksOrExceedsTheCap() {
        assertEquals(500, glyphRefineSide(20, 100))
        assertEquals(100, glyphRefineSide(100, 100))
        assertEquals(120, glyphRefineSide(120, 100))
        assertEquals(MAX_GLYPH_RENDER, glyphRefineSide(5, 200))
        assertEquals(0, glyphRefineSide(0, 100))
    }
}
