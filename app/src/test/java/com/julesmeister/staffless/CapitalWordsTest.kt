package com.julesmeister.staffless

import com.julesmeister.staffless.ui.screens.capitalWords
import org.junit.Assert.assertEquals
import org.junit.Test

class CapitalWordsTest {
    @Test fun everyWordStartsWithACapital() {
        assertEquals("Swan Lake", capitalWords("swan lake"))
        assertEquals("Hedwig's Theme (Harry Potter)", capitalWords("hedwig's theme (Harry Potter)"))
        assertEquals("Close To You ", capitalWords("close to you ")) // a trailing space, mid-typing, stays
        assertEquals("ABBA Medley", capitalWords("ABBA medley")) // capitals already there are kept
    }
}
