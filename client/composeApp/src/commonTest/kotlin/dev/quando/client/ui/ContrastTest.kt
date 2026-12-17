package dev.quando.client.ui

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ContrastTest {
    @Test
    fun brightSpaceButtonNeedsDarkText() {
        // "Space" from config.yaml (#2aeac3): luminance ≈ 0.63 ≥ 0.60.
        assertTrue(needsDarkText(parseColor("#2aeac3", Color.Black)))
    }

    @Test
    fun darkMuteButtonKeepsWhiteText() {
        // "Mute" from config.yaml (#1c5e17): luminance ≈ 0.08 < 0.60.
        assertFalse(needsDarkText(parseColor("#1c5e17", Color.Black)))
    }

    @Test
    fun legacyDefaultBlueKeepsWhiteText() {
        // Legacy fallback button color (#3498db): luminance ≈ 0.28 < 0.60.
        assertFalse(needsDarkText(parseColor("#3498db", Color.Black)))
    }

    @Test
    fun channelWeightsFollowRec709() {
        assertTrue(needsDarkText(Color.Green)) // 0.7152 ≥ 0.60
        assertFalse(needsDarkText(Color.Red)) // 0.2126 < 0.60
        assertFalse(needsDarkText(Color.Blue)) // 0.0722 < 0.60
    }

    @Test
    fun extremes() {
        assertTrue(needsDarkText(Color.White))
        assertFalse(needsDarkText(Color.Black))
    }

    @Test
    fun activeStateBrighteningFlipsDarkText() {
        // #bfbf59: base luminance ≈ 0.49 < 0.60 (white text), but the
        // brightened background reaches ≈ 0.74 ≥ 0.60 (dark text while
        // pressed or toggled on).
        val color = parseColor("#bfbf59", Color.Black)
        assertFalse(needsDarkText(color))
        assertTrue(needsDarkTextActive(color))
    }

    @Test
    fun darkButtonStaysLightTextWhenActive() {
        assertFalse(needsDarkTextActive(parseColor("#1c5e17", Color.Black)))
    }

    @Test
    fun brightButtonStaysDarkTextWhenActive() {
        assertTrue(needsDarkTextActive(parseColor("#2aeac3", Color.Black)))
    }

    @Test
    fun brightenedChannelsClampAtWhite() {
        assertEquals(Color.White, brightenedForActiveState(Color(0.9f, 0.9f, 0.9f)))
    }
}
