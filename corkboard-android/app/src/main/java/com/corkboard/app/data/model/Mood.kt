package com.corkboard.app.data.model

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class Mood(
    val value: String,
    val emoji: String,
    val label: String,
    val pillBgColor: Color,
    val pillTextColor: Color,
    val chartColor: Color
) {
    HAPPY(
        value = "happy",
        emoji = "✨",
        label = "Happy",
        pillBgColor = Color(0xFFFEF9C3),
        pillTextColor = Color(0xFF854D0E),
        chartColor = Color(0xFFFACC15)
    ),
    CALM(
        value = "calm",
        emoji = "🍃",
        label = "Calm",
        pillBgColor = Color(0xFFDCFCE7),
        pillTextColor = Color(0xFF166534),
        chartColor = Color(0xFF4ADE80)
    ),
    NEUTRAL(
        value = "neutral",
        emoji = "☁️",
        label = "Neutral",
        pillBgColor = Color(0xFFF3F4F6),
        pillTextColor = Color(0xFF374151),
        chartColor = Color(0xFF9CA3AF)
    ),
    SAD(
        value = "sad",
        emoji = "🌧️",
        label = "Sad",
        pillBgColor = Color(0xFFDBEAFE),
        pillTextColor = Color(0xFF1E40AF),
        chartColor = Color(0xFF60A5FA)
    ),
    ANXIOUS(
        value = "anxious",
        emoji = "⚡",
        label = "Anxious",
        pillBgColor = Color(0xFFF3E8FF),
        pillTextColor = Color(0xFF6B21A8),
        chartColor = Color(0xFFC084FC)
    ),
    ANGRY(
        value = "angry",
        emoji = "🔥",
        label = "Angry",
        pillBgColor = Color(0xFFFEE2E2),
        pillTextColor = Color(0xFF991B1B),
        chartColor = Color(0xFFF87171)
    ),
    EXCITED(
        value = "excited",
        emoji = "🌟",
        label = "Excited",
        pillBgColor = Color(0xFFFFEDD5),
        pillTextColor = Color(0xFF9A3412),
        chartColor = Color(0xFFFB923C)
    ),
    TIRED(
        value = "tired",
        emoji = "🥱",
        label = "Tired",
        pillBgColor = Color(0xFFF1F5F9),
        pillTextColor = Color(0xFF334155),
        chartColor = Color(0xFF94A3B8)
    ),
    FOCUSED(
        value = "focused",
        emoji = "🎯",
        label = "Focused",
        pillBgColor = Color(0xFFD1FAE5),
        pillTextColor = Color(0xFF065F46),
        chartColor = Color(0xFF34D399)
    ),
    CONFUSED(
        value = "confused",
        emoji = "🤔",
        label = "Confused",
        pillBgColor = Color(0xFFE0E7FF),
        pillTextColor = Color(0xFF3730A3),
        chartColor = Color(0xFF818CF8)
    ),
    HORNY(
        value = "horny",
        emoji = "😈",
        label = "Horny",
        pillBgColor = Color(0xFFFCE7F3),
        pillTextColor = Color(0xFF9D174D),
        chartColor = Color(0xFFF472B6)
    );

    val info: MoodInfo = MoodInfo(
        value = value,
        emoji = emoji,
        label = label,
        pillBgColor = pillBgColor,
        pillTextColor = pillTextColor,
        chartColor = chartColor,
        isCustom = false
    )

    fun toMoodInfo(): MoodInfo = info

    companion object {
        private val BY_VALUE: Map<String, Mood> = entries.associateBy { it.value.lowercase() }

        fun fromValue(value: String?): Mood? {
            if (value.isNullOrBlank()) return null
            return BY_VALUE[value.trim().lowercase()]
        }

        fun resolve(value: String?, customMoods: List<CustomMood> = emptyList()): MoodInfo? {
            if (value.isNullOrBlank()) return null
            val builtIn = fromValue(value)
            if (builtIn != null) return builtIn.info

            // 1. Direct or slug/label match in custom moods
            val custom = customMoods.firstOrNull { it.matches(value) }
            if (custom != null) return custom.toMoodInfo()

            // 2. Graceful fallback for any custom mood string (legacy or unsynced)
            val cleanLabel = MoodUtils.parseMoodLabel(value)
            val fallbackPreset = MoodUtils.pickPreset(cleanLabel)
            val emoji = MoodUtils.suggestEmoji(cleanLabel)
            return MoodInfo(
                value = value,
                emoji = emoji,
                label = cleanLabel.ifBlank { "Custom" },
                pillBgColor = fallbackPreset.pillBgColor,
                pillTextColor = fallbackPreset.pillTextColor,
                chartColor = fallbackPreset.chartColor,
                isCustom = true
            )
        }

        fun areSameMood(moodA: String?, moodB: String?, customMoods: List<CustomMood> = emptyList()): Boolean {
            if (moodA == null || moodB == null) return moodA == moodB
            if (moodA.equals(moodB, ignoreCase = true)) return true

            val builtInA = fromValue(moodA)
            val builtInB = fromValue(moodB)
            if (builtInA != null || builtInB != null) {
                return builtInA == builtInB
            }

            val slugA = MoodUtils.toSlug(moodA)
            val slugB = MoodUtils.toSlug(moodB)
            if (slugA.isNotBlank() && slugA == slugB) return true

            val customA = customMoods.firstOrNull { it.matches(moodA) }
            val customB = customMoods.firstOrNull { it.matches(moodB) }
            if (customA != null && customB != null) {
                return customA.matches(customB.id) || customA.label.equals(customB.label, ignoreCase = true)
            }
            return false
        }
    }
}

object MoodUtils {
    private val CUSTOM_PREFIX_REGEX = Regex("^(?i)custom_{1,2}")
    private val TIMESTAMP_SUFFIX_REGEX = Regex("_{1,2}\\d+$")
    private val SEPARATOR_REGEX = Regex("[_\\-]+")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")

    /**
     * Parses legacy mood strings like:
     * - "Custom__annoyed__1783883423866" -> "Annoyed"
     * - "custom__cringe__1782909867761" -> "Cringe"
     * - "Custom_super_tired_12345" -> "Super Tired"
     * - "Custom__peaceful" -> "Peaceful"
     * - "annoyed" -> "Annoyed"
     */
    fun parseMoodLabel(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var text = raw.trim()

        if (CUSTOM_PREFIX_REGEX.containsMatchIn(text)) {
            text = text.replaceFirst(CUSTOM_PREFIX_REGEX, "")
        }

        if (TIMESTAMP_SUFFIX_REGEX.containsMatchIn(text)) {
            text = text.replaceFirst(TIMESTAMP_SUFFIX_REGEX, "")
        }

        text = text.replace(SEPARATOR_REGEX, " ").trim()

        if (text.isBlank()) return raw.trim()

        return text.split(WHITESPACE_REGEX).joinToString(" ") { word ->
            word.lowercase().replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
    }

    fun toSlug(raw: String?): String {
        val label = parseMoodLabel(raw)
        return label.lowercase().replace(NON_ALNUM_REGEX, "_").trim('_')
    }

    fun suggestEmoji(label: String?): String {
        val slug = toSlug(label)
        return when {
            slug.contains("annoy") || slug.contains("irritat") || slug.contains("bother") -> "😤"
            slug.contains("cringe") || slug.contains("awkward") -> "😬"
            slug.contains("sleep") || slug.contains("drowsy") || slug.contains("nap") -> "😴"
            slug.contains("tired") || slug.contains("exhaust") || slug.contains("drain") -> "🥱"
            slug.contains("grate") || slug.contains("thank") || slug.contains("bless") -> "🙏"
            slug.contains("love") || slug.contains("heart") || slug.contains("adore") -> "💖"
            slug.contains("cozy") || slug.contains("warm") || slug.contains("tea") || slug.contains("coffee") -> "☕"
            slug.contains("silly") || slug.contains("goof") || slug.contains("crazy") -> "🤪"
            slug.contains("peace") || slug.contains("zen") || slug.contains("meditat") || slug.contains("chill") -> "🧘"
            slug.contains("relax") || slug.contains("calm") || slug.contains("nature") -> "🍃"
            slug.contains("hope") || slug.contains("dream") || slug.contains("wish") -> "🌈"
            slug.contains("party") || slug.contains("celebrat") || slug.contains("cheer") -> "🥳"
            slug.contains("bored") || slug.contains("meh") -> "😐"
            slug.contains("nervous") || slug.contains("anxious") || slug.contains("stress") || slug.contains("panic") -> "😰"
            slug.contains("sick") || slug.contains("unwell") || slug.contains("fever") -> "🤒"
            slug.contains("sad") || slug.contains("cry") || slug.contains("depress") -> "🌧️"
            slug.contains("angr") || slug.contains("furious") || slug.contains("rage") -> "🔥"
            slug.contains("work") || slug.contains("productiv") || slug.contains("focus") -> "💼"
            slug.contains("creat") || slug.contains("art") || slug.contains("design") -> "🎨"
            slug.contains("motivat") || slug.contains("hustle") || slug.contains("rocket") -> "🚀"
            slug.contains("proud") || slug.contains("win") || slug.contains("success") -> "🦁"
            slug.contains("horny") || slug.contains("spicy") || slug.contains("naughty") -> "😈"
            slug.contains("happy") || slug.contains("joy") || slug.contains("smile") -> "✨"
            else -> "✨"
        }
    }

    fun pickPreset(text: String?): MoodColorPreset {
        val key = toSlug(text).ifBlank { text?.trim() ?: "amber" }
        val index = (key.hashCode() and Int.MAX_VALUE) % MoodColorPresets.size
        return MoodColorPresets[index]
    }
}

@Immutable
data class CustomMood(
    val id: String = "",
    val label: String = "",
    val emoji: String = "✨",
    val colorHex: String = "#F59E0B"
) {
    private val idSlug: String by lazy(LazyThreadSafetyMode.PUBLICATION) { MoodUtils.toSlug(id) }
    private val labelSlug: String by lazy(LazyThreadSafetyMode.PUBLICATION) { MoodUtils.toSlug(label) }
    private val cachedInfo: MoodInfo by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val cleanLabel = if (label.isNotBlank() && !label.startsWith("Custom__", ignoreCase = true)) {
            label
        } else {
            MoodUtils.parseMoodLabel(id.ifBlank { label })
        }
        val preset = MoodColorPresets.firstOrNull { it.hex.equals(colorHex, ignoreCase = true) }
            ?: MoodUtils.pickPreset(cleanLabel)
        val cleanEmoji = if (emoji.isNotBlank() && emoji != "✨") emoji else MoodUtils.suggestEmoji(cleanLabel)

        MoodInfo(
            value = id,
            emoji = cleanEmoji,
            label = cleanLabel.ifBlank { "Custom" },
            pillBgColor = preset.pillBgColor,
            pillTextColor = preset.pillTextColor,
            chartColor = preset.chartColor,
            isCustom = true
        )
    }

    fun toMap(): Map<String, Any> = mapOf(
        "id" to id,
        "label" to label,
        "emoji" to emoji,
        "colorHex" to colorHex
    )

    fun toMoodInfo(): MoodInfo = cachedInfo

    fun matches(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        if (id.equals(value, ignoreCase = true)) return true
        if (label.equals(value, ignoreCase = true)) return true
        val valueSlug = MoodUtils.toSlug(value)
        if (valueSlug.isNotBlank()) {
            if (idSlug == valueSlug) return true
            if (labelSlug == valueSlug) return true
        }
        return false
    }

    companion object {
        fun fromMap(map: Map<String, Any?>): CustomMood {
            val rawId = map["id"] as? String ?: ""
            val rawLabel = map["label"] as? String ?: ""
            val rawEmoji = map["emoji"] as? String ?: "✨"
            val rawColor = map["colorHex"] as? String

            val cleanLabel = when {
                rawLabel.isNotBlank() && !rawLabel.startsWith("Custom__", ignoreCase = true) -> rawLabel
                rawId.isNotBlank() -> MoodUtils.parseMoodLabel(rawId)
                else -> MoodUtils.parseMoodLabel(rawLabel)
            }
            val id = rawId.ifBlank { MoodUtils.toSlug(cleanLabel) }
            val emoji = if (rawEmoji.isNotBlank() && rawEmoji != "✨") rawEmoji else MoodUtils.suggestEmoji(cleanLabel)
            val colorHex = rawColor?.takeIf { it.isNotBlank() } ?: MoodUtils.pickPreset(cleanLabel).hex

            return CustomMood(
                id = id,
                label = cleanLabel,
                emoji = emoji,
                colorHex = colorHex
            )
        }

        fun fromLegacyString(rawString: String): CustomMood {
            val cleanLabel = MoodUtils.parseMoodLabel(rawString)
            val emoji = MoodUtils.suggestEmoji(cleanLabel)
            val preset = MoodUtils.pickPreset(cleanLabel)
            return CustomMood(
                id = rawString.trim(),
                label = cleanLabel,
                emoji = emoji,
                colorHex = preset.hex
            )
        }
    }
}

@Immutable
data class MoodInfo(
    val value: String,
    val emoji: String,
    val label: String,
    val pillBgColor: Color,
    val pillTextColor: Color,
    val chartColor: Color,
    val isCustom: Boolean = false
)

@Immutable
data class MoodColorPreset(
    val name: String,
    val hex: String,
    val chartColor: Color,
    val pillBgColor: Color,
    val pillTextColor: Color
)

val MoodColorPresets = listOf(
    MoodColorPreset("Amber", "#F59E0B", Color(0xFFF59E0B), Color(0xFFFEF3C7), Color(0xFF92400E)),
    MoodColorPreset("Rose", "#EF4444", Color(0xFFEF4444), Color(0xFFFEE2E2), Color(0xFF991B1B)),
    MoodColorPreset("Coral", "#FB923C", Color(0xFFFB923C), Color(0xFFFFEDD5), Color(0xFF9A3412)),
    MoodColorPreset("Emerald", "#10B981", Color(0xFF10B981), Color(0xFFD1FAE5), Color(0xFF065F46)),
    MoodColorPreset("Teal", "#14B8A6", Color(0xFF14B8A6), Color(0xFFCCFBF1), Color(0xFF115E59)),
    MoodColorPreset("Sky", "#06B6D4", Color(0xFF06B6D4), Color(0xFFCFFAFE), Color(0xFF155E75)),
    MoodColorPreset("Blue", "#3B82F6", Color(0xFF3B82F6), Color(0xFFDBEAFE), Color(0xFF1E40AF)),
    MoodColorPreset("Indigo", "#6366F1", Color(0xFF6366F1), Color(0xFFE0E7FF), Color(0xFF3730A3)),
    MoodColorPreset("Purple", "#8B5CF6", Color(0xFF8B5CF6), Color(0xFFEDE9FE), Color(0xFF5B21B6)),
    MoodColorPreset("Pink", "#EC4899", Color(0xFFEC4899), Color(0xFFFCE7F3), Color(0xFF9D174D)),
    MoodColorPreset("Slate", "#64748B", Color(0xFF64748B), Color(0xFFF1F5F9), Color(0xFF334155))
)
