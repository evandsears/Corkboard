package com.corkboard.app.data.model

import com.corkboard.app.util.ImageUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MoodAndImageUtilsTest {

    @Test
    fun moodFromValue_isCaseInsensitiveAndFast() {
        assertEquals(Mood.HAPPY, Mood.fromValue("happy"))
        assertEquals(Mood.HAPPY, Mood.fromValue("HAPPY"))
        assertEquals(Mood.CALM, Mood.fromValue(" Calm "))
        assertNull(Mood.fromValue(null))
        assertNull(Mood.fromValue(""))
        assertNull(Mood.fromValue("nonexistent_mood"))
    }

    @Test
    fun moodToMoodInfo_returnsCachedInstance() {
        val info1 = Mood.EXCITED.toMoodInfo()
        val info2 = Mood.EXCITED.toMoodInfo()
        assertSame(info1, info2)
        assertEquals("Excited", info1.label)
    }

    @Test
    fun moodUtils_parsesLegacyLabelsAndSlugsCorrectly() {
        assertEquals("Annoyed", MoodUtils.parseMoodLabel("Custom__annoyed__1783883423866"))
        assertEquals("Super Tired", MoodUtils.parseMoodLabel("Custom_super_tired_12345"))
        assertEquals("Peaceful", MoodUtils.parseMoodLabel("Custom__peaceful"))
        assertEquals("super_tired", MoodUtils.toSlug("Custom_super_tired_12345"))
    }

    @Test
    fun customMood_matchesAndCachesInfo() {
        val custom = CustomMood(id = "cozy_vibes", label = "Cozy Vibes", emoji = "☕", colorHex = "#F59E0B")
        assertTrue(custom.matches("cozy_vibes"))
        assertTrue(custom.matches("COZY VIBES"))
        assertTrue(custom.matches("Custom__cozy_vibes__99999"))
        assertFalse(custom.matches("happy"))
        assertSame(custom.toMoodInfo(), custom.toMoodInfo())
        assertEquals("☕", custom.toMoodInfo().emoji)
    }

    @Test
    fun moodResolve_resolvesBuiltInCustomAndFallback() {
        val custom = CustomMood(id = "grateful", label = "Grateful", emoji = "🙏", colorHex = "#10B981")
        assertEquals("Happy", Mood.resolve("happy", listOf(custom))?.label)
        assertEquals("Grateful", Mood.resolve("grateful", listOf(custom))?.label)
        val fallback = Mood.resolve("Custom__sleepy_cat__1234567", emptyList())
        assertNotNull(fallback)
        assertEquals("Sleepy Cat", fallback?.label)
        assertTrue(fallback?.isCustom == true)
    }

    @Test
    fun imageUtils_identifiesDataUrlsAndGeneratesStableCacheKeys() {
        val url = "https://images.unsplash.com/photo-1501339847302"
        val dataUrl = "data:image/jpeg;base64," + "A".repeat(300)

        assertFalse(ImageUtils.isBase64DataUrl(url))
        assertFalse(ImageUtils.isBase64DataUrl(null))
        assertTrue(ImageUtils.isBase64DataUrl(dataUrl))

        assertEquals(url, ImageUtils.cacheKeyFor(url))
        val key1 = ImageUtils.cacheKeyFor(dataUrl)
        val key2 = ImageUtils.cacheKeyFor(dataUrl)
        assertEquals(key1, key2)
        assertTrue(key1.startsWith("b64_"))

        val model1 = com.corkboard.app.util.Base64ImageModel(dataUrl, key1)
        val model2 = com.corkboard.app.util.Base64ImageModel(dataUrl, key2)
        assertEquals(model1, model2)
        assertEquals(model1.hashCode(), model2.hashCode())
    }
}
