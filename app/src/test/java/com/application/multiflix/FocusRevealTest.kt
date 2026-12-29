package com.application.multiflix

import com.application.multiflix.ui.components.cardFitsRevealViewport
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusRevealTest {
    @Test
    fun revealsCardsThatFitTheViewport() {
        assertTrue(cardFitsRevealViewport(300, 900f))
        assertTrue(cardFitsRevealViewport(900, 900f))
        assertFalse(cardFitsRevealViewport(901, 900f))
        assertFalse(cardFitsRevealViewport(0, 900f))
    }
}
