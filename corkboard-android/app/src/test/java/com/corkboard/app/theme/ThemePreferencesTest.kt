package com.corkboard.app.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ThemePreferencesTest {

    @Test
    fun themeMode_hasExpectedValues() {
        assertEquals(3, ThemeMode.entries.size)
        assertEquals(ThemeMode.SYSTEM, ThemeMode.valueOf("SYSTEM"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.valueOf("LIGHT"))
        assertEquals(ThemeMode.DARK, ThemeMode.valueOf("DARK"))
    }

    @Test
    fun themeMode_titlesArePresent() {
        assertEquals("System", ThemeMode.SYSTEM.title)
        assertEquals("Light", ThemeMode.LIGHT.title)
        assertEquals("Dark", ThemeMode.DARK.title)
    }

    @Test
    fun colors_areNotNull() {
        assertNotNull(MdPrimaryLight)
        assertNotNull(MdPrimaryDark)
        assertNotNull(MdBackgroundLight)
        assertNotNull(MdBackgroundDark)
        assertNotNull(MdSurfaceLight)
        assertNotNull(MdSurfaceDark)
    }
}
