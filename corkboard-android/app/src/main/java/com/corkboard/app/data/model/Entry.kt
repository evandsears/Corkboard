package com.corkboard.app.data.model

import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

@Immutable
data class Entry(
    @DocumentId
    val id: String = "",
    val content: String? = null,
    val image: String? = null,
    val mood: String? = null,
    val createdAt: Timestamp? = null,
    val uid: String = "",
    val favorite: Boolean? = false
) {
    val moodEnum: Mood?
        get() = Mood.fromValue(mood)

    fun getMoodInfo(customMoods: List<CustomMood> = emptyList()): MoodInfo? {
        return Mood.resolve(mood, customMoods)
    }
}
