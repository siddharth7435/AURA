package com.aura.music

import com.aura.music.ui.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattingTest {
    @Test fun `duration formatting handles unknown short and hour long values`() {
        assertEquals("--:--", formatDuration(null))
        assertEquals("--:--", formatDuration(0L))
        assertEquals("3:05", formatDuration(185_000L))
        assertEquals("1:01:05", formatDuration(3_665_000L))
    }
}
